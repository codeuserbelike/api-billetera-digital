package com.orlandomo.wallet.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.orlandomo.wallet.domain.Account;
import com.orlandomo.wallet.domain.Role;
import com.orlandomo.wallet.domain.Transaction;
import com.orlandomo.wallet.domain.TransactionType;
import com.orlandomo.wallet.domain.User;
import com.orlandomo.wallet.dto.AmountOperationRequest;
import com.orlandomo.wallet.dto.TransactionResponse;
import com.orlandomo.wallet.dto.TransferRequest;
import com.orlandomo.wallet.exception.BusinessRuleException;
import com.orlandomo.wallet.exception.ForbiddenOperationException;
import com.orlandomo.wallet.repository.AccountRepository;
import com.orlandomo.wallet.repository.TransactionRepository;
import com.orlandomo.wallet.repository.UserRepository;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TransactionServiceTest {

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private TransactionRepository transactionRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private TransactionService transactionService;

    private User alice;
    private User bob;
    private Account aliceAccount;
    private Account bobAccount;

    @BeforeEach
    void setUp() {
        alice = new User("Alice Gomez", "alice@example.com", "hashed", Role.USER);
        bob = new User("Bob Perez", "bob@example.com", "hashed", Role.USER);

        aliceAccount = new Account("4010000001", "COP", alice);
        aliceAccount.credit(new BigDecimal("1000.00"));

        bobAccount = new Account("4010000002", "COP", bob);
        bobAccount.credit(new BigDecimal("200.00"));
    }

    @Test
    void depositIncreasesBalanceAndSavesTransaction() {
        when(accountRepository.findByAccountNumberForUpdate("4010000001")).thenReturn(Optional.of(aliceAccount));
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));

        TransactionResponse response = transactionService.deposit(
                "alice@example.com",
                new AmountOperationRequest("4010000001", new BigDecimal("500.00"), "Payroll")
        );

        assertEquals(new BigDecimal("1500.00"), aliceAccount.getBalance());
        assertEquals(TransactionType.DEPOSIT, response.type());
        assertEquals(new BigDecimal("500.00"), response.amount());
        verify(accountRepository).save(aliceAccount);
        verify(transactionRepository).save(any(Transaction.class));
    }

    @Test
    void withdrawWithInsufficientFundsThrowsBusinessRuleException() {
        when(accountRepository.findByAccountNumberForUpdate("4010000001")).thenReturn(Optional.of(aliceAccount));

        assertThrows(
                BusinessRuleException.class,
                () -> transactionService.withdraw(
                        "alice@example.com",
                        new AmountOperationRequest("4010000001", new BigDecimal("1500.00"), "Too much")
                )
        );

        assertEquals(new BigDecimal("1000.00"), aliceAccount.getBalance());
        verify(transactionRepository, never()).save(any());
    }

    @Test
    void transferMovesFundsAtomicallyBetweenAccounts() {
        when(accountRepository.findByAccountNumberForUpdate("4010000001")).thenReturn(Optional.of(aliceAccount));
        when(accountRepository.findByAccountNumberForUpdate("4010000002")).thenReturn(Optional.of(bobAccount));
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));

        TransactionResponse response = transactionService.transfer(
                "alice@example.com",
                new TransferRequest("4010000001", "4010000002", new BigDecimal("350.00"), "Rent")
        );

        assertEquals(new BigDecimal("650.00"), aliceAccount.getBalance());
        assertEquals(new BigDecimal("550.00"), bobAccount.getBalance());
        assertEquals(TransactionType.TRANSFER, response.type());
        assertEquals("4010000001", response.sourceAccountNumber());
        assertEquals("4010000002", response.targetAccountNumber());
    }

    @Test
    void transferToSameAccountThrowsBusinessRuleException() {
        assertThrows(
                BusinessRuleException.class,
                () -> transactionService.transfer(
                        "alice@example.com",
                        new TransferRequest("4010000001", "4010000001", new BigDecimal("100.00"), "Self")
                )
        );
    }

    @Test
    void transferWithInsufficientFundsThrowsBusinessRuleException() {
        when(accountRepository.findByAccountNumberForUpdate("4010000001")).thenReturn(Optional.of(aliceAccount));
        when(accountRepository.findByAccountNumberForUpdate("4010000002")).thenReturn(Optional.of(bobAccount));

        assertThrows(
                BusinessRuleException.class,
                () -> transactionService.transfer(
                        "alice@example.com",
                        new TransferRequest("4010000001", "4010000002", new BigDecimal("2000.00"), "Too big")
                )
        );

        assertEquals(new BigDecimal("1000.00"), aliceAccount.getBalance());
        assertEquals(new BigDecimal("200.00"), bobAccount.getBalance());
    }

    @Test
    void transferFromAnotherUsersAccountThrowsForbiddenOperationException() {
        when(accountRepository.findByAccountNumberForUpdate("4010000001")).thenReturn(Optional.of(aliceAccount));
        when(accountRepository.findByAccountNumberForUpdate("4010000002")).thenReturn(Optional.of(bobAccount));

        assertThrows(
                ForbiddenOperationException.class,
                () -> transactionService.transfer(
                        "bob@example.com",
                        new TransferRequest("4010000001", "4010000002", new BigDecimal("50.00"), "Unauthorized")
                )
        );
    }

    @Test
    void transferWithCurrencyMismatchThrowsBusinessRuleException() {
        Account usdAccount = new Account("4010000003", "USD", bob);
        when(accountRepository.findByAccountNumberForUpdate("4010000001")).thenReturn(Optional.of(aliceAccount));
        when(accountRepository.findByAccountNumberForUpdate("4010000003")).thenReturn(Optional.of(usdAccount));

        assertThrows(
                BusinessRuleException.class,
                () -> transactionService.transfer(
                        "alice@example.com",
                        new TransferRequest("4010000001", "4010000003", new BigDecimal("50.00"), "FX")
                )
        );
    }
}
