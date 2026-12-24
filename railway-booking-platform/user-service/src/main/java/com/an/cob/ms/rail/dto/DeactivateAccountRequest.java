package com.an.cob.ms.rail.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;


public record DeactivateAccountRequest(
        @NotBlank(message = "Deactivation reason is required")
        @Size(max = 250, message = "Reason must not exceed 250 characters")
        String reason
) {
}
