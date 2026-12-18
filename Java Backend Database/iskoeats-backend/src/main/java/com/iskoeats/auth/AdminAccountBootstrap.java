package com.iskoeats.auth;

import com.iskoeats.accounts.Account;
import com.iskoeats.accounts.AccountRepository;
import com.iskoeats.accounts.AccountRole;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.Locale;

@Component
public class AdminAccountBootstrap implements ApplicationRunner {
    private final AccountRepository accounts;
    private final String email;
    private final String passwordHash;

    public AdminAccountBootstrap(
        AccountRepository accounts,
        PasswordEncoder passwordEncoder,
        @Value("${ADMIN_EMAIL:}") String email,
        @Value("${ADMIN_PASSWORD:}") String password
    ) {
        this.accounts = accounts;
        this.email = email.trim().toLowerCase(Locale.ROOT);
        if (this.email.isBlank() || this.email.length() > 35
            || !this.email.matches("^[A-Za-z0-9._+-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+$")) {
            throw new IllegalStateException("Set a valid ADMIN_EMAIL before starting the backend.");
        }
        if (password.length() < 12 || password.length() > 35
            || !password.matches("^(?=.*[0-9])(?=.*[^A-Za-z0-9\\s]).+$")) {
            throw new IllegalStateException(
                "ADMIN_PASSWORD must be 12-35 characters and include a number and a special character."
            );
        }
        this.passwordHash = passwordEncoder.encode(password);
    }

    @Override
    public void run(ApplicationArguments args) {
        accounts.findByEmailIgnoreCase(email).ifPresentOrElse(account -> {
            if (account.getRole() != AccountRole.ADMIN) {
                throw new IllegalStateException(
                    "ADMIN_EMAIL is already used by a non-admin account."
                );
            }
        }, () -> accounts.save(new Account(
            "System Admin",
            email,
            passwordHash,
            AccountRole.ADMIN,
            null,
            null,
            "Approved"
        )));
    }
}
