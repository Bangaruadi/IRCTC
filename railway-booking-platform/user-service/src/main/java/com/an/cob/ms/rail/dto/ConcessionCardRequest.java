package com.an.cob.ms.rail.dto;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record ConcessionCardRequest(
    @NotNull(message = "Card type is required")
    ConcessionCardType cardType,

    @NotBlank(message = "Card number is required")
    @Size(min = 6, max = 30, message = "Card number must be between 6 and 30 characters")
    String cardNumber,

    @NotNull(message = "Expiry date is required")
    @Future(message = "Concession card must not be expired")
    LocalDate expiryDate
) {}