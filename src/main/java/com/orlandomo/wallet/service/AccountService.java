package com.orlandomo.wallet.service;

import com.orlandomo.wallet.domain.Account;
import com.orlandomo.wallet.domain.AccountStatus;
import com.orlandomo.wallet.domain.Role;
import com.orlandomo.wallet.domain.User;
import com.orlandomo.wallet.dto.AccountResponse;
import com.orlandomo.wallet.dto.CreateAccountRequest;
import com.orlandomo.wallet.exception.ForbiddenOperationException;
import com.orlandomo.wallet.exception.ResourceNotFoundException;
import com.orlandomo.wallet.repository.AccountRepository;
import com.orlandomo.wallet.repository.UserRepository;
import java.security.SecureRandom;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService {

    private static final String DEFAULT_CURRENCY = "COP";
    private final SecureRandom random = new SecureRandom();

    private final AccountRepository accountRepository;
    private final UserRepository userRepository;

    public AccountService(AccountRepository accountRepository, UserRepository userRepository) {
        this.accountRepository = accountRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public AccountResponse createAccount(String userEmail, CreateAccountRequest request) {
        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        String currency = (request != null && request.currency() != null && !request.currency().isBlank())
                ? request.currency().trim().toUpperCase()
                : DEFAULT_CURRENCY;

        String accountNumber = generateUniqueAccountNumber();
        Account account = new Account(accountNumber, currency, user);
        Account saved = accountRepository.save(account);
        return WalletMapper.toAccountResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<AccountResponse> getMyAccounts(String userEmail) {
        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        return accountRepository.findByUserIdOrderByCreatedAtDesc(user.getId())
                .stream()
                .map(WalletMapper::toAccountResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public AccountResponse getAccount(String userEmail, String accountNumber) {
        User requester = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Account account = accountRepository.findByAccountNumber(accountNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + accountNumber));

        if (requester.getRole() != Role.ADMIN && !account.getUser().getId().equals(requester.getId())) {
            throw new ForbiddenOperationException("You do not have access to this account");
        }

        return WalletMapper.toAccountResponse(account);
    }

    @Transactional(readOnly = true)
    public List<AccountResponse> getAllAccounts() {
        return accountRepository.findAll()
                .stream()
                .map(WalletMapper::toAccountResponse)
                .toList();
    }

    @Transactional
    public AccountResponse updateStatus(String accountNumber, AccountStatus status) {
        Account account = accountRepository.findByAccountNumber(accountNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + accountNumber));
        account.setStatus(status);
        return WalletMapper.toAccountResponse(accountRepository.save(account));
    }

    private String generateUniqueAccountNumber() {
        String candidate;
        do {
            int number = 10_000_000 + random.nextInt(90_000_000);
            candidate = "40" + number;
        } while (accountRepository.existsByAccountNumber(candidate));
        return candidate;
    }
}
