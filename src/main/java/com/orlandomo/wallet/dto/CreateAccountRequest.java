package com.orlandomo.wallet.dto;

import jakarta.validation.constraints.Pattern;

public record CreateAccountRequest(
        @Pattern(regexp = "^[A-Z]{3}$", message = "Currency must be a 3-letter ISO code (e.g. COP, USD)")
        String currency
) {
}
