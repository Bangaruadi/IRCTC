package com.an.cob.ms.rail.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank @Size(min = 3, max = 50) @Pattern(regexp = "^[a-zA-Z0-9]+$", message = "Username can contain only alphaNumeric")
        String username,
        @NotBlank @Email String email,
        @NotBlank @Pattern(regexp = "^\\d{10}$", message = "Mobile number must be 10 digits") String mobile,
        @NotBlank @Size(min = 8, max = 50)
        @Pattern(regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[@#$%^&+=!]).+$",
                message = "Password must have uppercase, lower, digit and special chars")
        String password

) {
}
