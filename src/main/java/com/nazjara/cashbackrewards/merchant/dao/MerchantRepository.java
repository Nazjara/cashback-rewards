package com.nazjara.cashbackrewards.merchant.dao;

import com.nazjara.cashbackrewards.merchant.model.Merchant;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MerchantRepository extends JpaRepository<Merchant, Long> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select m from Merchant m where m.id = :id")
  Optional<Merchant> findByIdForUpdate(@Param("id") Long id);
}
