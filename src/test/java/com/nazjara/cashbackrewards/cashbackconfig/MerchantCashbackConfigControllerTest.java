package com.nazjara.cashbackrewards.cashbackconfig;

import com.nazjara.cashbackrewards.merchant.dao.MerchantRepository;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MerchantCashbackConfigControllerTest {

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private MerchantRepository merchantRepository;

  @Test
  void createConfigWithValidRateAndCapsIsPersistedAndRetrievable() throws Exception {
    var merchantId = merchantRepository.findAll().getFirst().getId();

    mockMvc.perform(put("/api/merchants/{merchantId}/cashback-config", merchantId)
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"ratePercent":2.50,"perTransactionCap":5.00,"monthlyCap":50.00,"actor":"admin"}
                """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.ratePercent").value(2.50))
        .andExpect(jsonPath("$.status").value("ACTIVE"))
        .andExpect(jsonPath("$.createdBy").value("admin"))
        .andExpect(jsonPath("$.createdAt").exists());

    mockMvc.perform(get("/api/merchants/{merchantId}/cashback-config", merchantId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.ratePercent").value(2.50))
        .andExpect(jsonPath("$.perTransactionCap").value(5.00))
        .andExpect(jsonPath("$.monthlyCap").value(50.00));
  }

  @Test
  void createConfigAcceptsBoundaryRatesZeroAndOneHundredPercent() throws Exception {
    var merchantId = merchantRepository.findAll().getFirst().getId();

    mockMvc.perform(put("/api/merchants/{merchantId}/cashback-config", merchantId)
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"ratePercent":0,"perTransactionCap":5.00,"monthlyCap":50.00,"actor":"admin"}
                """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.ratePercent").value(0.00));

    mockMvc.perform(put("/api/merchants/{merchantId}/cashback-config", merchantId)
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"ratePercent":100,"perTransactionCap":5.00,"monthlyCap":50.00,"actor":"admin"}
                """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.ratePercent").value(100.00));
  }

  @Test
  void createConfigRejectsRateAbove100Percent() throws Exception {
    var merchantId = merchantRepository.findAll().getFirst().getId();

    mockMvc.perform(put("/api/merchants/{merchantId}/cashback-config", merchantId)
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"ratePercent":100.01,"perTransactionCap":5.00,"monthlyCap":50.00,"actor":"admin"}
                """))
        .andExpect(status().isBadRequest());

    mockMvc.perform(get("/api/merchants/{merchantId}/cashback-config", merchantId))
        .andExpect(status().isNotFound());
  }

  @Test
  void createConfigRejectsMissingMandatoryField() throws Exception {
    var merchantId = merchantRepository.findAll().getFirst().getId();

    mockMvc.perform(put("/api/merchants/{merchantId}/cashback-config", merchantId)
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"perTransactionCap":5.00,"monthlyCap":50.00,"actor":"admin"}
                """))
        .andExpect(status().isBadRequest());
  }

  @Test
  void createConfigRejectsNegativeCap() throws Exception {
    var merchantId = merchantRepository.findAll().getFirst().getId();

    mockMvc.perform(put("/api/merchants/{merchantId}/cashback-config", merchantId)
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"ratePercent":2.50,"perTransactionCap":-0.01,"monthlyCap":50.00,"actor":"admin"}
                """))
        .andExpect(status().isBadRequest());
  }

  @Test
  void createConfigAcceptsZeroCapAsValid() throws Exception {
    var merchantId = merchantRepository.findAll().getFirst().getId();

    mockMvc.perform(put("/api/merchants/{merchantId}/cashback-config", merchantId)
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"ratePercent":2.50,"perTransactionCap":0.00,"monthlyCap":0.00,"actor":"admin"}
                """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.perTransactionCap").value(0.00));
  }

  @Test
  void createConfigRejectsUnknownMerchant() throws Exception {
    mockMvc.perform(put("/api/merchants/{merchantId}/cashback-config", 999999L)
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"ratePercent":2.50,"perTransactionCap":5.00,"monthlyCap":50.00,"actor":"admin"}
                """))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.title").value("Merchant not found"));
  }

  @Test
  void getConfigReportsNoConfigurationDistinctlyForUnconfiguredMerchant() throws Exception {
    var merchantId = merchantRepository.findAll().get(1).getId();

    mockMvc.perform(get("/api/merchants/{merchantId}/cashback-config", merchantId))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.title").value("No configuration"));
  }

  @Test
  void updatingConfigDoesNotAffectPastEffectiveValues() throws Exception {
    var merchantId = merchantRepository.findAll().getFirst().getId();

    mockMvc.perform(put("/api/merchants/{merchantId}/cashback-config", merchantId)
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"ratePercent":1.00,"perTransactionCap":5.00,"monthlyCap":50.00,"actor":"admin"}
                """))
        .andExpect(status().isOk());

    var beforeSecondChange = Instant.now();
    Thread.sleep(10);

    mockMvc.perform(put("/api/merchants/{merchantId}/cashback-config", merchantId)
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"ratePercent":2.50,"perTransactionCap":10.00,"monthlyCap":100.00,"actor":"admin"}
                """))
        .andExpect(status().isOk());

    mockMvc.perform(get("/api/merchants/{merchantId}/cashback-config", merchantId)
            .param("asOf", beforeSecondChange.toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.ratePercent").value(1.00));

    mockMvc.perform(get("/api/merchants/{merchantId}/cashback-config", merchantId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.ratePercent").value(2.50));
  }

  @Test
  void deactivateThenReactivateResumesLastValues() throws Exception {
    var merchantId = merchantRepository.findAll().getFirst().getId();

    mockMvc.perform(put("/api/merchants/{merchantId}/cashback-config", merchantId)
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"ratePercent":2.50,"perTransactionCap":5.00,"monthlyCap":50.00,"actor":"admin"}
                """))
        .andExpect(status().isOk());

    mockMvc.perform(post("/api/merchants/{merchantId}/cashback-config/deactivate", merchantId)
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"actor":"admin"}
                """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("DEACTIVATED"));

    mockMvc.perform(post("/api/merchants/{merchantId}/cashback-config/reactivate", merchantId)
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"actor":"admin"}
                """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("ACTIVE"))
        .andExpect(jsonPath("$.ratePercent").value(2.50));
  }

  @Test
  void deactivateRejectsMerchantWithNoConfig() throws Exception {
    var merchantId = merchantRepository.findAll().get(1).getId();

    mockMvc.perform(post("/api/merchants/{merchantId}/cashback-config/deactivate", merchantId)
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"actor":"admin"}
                """))
        .andExpect(status().isBadRequest());
  }
}
