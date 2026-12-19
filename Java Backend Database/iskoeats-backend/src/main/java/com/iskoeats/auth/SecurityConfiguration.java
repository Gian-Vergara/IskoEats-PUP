package com.iskoeats.auth;

import com.iskoeats.accounts.AccountRepository;
import com.iskoeats.accounts.AccountRole;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.session.CompositeSessionAuthenticationStrategy;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

@Configuration
public class SecurityConfiguration {
    private static final Logger log = LoggerFactory.getLogger(SecurityConfiguration.class);

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    UserDetailsService userDetailsService(AccountRepository accounts) {
        return email -> accounts.findByEmailIgnoreCase(email)
            .map(AccountPrincipal::new)
            .orElseThrow(() -> new UsernameNotFoundException("Invalid email or password."));
    }

    @Bean
    AuthenticationManager authenticationManager(
        UserDetailsService userDetailsService,
        PasswordEncoder passwordEncoder,
        LoginHandoffService handoffs
    ) {
        DaoAuthenticationProvider passwordProvider = new DaoAuthenticationProvider(userDetailsService);
        passwordProvider.setPasswordEncoder(passwordEncoder);
        return new ProviderManager(List.of(
            new HandoffAuthenticationProvider(handoffs),
            passwordProvider
        ));
    }

    @Bean
    SecurityContextRepository securityContextRepository() {
        return new PortalSecurityContextRepository();
    }

    @Bean
    CookieCsrfTokenRepository csrfTokenRepository(
        @Value("${APP_CSRF_COOKIE_SAME_SITE:}") String csrfCookieSameSite
    ) {
        log.info("CSRF_DIAG sameSiteValue={}",
            csrfCookieSameSite.isBlank() ? "blank" : "nonblank");
        CookieCsrfTokenRepository repository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        if (!csrfCookieSameSite.isBlank()) {
            repository.setCookieCustomizer(cookie -> cookie
                .sameSite(csrfCookieSameSite)
                .secure(true));
        }
        return repository;
    }

    @Bean
    SessionAuthenticationStrategy sessionAuthenticationStrategy(
        CookieCsrfTokenRepository csrfTokenRepository
    ) {
        return new CompositeSessionAuthenticationStrategy(List.of(
            new ChangeSessionIdAuthenticationStrategy(),
            new CsrfAuthenticationStrategy(csrfTokenRepository)
        ));
    }

    @Bean
    SecurityFilterChain securityFilterChain(
        HttpSecurity http,
        CorsConfigurationSource corsConfigurationSource,
        SecurityContextRepository securityContextRepository,
        CookieCsrfTokenRepository csrfTokenRepository
    ) throws Exception {
        http
            .cors(cors -> cors.configurationSource(corsConfigurationSource))
            .csrf(csrf -> csrf
                .csrfTokenRepository(csrfTokenRepository)
                .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler())
            )
            .securityContext(context -> context
                .securityContextRepository(securityContextRepository)
            )
            .authorizeHttpRequests(authorize -> authorize
                .requestMatchers(HttpMethod.GET, "/api/auth/csrf").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/menu").permitAll()
                .requestMatchers("/api/auth/login", "/api/auth/exchange").permitAll()
                .requestMatchers("/api/auth/me", "/api/auth/logout").authenticated()
                .requestMatchers("/api/reports").hasAnyRole("CUSTOMER", "VENDOR")
                .requestMatchers("/api/customer/**").hasRole("CUSTOMER")
                .requestMatchers("/api/vendor/**").hasRole("VENDOR")
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                .anyRequest().denyAll()
            )
            .exceptionHandling(exceptions -> exceptions
                .authenticationEntryPoint((request, response, exception) -> {
                    if ("GET".equals(request.getMethod())
                        && request.getRequestURI().endsWith("/api/auth/me")) {
                        HttpSession session = request.getSession(false);
                        AccountRole role = PortalSecurityContextRepository.resolveRole(request);
                        Object storedContext = session == null || role == null
                            ? null
                            : session.getAttribute(
                                PortalSecurityContextRepository.sessionContextAttributeName(role)
                            );
                        boolean contextPresent = storedContext instanceof SecurityContext;
                        boolean authenticated = storedContext instanceof SecurityContext savedContext
                            && savedContext.getAuthentication() != null
                            && savedContext.getAuthentication().isAuthenticated()
                            && !(savedContext.getAuthentication() instanceof AnonymousAuthenticationToken);
                        log.info(
                            "SESSION_DIAG event=me_unauthorized sessionPresent={} contextPresent={} authenticated={}",
                            session != null,
                            contextPresent,
                            authenticated
                        );
                    }
                    response.sendError(401, "Authentication is required.");
                })
                .accessDeniedHandler((request, response, exception) ->
                    response.sendError(403, "You are not allowed to perform this action.")
                )
            )
            .logout(logout -> logout
                .logoutUrl("/api/auth/logout")
                .invalidateHttpSession(false)
                .logoutSuccessHandler((request, response, authentication) ->
                    response.setStatus(200)
                )
            );

        return http.build();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(
        @Value("${APP_CORS_ALLOWED_ORIGINS:http://localhost:5500,http://127.0.0.1:5500,http://auth.localhost:5500,http://customer.localhost:5500,http://vendor.localhost:5500,http://admin.localhost:5500,https://iskoeats-pup.vercel.app}")
        String allowedOrigins
    ) {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(Arrays.stream(allowedOrigins.split(","))
            .map(String::trim)
            .filter(origin -> !origin.isEmpty())
            .toList());
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of(
            "Accept",
            "Content-Type",
            "X-XSRF-TOKEN",
            PortalSecurityContextRepository.PORTAL_ROLE_HEADER
        ));
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", configuration);
        return source;
    }
}
