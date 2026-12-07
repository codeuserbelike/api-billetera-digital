package com.orlandomo.wallet.service;

import com.orlandomo.wallet.domain.Account;
import com.orlandomo.wallet.domain.Transaction;
import com.orlandomo.wallet.dto.AccountResponse;
import com.orlandomo.wallet.dto.TransactionResponse;

public final class WalletMapper {

    private WalletMapper() {
    }

    public static AccountResponse toAccountResponse(Account account) {
        return new AccountResponse(
                account.getId(),
                account.getAccountNumber(),
                account.getBalance(),
                account.getCurrency(),
                account.getStatus(),
                account.getCreatedAt()
        );
    }

    public static TransactionResponse toTransactionResponse(Transaction tx) {
        return new TransactionResponse(
                tx.getReference(),
                tx.getType(),
                tx.getAmount(),
                tx.getDescription(),
                tx.getSourceAccount() != null ? tx.getSourceAccount().getAccountNumber() : null,
                tx.getTargetAccount() != null ? tx.getTargetAccount().getAccountNumber() : null,
                tx.getCreatedAt()
        );
    }
}
