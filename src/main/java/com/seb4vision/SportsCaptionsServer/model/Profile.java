package com.seb4vision.SportsCaptionsServer.model;

import com.fasterxml.jackson.annotation.JsonProperty;

public record Profile(
        String name,
        @JsonProperty("graphic_manifest_path") String graphicManifestPath,
        @JsonProperty("mse_url") String mseUrl) {
}