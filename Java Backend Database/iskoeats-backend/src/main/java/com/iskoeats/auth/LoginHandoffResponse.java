package com.iskoeats.auth;

public record LoginHandoffResponse(
    String role,
    String redirectUrl
) {
}
