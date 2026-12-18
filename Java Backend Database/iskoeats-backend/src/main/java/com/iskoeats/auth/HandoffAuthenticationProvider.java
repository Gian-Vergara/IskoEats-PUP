package com.iskoeats.auth;

import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;

public class HandoffAuthenticationProvider implements AuthenticationProvider {
    private final LoginHandoffService handoffs;

    public HandoffAuthenticationProvider(LoginHandoffService handoffs) {
        this.handoffs = handoffs;
    }

    @Override
    public Authentication authenticate(Authentication authentication) throws AuthenticationException {
        HandoffAuthenticationToken token = (HandoffAuthenticationToken) authentication;
        AccountPrincipal principal = handoffs.consume(
            (String) token.getCredentials(),
            token.getTargetApiHost()
        );
        return HandoffAuthenticationToken.authenticated(principal);
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return HandoffAuthenticationToken.class.isAssignableFrom(authentication);
    }
}
