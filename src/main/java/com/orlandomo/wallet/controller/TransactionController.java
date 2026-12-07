package com.orlandomo.wallet.controller;

import com.orlandomo.wallet.dto.AmountOperationRequest;
import com.orlandomo.wallet.dto.TransactionResponse;
import com.orlandomo.wallet.dto.TransferRequest;
import com.orlandomo.wallet.service.TransactionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.Instant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/transactions")
@Tag(name = "Transactions", description = "Deposits, withdrawals, atomic transfers, and history")
public class TransactionController {

    private final TransactionService transactionService;

    public TransactionController(TransactionService transactionService) {
        this.transactionService = transactionService;
    }

    @PostMapping("/deposit")
    @Operation(summary = "Deposit money into an owned account")
    public ResponseEntity<TransactionResponse> deposit(
            Authentication authentication,
            @Valid @RequestBody AmountOperationRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(transactionService.deposit(authentication.getName(), request));
    }

    @PostMapping("/withdraw")
    @Operation(summary = "Withdraw money from an owned account")
    public ResponseEntity<TransactionResponse> withdraw(
            Authentication authentication,
            @Valid @RequestBody AmountOperationRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(transactionService.withdraw(authentication.getName(), request));
    }

    @PostMapping("/transfer")
    @Operation(summary = "Transfer money atomically between two accounts")
    public ResponseEntity<TransactionResponse> transfer(
            Authentication authentication,
            @Valid @RequestBody TransferRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(transactionService.transfer(authentication.getName(), request));
    }

    @GetMapping("/account/{accountNumber}")
    @Operation(summary = "Get paginated transaction history for an account with optional date filters")
    public ResponseEntity<Page<TransactionResponse>> getHistory(
            Authentication authentication,
            @PathVariable String accountNumber,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ResponseEntity.ok(
                transactionService.getHistory(authentication.getName(), accountNumber, from, to, pageable)
        );
    }
}
