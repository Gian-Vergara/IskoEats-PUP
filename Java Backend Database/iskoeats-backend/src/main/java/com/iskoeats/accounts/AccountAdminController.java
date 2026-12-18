package com.iskoeats.accounts;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
public class AccountAdminController {
    private final AccountService accounts;

    public AccountAdminController(AccountService accounts) {
        this.accounts = accounts;
    }

    @GetMapping("/vendors")
    public List<AccountResponse> vendors() {
        return accounts.list(AccountRole.VENDOR);
    }

    @PostMapping("/vendors")
    @ResponseStatus(HttpStatus.CREATED)
    public AccountResponse createVendor(@Valid @RequestBody AccountCreateRequest request) {
        return accounts.create(AccountRole.VENDOR, request);
    }

    @PutMapping("/vendors/{id}")
    public AccountResponse updateVendor(
        @PathVariable Long id,
        @Valid @RequestBody AccountUpdateRequest request
    ) {
        return accounts.update(AccountRole.VENDOR, id, request);
    }

    @PutMapping("/vendors/{id}/location")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void assignVendorLocation(
        @PathVariable Long id,
        @Valid @RequestBody VendorLocationRequest request
    ) {
        accounts.assignVendorLocation(id, request.mapX(), request.mapY());
    }

    @DeleteMapping("/vendors/{id}/location")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeVendorLocation(@PathVariable Long id) {
        accounts.removeVendorLocation(id);
    }

    @DeleteMapping("/vendors/{id}")
    public AccountDeletionResponse deleteVendor(@PathVariable Long id) {
        return accounts.delete(AccountRole.VENDOR, id);
    }

    @GetMapping("/customers")
    public List<AccountResponse> customers() {
        return accounts.list(AccountRole.CUSTOMER);
    }

    @PostMapping("/customers")
    @ResponseStatus(HttpStatus.CREATED)
    public AccountResponse createCustomer(@Valid @RequestBody AccountCreateRequest request) {
        return accounts.create(AccountRole.CUSTOMER, request);
    }

    @PutMapping("/customers/{id}")
    public AccountResponse updateCustomer(
        @PathVariable Long id,
        @Valid @RequestBody AccountUpdateRequest request
    ) {
        return accounts.update(AccountRole.CUSTOMER, id, request);
    }

    @DeleteMapping("/customers/{id}")
    public AccountDeletionResponse deleteCustomer(@PathVariable Long id) {
        return accounts.delete(AccountRole.CUSTOMER, id);
    }
}
