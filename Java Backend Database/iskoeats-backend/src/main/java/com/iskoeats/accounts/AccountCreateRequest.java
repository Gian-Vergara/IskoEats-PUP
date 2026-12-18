package com.iskoeats.accounts;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record AccountCreateRequest(
    @NotBlank @Size(max = 100) String name,
    @NotBlank @Email @Size(max = 35) String email,
    @NotBlank
    @Size(min = 8, max = 35)
    @Pattern(regexp = "^(?=.*[0-9])(?=.*[^A-Za-z0-9\\s]).*$",
        message = "Password must include a number and a special character.")
    String password,
    @Size(max = 40) String studentNumber,
    @Size(max = 120) String stallName,
    String status
) {
}
