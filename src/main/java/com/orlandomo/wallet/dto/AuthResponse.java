package com.orlandomo.wallet.dto;

public record AuthResponse(
        String token,
        String tokenType,
        long expiresInMs,
        String email,
        String role
) {
}
