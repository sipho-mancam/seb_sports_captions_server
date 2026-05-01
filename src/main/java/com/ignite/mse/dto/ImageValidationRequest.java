package com.ignite.mse.dto;

import jakarta.validation.constraints.NotBlank;

public record ImageValidationRequest(@NotBlank String imageValue) {
}