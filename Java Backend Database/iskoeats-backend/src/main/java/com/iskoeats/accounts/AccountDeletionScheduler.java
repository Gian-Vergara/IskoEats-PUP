package com.iskoeats.accounts;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class AccountDeletionScheduler {
    private final AccountRepository accounts;
    private final AccountService accountService;

    public AccountDeletionScheduler(AccountRepository accounts, AccountService accountService) {
        this.accounts = accounts;
        this.accountService = accountService;
    }

    @Scheduled(fixedDelayString = "${iskoeats.accounts.deletion-check-delay:1000}")
    public void deleteDueAccounts() {
        Instant now = Instant.now();
        accounts.findAllByDeletionScheduledAtLessThanEqual(now).forEach(account -> {
            accountService.deleteIfDue(account.getId(), now);
        });
    }
}
