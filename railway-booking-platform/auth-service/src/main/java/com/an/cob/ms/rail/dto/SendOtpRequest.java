package com.an.cob.ms.rail.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record SendOtpRequest(
        @NotBlank @Pattern(regexp = "^\\d{10}$", message = "Mobile number must be 10 digits") String mobile) {
}
