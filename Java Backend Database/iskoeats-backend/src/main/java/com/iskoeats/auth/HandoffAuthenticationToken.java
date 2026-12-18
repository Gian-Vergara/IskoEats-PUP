package com.iskoeats.auth;

import org.springframework.security.authentication.AbstractAuthenticationToken;

import java.util.List;

public final class HandoffAuthenticationToken extends AbstractAuthenticationToken {
    private final String ticket;
    private final String targetApiHost;
    private final AccountPrincipal principal;

    private HandoffAuthenticationToken(
        String ticket,
        String targetApiHost,
        AccountPrincipal principal
    ) {
        super(principal == null ? List.of() : principal.getAuthorities());
        this.ticket = ticket;
        this.targetApiHost = targetApiHost;
        this.principal = principal;
        setAuthenticated(principal != null);
    }

    public static HandoffAuthenticationToken unauthenticated(String ticket, String targetApiHost) {
        return new HandoffAuthenticationToken(ticket, targetApiHost, null);
    }

    public static HandoffAuthenticationToken authenticated(AccountPrincipal principal) {
        return new HandoffAuthenticationToken(null, null, principal);
    }

    @Override
    public Object getCredentials() {
        return ticket;
    }

    @Override
    public Object getPrincipal() {
        return principal == null ? "" : principal;
    }

    public String getTargetApiHost() {
        return targetApiHost;
    }
}
