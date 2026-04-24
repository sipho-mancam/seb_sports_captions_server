package com.seb4vision.SportsCaptionsServer.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;

public record CreateProfileRequest(
        @NotBlank String name,
        @NotBlank @JsonProperty("graphic_manifest_path") String graphicManifestPath,
        @NotBlank @JsonProperty("mse_url") String mseUrl) {
}