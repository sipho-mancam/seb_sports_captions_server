package com.seb4vision.SportsCaptionsServer.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

public record AddProfilePageRequest(
        @Positive int statusCode,
        @NotBlank String templateName,
        @NotBlank String location,
        @NotBlank String slug) {
}