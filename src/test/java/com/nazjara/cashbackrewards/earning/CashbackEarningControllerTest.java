package com.nazjara.cashbackrewards.earning;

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
class CashbackEarningControllerTest {

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private MerchantRepository merchantRepository;

  @Autowired
  private MerchantCashbackConfigService configService;

  @Test
  void earnsCashbackForAConfiguredMerchant() throws Exception {
    var merchant = merchantRepository.findAll().get(2);
    configService.createOrUpdateConfig(merchant.getId(),
        new MerchantCashbackConfigRequest(new BigDecimal("1.5"), new BigDecimal("50.00"), new BigDecimal("50.00"), "admin"));

    mockMvc.perform(post("/api/cashback-entries")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"purchaseId":"ctrl-p-1","customerId":9001,"merchantId":%d,"amount":100.00,"purchaseTimestamp":"%s"}
                """.formatted(merchant.getId(), Instant.now())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.creditedAmount").value(1.50))
        .andExpect(jsonPath("$.balance").value(1.50));
  }

  @Test
  void rejectsPurchaseAmountAboveConfiguredMaximumWithBadRequest() throws Exception {
    var merchant = merchantRepository.findAll().getFirst();

    mockMvc.perform(post("/api/cashback-entries")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"purchaseId":"ctrl-p-2","customerId":9002,"merchantId":%d,"amount":100000000.00,"purchaseTimestamp":"%s"}
                """.formatted(merchant.getId(), Instant.now())))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.title").value("Invalid purchase amount"));
  }

  @Test
  void earnsZeroForMerchantWithNoConfiguration() throws Exception {
    var merchant = merchantRepository.findAll().get(1);

    mockMvc.perform(post("/api/cashback-entries")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"purchaseId":"ctrl-p-3","customerId":9003,"merchantId":%d,"amount":100.00,"purchaseTimestamp":"%s"}
                """.formatted(merchant.getId(), Instant.now())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.creditedAmount").value(0.00));
  }
}
