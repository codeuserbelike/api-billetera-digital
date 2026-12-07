package com.orlandomo.wallet.service;

import com.orlandomo.wallet.domain.Account;
import com.orlandomo.wallet.domain.AccountStatus;
import com.orlandomo.wallet.domain.Role;
import com.orlandomo.wallet.domain.Transaction;
import com.orlandomo.wallet.domain.TransactionType;
import com.orlandomo.wallet.domain.User;
import com.orlandomo.wallet.dto.AmountOperationRequest;
import com.orlandomo.wallet.dto.TransactionResponse;
import com.orlandomo.wallet.dto.TransferRequest;
import com.orlandomo.wallet.exception.BusinessRuleException;
import com.orlandomo.wallet.exception.ForbiddenOperationException;
import com.orlandomo.wallet.exception.ResourceNotFoundException;
import com.orlandomo.wallet.repository.AccountRepository;
import com.orlandomo.wallet.repository.TransactionRepository;
import com.orlandomo.wallet.repository.UserRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TransactionService {

    private static final Instant MAX_INSTANT = Instant.parse("2999-12-31T23:59:59Z");

    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final UserRepository userRepository;

    public TransactionService(
            AccountRepository accountRepository,
            TransactionRepository transactionRepository,
            UserRepository userRepository
    ) {
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public TransactionResponse deposit(String userEmail, AmountOperationRequest request) {
        BigDecimal amount = normalizePositiveAmount(request.amount());
        Account account = lockAccount(request.accountNumber());
        verifyOwnership(account, userEmail);
        verifyActive(account);

        account.credit(amount);
        accountRepository.save(account);

        Transaction tx = new Transaction(
                TransactionType.DEPOSIT,
                amount,
                request.description(),
                null,
                account
        );
        return WalletMapper.toTransactionResponse(transactionRepository.save(tx));
    }

    @Transactional
    public TransactionResponse withdraw(String userEmail, AmountOperationRequest request) {
        BigDecimal amount = normalizePositiveAmount(request.amount());
        Account account = lockAccount(request.accountNumber());
        verifyOwnership(account, userEmail);
        verifyActive(account);
        verifySufficientFunds(account, amount);

        account.debit(amount);
        accountRepository.save(account);

        Transaction tx = new Transaction(
                TransactionType.WITHDRAWAL,
                amount,
                request.description(),
                account,
                null
        );
        return WalletMapper.toTransactionResponse(transactionRepository.save(tx));
    }

    @Transactional
    public TransactionResponse transfer(String userEmail, TransferRequest request) {
        if (request.sourceAccountNumber().equals(request.targetAccountNumber())) {
            throw new BusinessRuleException("Source and target accounts must be different");
        }

        BigDecimal amount = normalizePositiveAmount(request.amount());

        // Lock in deterministic order to avoid database deadlocks on concurrent opposite transfers
        Account first;
        Account second;
        if (request.sourceAccountNumber().compareTo(request.targetAccountNumber()) < 0) {
            first = lockAccount(request.sourceAccountNumber());
            second = lockAccount(request.targetAccountNumber());
        } else {
            second = lockAccount(request.targetAccountNumber());
            first = lockAccount(request.sourceAccountNumber());
        }

        Account source = first.getAccountNumber().equals(request.sourceAccountNumber()) ? first : second;
        Account target = source == first ? second : first;

        verifyOwnership(source, userEmail);
        verifyActive(source);
        verifyActive(target);

        if (!source.getCurrency().equals(target.getCurrency())) {
            throw new BusinessRuleException("Currency mismatch between source and target accounts");
        }

        verifySufficientFunds(source, amount);

        source.debit(amount);
        target.credit(amount);
        accountRepository.save(source);
        accountRepository.save(target);

        Transaction tx = new Transaction(
                TransactionType.TRANSFER,
                amount,
                request.description(),
                source,
                target
        );
        return WalletMapper.toTransactionResponse(transactionRepository.save(tx));
    }

    @Transactional(readOnly = true)
    public Page<TransactionResponse> getHistory(
            String userEmail,
            String accountNumber,
            Instant from,
            Instant to,
            Pageable pageable
    ) {
        User requester = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Account account = accountRepository.findByAccountNumber(accountNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + accountNumber));

        if (requester.getRole() != Role.ADMIN && !account.getUser().getId().equals(requester.getId())) {
            throw new ForbiddenOperationException("You do not have access to this account");
        }

        Instant effectiveFrom = from != null ? from : Instant.EPOCH;
        Instant effectiveTo = to != null ? to : MAX_INSTANT;
        if (effectiveFrom.isAfter(effectiveTo)) {
            throw new BusinessRuleException("'from' date must not be after 'to' date");
        }

        return transactionRepository
                .findAccountHistory(account.getId(), effectiveFrom, effectiveTo, pageable)
                .map(WalletMapper::toTransactionResponse);
    }

    private Account lockAccount(String accountNumber) {
        return accountRepository.findByAccountNumberForUpdate(accountNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + accountNumber));
    }

    private BigDecimal normalizePositiveAmount(BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessRuleException("Amount must be greater than zero");
        }
        return amount.setScale(2, RoundingMode.HALF_UP);
    }

    private void verifyOwnership(Account account, String userEmail) {
        if (!account.getUser().getEmail().equals(userEmail)) {
            throw new ForbiddenOperationException("You can only operate on your own accounts");
        }
    }

    private void verifyActive(Account account) {
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new BusinessRuleException("Account is not active: " + account.getAccountNumber());
        }
    }

    private void verifySufficientFunds(Account account, BigDecimal amount) {
        if (account.getBalance().compareTo(amount) < 0) {
            throw new BusinessRuleException("Insufficient funds in account: " + account.getAccountNumber());
        }
    }
}
