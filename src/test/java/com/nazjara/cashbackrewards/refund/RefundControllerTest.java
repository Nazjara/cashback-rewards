package com.nazjara.cashbackrewards.refund;

import com.nazjara.cashbackrewards.cashbackconfig.dto.MerchantCashbackConfigRequest;
import com.nazjara.cashbackrewards.cashbackconfig.service.MerchantCashbackConfigService;
import com.nazjara.cashbackrewards.merchant.dao.MerchantRepository;

import java.math.BigDecimal;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class RefundControllerTest {

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private MerchantRepository merchantRepository;

  @Autowired
  private MerchantCashbackConfigService configService;

  private Long configuredMerchant(BigDecimal ratePercent, BigDecimal perTransactionCap, BigDecimal monthlyCap) {
    var merchant = merchantRepository.findAll().getFirst();
    configService.createOrUpdateConfig(merchant.getId(),
        new MerchantCashbackConfigRequest(ratePercent, perTransactionCap, monthlyCap, "admin"));
    return merchant.getId();
  }

  private void earn(String purchaseId, Long customerId, Long merchantId, String amount) throws Exception {
    mockMvc.perform(post("/api/cashback-entries")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"purchaseId":"%s","customerId":%d,"merchantId":%d,"amount":%s,"purchaseTimestamp":"%s"}
                """.formatted(purchaseId, customerId, merchantId, amount, Instant.now())))
        .andExpect(status().isOk());
  }

  @Test
  void fullyRefundedPurchaseZeroesOutNetCashback() throws Exception {
    var merchantId = configuredMerchant(new BigDecimal("1.5"), new BigDecimal("50.00"), new BigDecimal("50.00"));
    earn("refund-ctrl-p-1", 9201L, merchantId, "100.00");

    mockMvc.perform(post("/api/refunds")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"refundEventId":"refund-ctrl-r-1","purchaseId":"refund-ctrl-p-1","customerId":9201,"merchantId":%d,"refundAmount":100.00}
                """.formatted(merchantId)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.clawbackAmount").value(1.50))
        .andExpect(jsonPath("$.balance").value(0.00))
        .andExpect(jsonPath("$.status").value("APPLIED"));
  }

  @Test
  void partialRefundClawsBackProportionalCashback() throws Exception {
    var merchantId = configuredMerchant(new BigDecimal("1.5"), new BigDecimal("50.00"), new BigDecimal("50.00"));
    earn("refund-ctrl-p-2", 9202L, merchantId, "100.00");

    mockMvc.perform(post("/api/refunds")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"refundEventId":"refund-ctrl-r-2","purchaseId":"refund-ctrl-p-2","customerId":9202,"merchantId":%d,"refundAmount":25.00}
                """.formatted(merchantId)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.clawbackAmount").value(0.38))
        .andExpect(jsonPath("$.balance").value(1.12));
  }

  @Test
  void duplicateRefundEventIdIsIdempotent() throws Exception {
    var merchantId = configuredMerchant(new BigDecimal("1.5"), new BigDecimal("50.00"), new BigDecimal("50.00"));
    earn("refund-ctrl-p-3", 9203L, merchantId, "100.00");
    var refundBody = """
        {"refundEventId":"refund-ctrl-r-3","purchaseId":"refund-ctrl-p-3","customerId":9203,"merchantId":%d,"refundAmount":25.00}
        """.formatted(merchantId);

    mockMvc.perform(post("/api/refunds").contentType(MediaType.APPLICATION_JSON).content(refundBody))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.balance").value(1.12));
    mockMvc.perform(post("/api/refunds").contentType(MediaType.APPLICATION_JSON).content(refundBody))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.clawbackAmount").value(0.38))
        .andExpect(jsonPath("$.balance").value(1.12));
  }

  @Test
  void refundWithNoMatchingPurchaseIsANoOp() throws Exception {
    var merchantId = merchantRepository.findAll().getFirst().getId();

    mockMvc.perform(post("/api/refunds")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"refundEventId":"refund-ctrl-r-4","purchaseId":"refund-ctrl-p-missing","customerId":9204,"merchantId":%d,"refundAmount":25.00}
                """.formatted(merchantId)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.clawbackAmount").value(0.00))
        .andExpect(jsonPath("$.status").value("NO_EARNING"));
  }

  @Test
  void overRefundCapsAtCreditedAmountAndFlagsStatus() throws Exception {
    var merchantId = configuredMerchant(new BigDecimal("1.5"), new BigDecimal("50.00"), new BigDecimal("50.00"));
    earn("refund-ctrl-p-5", 9205L, merchantId, "100.00");
    mockMvc.perform(post("/api/refunds")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"refundEventId":"refund-ctrl-r-5a","purchaseId":"refund-ctrl-p-5","customerId":9205,"merchantId":%d,"refundAmount":100.00}
                """.formatted(merchantId)))
        .andExpect(status().isOk());

    mockMvc.perform(post("/api/refunds")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"refundEventId":"refund-ctrl-r-5b","purchaseId":"refund-ctrl-p-5","customerId":9205,"merchantId":%d,"refundAmount":0.01}
                """.formatted(merchantId)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.clawbackAmount").value(0.00))
        .andExpect(jsonPath("$.status").value("OVER_REFUND"));
  }

  @Test
  void reversalRestoresMonthlyCapHeadroomForTheNextPurchase() throws Exception {
    var merchantId = configuredMerchant(new BigDecimal("1.5"), new BigDecimal("50.00"), new BigDecimal("2.00"));
    earn("refund-ctrl-p-6a", 9206L, merchantId, "100.00");
    mockMvc.perform(post("/api/refunds")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"refundEventId":"refund-ctrl-r-6","purchaseId":"refund-ctrl-p-6a","customerId":9206,"merchantId":%d,"refundAmount":100.00}
                """.formatted(merchantId)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.clawbackAmount").value(1.50));

    mockMvc.perform(post("/api/cashback-entries")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"purchaseId":"refund-ctrl-p-6b","customerId":9206,"merchantId":%d,"amount":100.00,"purchaseTimestamp":"%s"}
                """.formatted(merchantId, Instant.now())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.creditedAmount").value(1.50));
  }

  @Test
  void rejectsNonPositiveRefundAmountWithBadRequest() throws Exception {
    var merchantId = merchantRepository.findAll().getFirst().getId();

    mockMvc.perform(post("/api/refunds")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"refundEventId":"refund-ctrl-r-7","purchaseId":"refund-ctrl-p-7","customerId":9207,"merchantId":%d,"refundAmount":0.00}
                """.formatted(merchantId)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.title").value("Validation failed"));
  }

  @Test
  void rejectsRefundOwnedByADifferentCustomerWithNotFound() throws Exception {
    var merchantId = configuredMerchant(new BigDecimal("1.5"), new BigDecimal("50.00"), new BigDecimal("50.00"));
    earn("refund-ctrl-p-8", 9208L, merchantId, "100.00");

    mockMvc.perform(post("/api/refunds")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"refundEventId":"refund-ctrl-r-8","purchaseId":"refund-ctrl-p-8","customerId":9299,"merchantId":%d,"refundAmount":25.00}
                """.formatted(merchantId)))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.title").value("Cashback entry not found"));
  }
}
