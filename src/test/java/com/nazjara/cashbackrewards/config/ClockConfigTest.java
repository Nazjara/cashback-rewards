package com.nazjara.cashbackrewards.config;

import java.time.Clock;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class ClockConfigTest {

  @Autowired
  private Clock clock;

  @Test
  void clockBeanUsesUtcZone() {
    assertThat(clock.getZone()).isEqualTo(ZoneOffset.UTC);
  }
}
