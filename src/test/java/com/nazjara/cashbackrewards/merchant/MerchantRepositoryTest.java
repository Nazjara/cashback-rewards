package com.nazjara.cashbackrewards.merchant;

import com.nazjara.cashbackrewards.merchant.dao.MerchantRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
class MerchantRepositoryTest {

  @Autowired
  private MerchantRepository merchantRepository;

  @Test
  void seededMerchantsAreRetrievableById() {
    var merchants = merchantRepository.findAll();

    assertThat(merchants).hasSizeGreaterThanOrEqualTo(2);
    assertThat(merchantRepository.findById(merchants.getFirst().getId())).isPresent();
  }

  @Test
  void findByIdForUpdateReturnsMerchantWhenPresent() {
    var merchantId = merchantRepository.findAll().getFirst().getId();

    var found = merchantRepository.findByIdForUpdate(merchantId);

    assertThat(found).isPresent();
    assertThat(found.get().getId()).isEqualTo(merchantId);
  }

  @Test
  void findByIdForUpdateReturnsEmptyForUnknownMerchant() {
    var found = merchantRepository.findByIdForUpdate(999999L);

    assertThat(found).isEmpty();
  }
}
