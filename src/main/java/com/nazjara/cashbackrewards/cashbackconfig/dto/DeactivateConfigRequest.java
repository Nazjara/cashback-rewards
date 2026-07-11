package com.nazjara.cashbackrewards.cashbackconfig.dto;

import jakarta.validation.constraints.NotBlank;

public record DeactivateConfigRequest(@NotBlank String actor) {
}
