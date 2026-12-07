package com.orlandomo.wallet.controller;

import com.orlandomo.wallet.domain.AccountStatus;
import com.orlandomo.wallet.dto.AccountResponse;
import com.orlandomo.wallet.service.AccountService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
@Tag(name = "Admin", description = "Administrative account operations (ADMIN role required)")
public class AdminController {

    private final AccountService accountService;

    public AdminController(AccountService accountService) {
        this.accountService = accountService;
    }

    @GetMapping("/accounts")
    @Operation(summary = "List all accounts in the system")
    public ResponseEntity<List<AccountResponse>> listAllAccounts() {
        return ResponseEntity.ok(accountService.getAllAccounts());
    }

    @PatchMapping("/accounts/{accountNumber}/status")
    @Operation(summary = "Freeze or activate an account")
    public ResponseEntity<AccountResponse> updateStatus(
            @PathVariable String accountNumber,
            @RequestParam AccountStatus status
    ) {
        return ResponseEntity.ok(accountService.updateStatus(accountNumber, status));
    }
}
