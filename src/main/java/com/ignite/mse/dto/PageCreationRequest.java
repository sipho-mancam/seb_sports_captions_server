package com.ignite.mse.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.util.Map;

public record PageCreationRequest(
        @NotBlank String elementCollectionUri,
        @NotBlank String modelUri,
        @NotEmpty Map<String, String> fieldValues,
        @NotBlank String templateName) {
}