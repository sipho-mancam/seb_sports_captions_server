package com.seb4vision.SportsCaptionsServer.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.ignite.mse.model.FeedEntry;

import java.util.List;

public record Profile(
        String name,
        @JsonProperty("graphic_manifest_path") String graphicManifestPath,
        @JsonProperty("mse_url") String mseUrl,
        @JsonProperty("selected_show") FeedEntry selectedShow,
        List<ProfilePage> pages,
        @JsonProperty("stats_page_defaults_path") String statsPageDefaultsPath,
        @JsonProperty("image_assets_path") String imageAssetsPath) {
}