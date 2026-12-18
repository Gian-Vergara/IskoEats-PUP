package com.iskoeats.auth;

import com.iskoeats.accounts.Account;
import com.iskoeats.accounts.AccountRepository;
import com.iskoeats.accounts.AccountRole;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;

@Service
public class LoginHandoffService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String INVALID_TICKET_MESSAGE = "The login handoff is invalid or expired.";

    private final AccountRepository accounts;
    private final LoginHandoffRepository handoffs;
    private final Duration ticketTtl;
    private final Map<AccountRole, PortalTarget> portalTargets;

    public LoginHandoffService(
        AccountRepository accounts,
        LoginHandoffRepository handoffs,
        @Value("${iskoeats.auth.handoff-ttl:60s}") Duration ticketTtl,
        @Value("${iskoeats.auth.portal.customer-frontend-origin:http://customer.localhost:5500}")
        String customerFrontendOrigin,
        @Value("${iskoeats.auth.portal.customer-api-host:customer.localhost}")
        String customerApiHost,
        @Value("${iskoeats.auth.portal.vendor-frontend-origin:http://vendor.localhost:5500}")
        String vendorFrontendOrigin,
        @Value("${iskoeats.auth.portal.vendor-api-host:vendor.localhost}")
        String vendorApiHost,
        @Value("${iskoeats.auth.portal.admin-frontend-origin:http://admin.localhost:5500}")
        String adminFrontendOrigin,
        @Value("${iskoeats.auth.portal.admin-api-host:admin.localhost}")
        String adminApiHost
    ) {
        if (ticketTtl.isZero() || ticketTtl.isNegative()) {
            throw new IllegalArgumentException("The login handoff lifetime must be positive.");
        }

        this.accounts = accounts;
        this.handoffs = handoffs;
        this.ticketTtl = ticketTtl;
        this.portalTargets = Map.of(
            AccountRole.CUSTOMER, new PortalTarget(customerFrontendOrigin, customerApiHost),
            AccountRole.VENDOR, new PortalTarget(vendorFrontendOrigin, vendorApiHost),
            AccountRole.ADMIN, new PortalTarget(adminFrontendOrigin, adminApiHost)
        );
    }

    @Transactional
    public LoginHandoffResponse issue(Account account) {
        PortalTarget target = portalTargets.get(account.getRole());
        if (target == null) {
            throw new IllegalArgumentException("This account role has no configured login destination.");
        }

        Instant now = Instant.now();
        handoffs.deleteByExpiresAtBefore(now);

        byte[] randomBytes = new byte[32];
        RANDOM.nextBytes(randomBytes);
        String rawTicket = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
        String tokenHash = hash(rawTicket);
        String apiHost = normalizeHost(target.apiHost());

        handoffs.save(new LoginHandoff(
            tokenHash,
            account.getId(),
            account.getRole(),
            apiHost,
            now.plus(ticketTtl)
        ));

        String redirectUrl = target.frontendOrigin().replaceAll("/+$", "")
            + "/Login/complete.html#ticket="
            + URLEncoder.encode(rawTicket, StandardCharsets.UTF_8);
        return new LoginHandoffResponse(account.getRole().name(), redirectUrl);
    }

    @Transactional(noRollbackFor = BadCredentialsException.class)
    public AccountPrincipal consume(String rawTicket, String requestApiHost) {
        if (rawTicket == null || rawTicket.isBlank() || rawTicket.length() > 128) {
            throw invalidTicket();
        }

        String tokenHash = hash(rawTicket);
        LoginHandoff handoff = handoffs.findById(tokenHash).orElseThrow(this::invalidTicket);
        Instant now = Instant.now();
        int consumed = handoffs.consumeIfAvailable(
            tokenHash,
            normalizeHost(requestApiHost),
            now,
            now
        );
        if (consumed != 1) {
            throw invalidTicket();
        }

        Account account = accounts.findById(handoff.getAccountId()).orElseThrow(this::invalidTicket);
        if (account.getRole() != handoff.getRole()) {
            throw invalidTicket();
        }

        AccountPrincipal principal = new AccountPrincipal(account);
        if (!principal.isEnabled()) {
            throw invalidTicket();
        }
        return principal;
    }

    private static String hash(String rawTicket) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest(rawTicket.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available.", exception);
        }
    }

    private static String normalizeHost(String host) {
        return host.trim().toLowerCase(Locale.ROOT);
    }

    private BadCredentialsException invalidTicket() {
        return new BadCredentialsException(INVALID_TICKET_MESSAGE);
    }

    private record PortalTarget(String frontendOrigin, String apiHost) {
        private PortalTarget {
            URI origin = URI.create(frontendOrigin);
            if (origin.getHost() == null
                || !("http".equalsIgnoreCase(origin.getScheme())
                    || "https".equalsIgnoreCase(origin.getScheme()))
                || origin.getUserInfo() != null
                || origin.getQuery() != null || origin.getFragment() != null
                || (origin.getRawPath() != null && !origin.getRawPath().isEmpty()
                    && !"/".equals(origin.getRawPath()))) {
                throw new IllegalArgumentException("A portal frontend origin must be a plain origin URL.");
            }
            if (apiHost == null || apiHost.isBlank()) {
                throw new IllegalArgumentException("A portal API hostname is required.");
            }
            URI apiOrigin = URI.create("http://" + apiHost.trim());
            if (apiOrigin.getHost() == null || apiOrigin.getPort() != -1
                || (apiOrigin.getRawPath() != null && !apiOrigin.getRawPath().isEmpty())) {
                throw new IllegalArgumentException("A portal API host must contain only a hostname.");
            }
            apiHost = normalizeHost(apiOrigin.getHost());
        }
    }
}
