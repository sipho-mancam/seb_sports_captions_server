package com.seb4vision.SportsCaptionsServer.dto;

import jakarta.validation.constraints.NotBlank;

public record SetActiveProfileRequest(@NotBlank String name) {
}