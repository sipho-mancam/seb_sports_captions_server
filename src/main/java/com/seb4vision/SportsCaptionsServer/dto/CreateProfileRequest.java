package com.seb4vision.SportsCaptionsServer.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;

public record CreateProfileRequest(
        @NotBlank String name,
        @NotBlank @JsonProperty("graphic_manifest_path") String graphicManifestPath,
        @NotBlank @JsonProperty("mse_url") String mseUrl,
        @NotBlank @JsonProperty("stats_page_defaults_path") String statsPageDefaultsPath,
        @NotBlank @JsonProperty("image_assets_path") String imageAssetsPath) {
}