package com.iskoeats.auth;

import com.iskoeats.accounts.AccountRole;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.DeferredSecurityContext;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.web.context.HttpRequestResponseHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

public final class PortalSecurityContextRepository implements SecurityContextRepository {
    public static final String PORTAL_ROLE_HEADER = "X-ISKOEATS-PORTAL";

    private static final String SESSION_CONTEXT_ATTRIBUTE_PREFIX = "ISKOEATS_SECURITY_CONTEXT_";

    private final Map<AccountRole, HttpSessionSecurityContextRepository> roleRepositories;
    private final RequestAttributeSecurityContextRepository requestAttributeRepository =
        new RequestAttributeSecurityContextRepository();

    public PortalSecurityContextRepository() {
        EnumMap<AccountRole, HttpSessionSecurityContextRepository> repositories =
            new EnumMap<>(AccountRole.class);
        for (AccountRole role : AccountRole.values()) {
            HttpSessionSecurityContextRepository repository = new HttpSessionSecurityContextRepository();
            repository.setSpringSecurityContextKey(sessionContextAttributeName(role));
            repositories.put(role, repository);
        }
        roleRepositories = Map.copyOf(repositories);
    }

    public static String sessionContextAttributeName(AccountRole role) {
        return SESSION_CONTEXT_ATTRIBUTE_PREFIX + role.name();
    }

    public static AccountRole resolveRole(HttpServletRequest request) {
        String path = request.getRequestURI();
        if (path.equals("/api/customer") || path.startsWith("/api/customer/")) {
            return AccountRole.CUSTOMER;
        }
        if (path.equals("/api/vendor") || path.startsWith("/api/vendor/")) {
            return AccountRole.VENDOR;
        }
        if (path.equals("/api/admin") || path.startsWith("/api/admin/")) {
            return AccountRole.ADMIN;
        }

        String roleHeader = request.getHeader(PORTAL_ROLE_HEADER);
        if (roleHeader == null || roleHeader.isBlank()) {
            return null;
        }
        try {
            return AccountRole.valueOf(roleHeader.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    @SuppressWarnings("deprecation")
    @Override
    public SecurityContext loadContext(HttpRequestResponseHolder requestResponseHolder) {
        return loadDeferredContext(requestResponseHolder.getRequest()).get();
    }

    @Override
    public DeferredSecurityContext loadDeferredContext(HttpServletRequest request) {
        AccountRole role = resolveRole(request);
        return role == null
            ? requestAttributeRepository.loadDeferredContext(request)
            : repositoryFor(role).loadDeferredContext(request);
    }

    @Override
    public void saveContext(
        SecurityContext context,
        HttpServletRequest request,
        HttpServletResponse response
    ) {
        AccountRole role = roleFromContext(context);
        if (role == null) {
            role = resolveRole(request);
        }
        if (role == null) {
            requestAttributeRepository.saveContext(context, request, response);
            return;
        }

        repositoryFor(role).saveContext(context, request, response);
        if (isEmptyContext(context)) {
            invalidateSessionWhenNoPortalContextsRemain(request);
        }
    }

    @Override
    public boolean containsContext(HttpServletRequest request) {
        AccountRole role = resolveRole(request);
        return role == null
            ? requestAttributeRepository.containsContext(request)
            : repositoryFor(role).containsContext(request);
    }

    private HttpSessionSecurityContextRepository repositoryFor(AccountRole role) {
        return roleRepositories.get(role);
    }

    private static AccountRole roleFromContext(SecurityContext context) {
        Authentication authentication = context.getAuthentication();
        if (authentication == null
            || !authentication.isAuthenticated()
            || authentication instanceof AnonymousAuthenticationToken) {
            return null;
        }

        Object principal = authentication.getPrincipal();
        return principal instanceof AccountPrincipal accountPrincipal
            ? accountPrincipal.account().getRole()
            : null;
    }

    private boolean isEmptyContext(SecurityContext context) {
        Authentication authentication = context.getAuthentication();
        return authentication == null
            || !authentication.isAuthenticated()
            || authentication instanceof AnonymousAuthenticationToken;
    }

    private void invalidateSessionWhenNoPortalContextsRemain(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return;
        }

        for (AccountRole role : AccountRole.values()) {
            if (session.getAttribute(sessionContextAttributeName(role)) != null) {
                return;
            }
        }
        session.invalidate();
    }
}
