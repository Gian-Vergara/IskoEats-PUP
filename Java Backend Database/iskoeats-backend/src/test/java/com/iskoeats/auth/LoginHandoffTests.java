package com.iskoeats.auth;

import com.iskoeats.accounts.Account;
import com.iskoeats.accounts.AccountRepository;
import com.iskoeats.accounts.AccountRole;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class LoginHandoffTests {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private LoginHandoffRepository handoffs;

    @Autowired
    private LoginHandoffService handoffService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void loginCreatesHandoffWithoutCreatingAnAuthenticatedSession() throws Exception {
        Account customer = newAccount(AccountRole.CUSTOMER, "ValidPassword!2026");
        Csrf csrf = csrfFor(mockMvc, "auth.localhost");

        MvcResult result = mockMvc.perform(post("/api/auth/login")
                .with(host("auth.localhost"))
                .cookie(csrf.cookie())
                .header("X-XSRF-TOKEN", csrf.token())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("email", customer.getEmail())
                .param("password", "ValidPassword!2026"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.role").value("CUSTOMER"))
            .andExpect(jsonPath("$.redirectUrl").value(org.hamcrest.Matchers.containsString(
                "http://customer.localhost:5500/Login/complete.html#ticket="
            )))
            .andReturn();

        assertNull(result.getResponse().getCookie("JSESSIONID"));
        assertNull(result.getRequest().getSession(false));
    }

    @Test
    void invalidCredentialsDoNotIssueAHandoff() throws Exception {
        Account customer = newAccount(AccountRole.CUSTOMER, "ValidPassword!2026");
        Csrf csrf = csrfFor(mockMvc, "auth.localhost");

        mockMvc.perform(post("/api/auth/login")
                .with(host("auth.localhost"))
                .cookie(csrf.cookie())
                .header("X-XSRF-TOKEN", csrf.token())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("email", customer.getEmail())
                .param("password", "WrongPassword!2026"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    void loginAndExchangeStillRequireCsrf() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                .with(host("auth.localhost"))
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("email", "customer@example.test")
                .param("password", "ValidPassword!2026"))
            .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/auth/exchange")
                .with(host("customer.localhost"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"ticket\":\"not-a-valid-ticket\"}"))
            .andExpect(status().isForbidden());
    }

    @Test
    void productionFrontendCanPreflightCredentialedApiPosts() throws Exception {
        mockMvc.perform(options("/api/reports")
                .header("Origin", "https://iskoeats-pup.vercel.app")
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers",
                    "content-type,x-xsrf-token,x-iskoeats-portal"))
            .andExpect(status().isOk())
            .andExpect(header().string("Access-Control-Allow-Origin", "https://iskoeats-pup.vercel.app"))
            .andExpect(header().string("Access-Control-Allow-Credentials", "true"));
    }

    @Test
    void exchangeSavesTheAuthenticatedContextInTheDestinationSession() throws Exception {
        Account customer = newAccount(AccountRole.CUSTOMER, "ValidPassword!2026");
        String ticket = ticketFrom(handoffService.issue(customer).redirectUrl());
        Csrf csrf = csrfFor(mockMvc, "customer.localhost");

        MvcResult exchange = mockMvc.perform(post("/api/auth/exchange")
                .with(host("customer.localhost"))
                .cookie(csrf.cookie())
                .header("X-XSRF-TOKEN", csrf.token())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new HandoffExchangeRequest(ticket))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.role").value("CUSTOMER"))
            .andReturn();

        MockHttpSession authenticatedSession =
            (MockHttpSession) exchange.getRequest().getSession(false);
        assertNotNull(authenticatedSession);
        assertNotNull(authenticatedSession.getAttribute(
            PortalSecurityContextRepository.sessionContextAttributeName(AccountRole.CUSTOMER)
        ));

        mockMvc.perform(get("/api/auth/me")
                .with(host("customer.localhost"))
                .header(PortalSecurityContextRepository.PORTAL_ROLE_HEADER, "CUSTOMER")
                .session(authenticatedSession))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.email").value(customer.getEmail()))
            .andExpect(jsonPath("$.role").value("CUSTOMER"));

        Csrf refreshedCsrf = csrfFor(mockMvc, "customer.localhost");
        assertNotEquals(csrf.token(), refreshedCsrf.token());
        mockMvc.perform(post("/api/auth/logout")
                .with(host("customer.localhost"))
                .session(authenticatedSession)
                .cookie(refreshedCsrf.cookie())
                .header("X-XSRF-TOKEN", refreshedCsrf.token())
                .header(PortalSecurityContextRepository.PORTAL_ROLE_HEADER, "CUSTOMER"))
            .andExpect(status().isOk());
        assertTrue(authenticatedSession.isInvalid());
    }

    @Test
    void portalSessionsCanShareOneBrowserSessionAndLogoutIndependently() throws Exception {
        Account customer = newAccount(AccountRole.CUSTOMER, "ValidPassword!2026");
        Account vendor = newAccount(AccountRole.VENDOR, "ValidPassword!2026", "verified");
        Account admin = newAccount(AccountRole.ADMIN, "ValidPassword!2026");
        Csrf customerCsrf = csrfFor(mockMvc, "customer.localhost");
        String customerTicket = ticketFrom(handoffService.issue(customer).redirectUrl());

        MvcResult customerExchange = mockMvc.perform(post("/api/auth/exchange")
                .with(host("customer.localhost"))
                .cookie(customerCsrf.cookie())
                .header("X-XSRF-TOKEN", customerCsrf.token())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new HandoffExchangeRequest(customerTicket))))
            .andExpect(status().isOk())
            .andReturn();
        MockHttpSession sharedSession =
            (MockHttpSession) customerExchange.getRequest().getSession(false);
        assertNotNull(sharedSession);

        Csrf vendorCsrf = csrfFor(mockMvc, "vendor.localhost");
        String vendorTicket = ticketFrom(handoffService.issue(vendor).redirectUrl());
        mockMvc.perform(post("/api/auth/exchange")
                .with(host("vendor.localhost"))
                .session(sharedSession)
                .cookie(vendorCsrf.cookie())
                .header("X-XSRF-TOKEN", vendorCsrf.token())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new HandoffExchangeRequest(vendorTicket))))
            .andExpect(status().isOk());

        Csrf adminCsrf = csrfFor(mockMvc, "admin.localhost");
        String adminTicket = ticketFrom(handoffService.issue(admin).redirectUrl());
        mockMvc.perform(post("/api/auth/exchange")
                .with(host("admin.localhost"))
                .session(sharedSession)
                .cookie(adminCsrf.cookie())
                .header("X-XSRF-TOKEN", adminCsrf.token())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new HandoffExchangeRequest(adminTicket))))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/auth/me")
                .with(host("customer.localhost"))
                .session(sharedSession)
                .header(PortalSecurityContextRepository.PORTAL_ROLE_HEADER, "CUSTOMER"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.email").value(customer.getEmail()));
        mockMvc.perform(get("/api/auth/me")
                .with(host("vendor.localhost"))
                .session(sharedSession)
                .header(PortalSecurityContextRepository.PORTAL_ROLE_HEADER, "VENDOR"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.email").value(vendor.getEmail()));
        mockMvc.perform(get("/api/auth/me")
                .with(host("admin.localhost"))
                .session(sharedSession)
                .header(PortalSecurityContextRepository.PORTAL_ROLE_HEADER, "ADMIN"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.email").value(admin.getEmail()));

        Csrf logoutCsrf = csrfFor(mockMvc, "vendor.localhost");
        mockMvc.perform(post("/api/auth/logout")
                .with(host("vendor.localhost"))
                .session(sharedSession)
                .cookie(logoutCsrf.cookie())
                .header("X-XSRF-TOKEN", logoutCsrf.token())
                .header(PortalSecurityContextRepository.PORTAL_ROLE_HEADER, "VENDOR"))
            .andExpect(status().isOk());

        assertFalse(sharedSession.isInvalid());
        mockMvc.perform(get("/api/auth/me")
                .with(host("customer.localhost"))
                .session(sharedSession)
                .header(PortalSecurityContextRepository.PORTAL_ROLE_HEADER, "CUSTOMER"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.email").value(customer.getEmail()));
        mockMvc.perform(get("/api/auth/me")
                .with(host("admin.localhost"))
                .session(sharedSession)
                .header(PortalSecurityContextRepository.PORTAL_ROLE_HEADER, "ADMIN"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.email").value(admin.getEmail()));
        mockMvc.perform(get("/api/auth/me")
                .with(host("vendor.localhost"))
                .session(sharedSession)
                .header(PortalSecurityContextRepository.PORTAL_ROLE_HEADER, "VENDOR"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void exchangeRejectsReplayAndDoesNotConsumeATicketAtTheWrongHost() {
        Account vendor = newAccount(AccountRole.VENDOR, "ValidPassword!2026", "verified");
        String ticket = ticketFrom(handoffService.issue(vendor).redirectUrl());

        assertThrows(
            BadCredentialsException.class,
            () -> handoffService.consume(ticket, "customer.localhost")
        );
        assertEquals(AccountRole.VENDOR, handoffService.consume(ticket, "vendor.localhost").account().getRole());
        assertThrows(
            BadCredentialsException.class,
            () -> handoffService.consume(ticket, "vendor.localhost")
        );
    }

    @Test
    void concurrentExchangesCanConsumeTheSameTicketOnlyOnce() throws Exception {
        Account admin = newAccount(AccountRole.ADMIN, "ValidPassword!2026");
        String ticket = ticketFrom(handoffService.issue(admin).redirectUrl());
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<Boolean> first = executor.submit(() -> tryConsume(ticket, ready, start));
            Future<Boolean> second = executor.submit(() -> tryConsume(ticket, ready, start));
            ready.await();
            start.countDown();

            assertNotEquals(first.get(), second.get());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void expiredTicketsCannotBeConsumed() {
        Instant now = Instant.now();
        handoffs.save(new LoginHandoff(
            "expired-ticket-hash",
            1L,
            AccountRole.CUSTOMER,
            "customer.localhost",
            now.minusSeconds(1)
        ));

        assertEquals(
            0,
            handoffs.consumeIfAvailable(
                "expired-ticket-hash",
                "customer.localhost",
                now,
                now
            )
        );
    }

    private Account newAccount(AccountRole role, String password) {
        return newAccount(role, password, role == AccountRole.VENDOR ? "verified" : "Approved");
    }

    private Account newAccount(AccountRole role, String password, String status) {
        String email = role.name().toLowerCase() + "-" +
            UUID.randomUUID().toString().substring(0, 8) + "@t.dev";
        String stallName = role == AccountRole.VENDOR ? "Test Stall" : null;
        return accounts.save(new Account(
            "Handoff Test " + role,
            email,
            passwordEncoder.encode(password),
            role,
            null,
            stallName,
            status
        ));
    }

    private Csrf csrfFor(MockMvc mockMvc, String hostname) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/auth/csrf").with(host(hostname)))
            .andExpect(status().isOk())
            .andReturn();
        var cookie = result.getResponse().getCookie("XSRF-TOKEN");
        assertTrue(cookie != null && !cookie.getValue().isBlank());
        return new Csrf(cookie, cookie.getValue());
    }

    private RequestPostProcessor host(String hostname) {
        return request -> {
            request.setServerName(hostname);
            request.setServerPort(8080);
            return request;
        };
    }

    private boolean tryConsume(String ticket, CountDownLatch ready, CountDownLatch start)
        throws InterruptedException {
        ready.countDown();
        start.await();
        try {
            handoffService.consume(ticket, "admin.localhost");
            return true;
        } catch (BadCredentialsException exception) {
            return false;
        }
    }

    private String ticketFrom(String redirectUrl) {
        String fragment = URI.create(redirectUrl).getFragment();
        String encodedTicket = fragment.substring("ticket=".length());
        return URLDecoder.decode(encodedTicket, StandardCharsets.UTF_8);
    }

    private record Csrf(jakarta.servlet.http.Cookie cookie, String token) {
    }
}
