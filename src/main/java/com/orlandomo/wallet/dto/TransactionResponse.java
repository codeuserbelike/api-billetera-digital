package com.orlandomo.wallet.dto;

import com.orlandomo.wallet.domain.TransactionType;
import java.math.BigDecimal;
import java.time.Instant;

public record TransactionResponse(
        String reference,
        TransactionType type,
        BigDecimal amount,
        String description,
        String sourceAccountNumber,
        String targetAccountNumber,
        Instant createdAt
) {
}
