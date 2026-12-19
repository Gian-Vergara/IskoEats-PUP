package com.iskoeats.auth;

import com.iskoeats.accounts.AccountResponse;
import com.iskoeats.accounts.AccountRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private static final Logger log = LoggerFactory.getLogger(AuthController.class);

    private final AuthenticationManager authenticationManager;
    private final AccountRepository accounts;
    private final LoginHandoffService handoffs;
    private final SessionAuthenticationStrategy sessionAuthenticationStrategy;
    private final SecurityContextRepository securityContextRepository;

    public AuthController(
        AuthenticationManager authenticationManager,
        AccountRepository accounts,
        LoginHandoffService handoffs,
        SessionAuthenticationStrategy sessionAuthenticationStrategy,
        SecurityContextRepository securityContextRepository
    ) {
        this.authenticationManager = authenticationManager;
        this.accounts = accounts;
        this.handoffs = handoffs;
        this.sessionAuthenticationStrategy = sessionAuthenticationStrategy;
        this.securityContextRepository = securityContextRepository;
    }

    @GetMapping("/csrf")
    public Map<String, String> csrfToken(CsrfToken csrfToken, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return Map.of("token", csrfToken.getToken());
    }

    @GetMapping("/me")
    public ResponseEntity<?> currentAccount(
        @AuthenticationPrincipal AccountPrincipal principal,
        HttpServletResponse response
    ) {
        response.setHeader("Cache-Control", "no-store");
        return accounts.findById(principal.account().getId())
            .<ResponseEntity<?>>map(account -> ResponseEntity.ok(AccountResponse.from(account)))
            .orElseGet(() -> ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
                "code", "account-deleted",
                "message", "This account has been permanently deleted."
            )));
    }

    @PostMapping(value = "/login", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public ResponseEntity<?> login(
        @RequestParam String email,
        @RequestParam String password
    ) {
        log.info("AUTH_DIAG event=login_controller_entered");
        try {
            Authentication authentication = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(email, password)
            );
            AccountPrincipal principal = (AccountPrincipal) authentication.getPrincipal();
            return ResponseEntity.ok(handoffs.issue(principal.account()));
        } catch (AuthenticationException exception) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
                "message",
                "Invalid email or password, or this account is not permitted to sign in."
            ));
        }
    }

    @PostMapping(value = "/exchange", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> exchange(
        @Valid @RequestBody HandoffExchangeRequest request,
        HttpServletRequest servletRequest,
        HttpServletResponse servletResponse
    ) {
        try {
            Authentication authentication = authenticationManager.authenticate(
                HandoffAuthenticationToken.unauthenticated(
                    request.ticket(),
                    servletRequest.getServerName()
                )
            );
            AccountPrincipal principal = (AccountPrincipal) authentication.getPrincipal();

            sessionAuthenticationStrategy.onAuthentication(
                authentication,
                servletRequest,
                servletResponse
            );

            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(authentication);
            SecurityContextHolder.setContext(context);
            securityContextRepository.saveContext(context, servletRequest, servletResponse);

            HttpSession session = servletRequest.getSession(false);
            Object storedContext = session == null
                ? null
                : session.getAttribute(PortalSecurityContextRepository.sessionContextAttributeName(
                    principal.account().getRole()
                ));
            boolean contextPresent = storedContext instanceof SecurityContext;
            boolean authenticated = storedContext instanceof SecurityContext savedContext
                && savedContext.getAuthentication() != null
                && savedContext.getAuthentication().isAuthenticated()
                && !(savedContext.getAuthentication() instanceof AnonymousAuthenticationToken);
            log.info("SESSION_DIAG event=exchange_saved sessionPresent={} contextPresent={} authenticated={}",
                session != null, contextPresent, authenticated);

            return ResponseEntity.ok(AccountResponse.from(principal.account()));
        } catch (AuthenticationException exception) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
                "message",
                "The login handoff is invalid or expired."
            ));
        }
    }
}
