package com.orlandomo.wallet.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.orlandomo.wallet.dto.AmountOperationRequest;
import com.orlandomo.wallet.dto.CreateAccountRequest;
import com.orlandomo.wallet.dto.LoginRequest;
import com.orlandomo.wallet.dto.RegisterRequest;
import com.orlandomo.wallet.dto.TransferRequest;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class WalletIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void unauthenticatedRequestReturns401() throws Exception {
        mockMvc.perform(get("/api/v1/accounts"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void fullAuthDepositTransferAndHistoryFlow() throws Exception {
        String aliceToken = registerUser("Alice Integration", "alice.int@example.com", "Password123!");
        String bobToken = registerUser("Bob Integration", "bob.int@example.com", "Password123!");

        // Login works as well
        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginRequest("alice.int@example.com", "Password123!"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn();
        aliceToken = extractField(loginResult, "token");

        // Create accounts
        String aliceAccount = createAccount(aliceToken, "COP");
        String bobAccount = createAccount(bobToken, "COP");

        // Deposit 1000.00 into Alice's account
        mockMvc.perform(post("/api/v1/transactions/deposit")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AmountOperationRequest(aliceAccount, new BigDecimal("1000.00"), "Initial deposit"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("DEPOSIT"))
                .andExpect(jsonPath("$.amount").value(1000.00));

        // Transfer 250.00 from Alice to Bob
        mockMvc.perform(post("/api/v1/transactions/transfer")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new TransferRequest(aliceAccount, bobAccount, new BigDecimal("250.00"), "Lunch split"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("TRANSFER"))
                .andExpect(jsonPath("$.sourceAccountNumber").value(aliceAccount))
                .andExpect(jsonPath("$.targetAccountNumber").value(bobAccount));

        // Verify updated balances
        mockMvc.perform(get("/api/v1/accounts/" + aliceAccount)
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(750.00));

        mockMvc.perform(get("/api/v1/accounts/" + bobAccount)
                        .header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(250.00));

        // Alice cannot withdraw from Bob's account (403)
        mockMvc.perform(post("/api/v1/transactions/withdraw")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AmountOperationRequest(bobAccount, new BigDecimal("50.00"), "Steal"))))
                .andExpect(status().isForbidden());

        // Paginated history for Alice
        mockMvc.perform(get("/api/v1/transactions/account/" + aliceAccount)
                        .header("Authorization", "Bearer " + aliceToken)
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        // Regular USER cannot access admin endpoint
        mockMvc.perform(get("/api/v1/admin/accounts")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isForbidden());
    }

    private String registerUser(String fullName, String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterRequest(fullName, email, password))))
                .andExpect(status().isCreated())
                .andReturn();
        return extractField(result, "token");
    }

    private String createAccount(String token, String currency) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/accounts")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateAccountRequest(currency))))
                .andExpect(status().isCreated())
                .andReturn();
        return extractField(result, "accountNumber");
    }

    private String extractField(MvcResult result, String field) throws Exception {
        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        return node.get(field).asString();
    }
}
