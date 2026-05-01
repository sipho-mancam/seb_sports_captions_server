package com.seb4vision.SportsCaptionsServer.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.seb4vision.SportsCaptionsServer.dto.CreateProfileRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProfileServiceImplTest {

    @TempDir
    Path tempDir;

    @Test
    void createProfileReturnsBadRequestWhenConfiguredPathsDoNotExist() {
        ProfileServiceImpl service = new ProfileServiceImpl(
                new ObjectMapper(),
                tempDir.resolve("profiles").toString(),
                new ClassPathResource("profile.json")
        );
        service.initialize();

        CreateProfileRequest request = new CreateProfileRequest(
                "invalid-profile",
                tempDir.resolve("missing-manifests").toString(),
                "http://localhost:8580/directory/",
                tempDir.resolve("missing-stats.json").toString(),
                tempDir.resolve("missing-images").toString()
        );

        ResponseStatusException exception = assertThrows(ResponseStatusException.class, () -> service.createProfile(request));

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        assertTrue(exception.getReason().contains("graphic_manifest_path='" + request.graphicManifestPath() + "'"));
        assertTrue(exception.getReason().contains("stats_page_defaults_path='" + request.statsPageDefaultsPath() + "'"));
        assertTrue(exception.getReason().contains("image_assets_path='" + request.imageAssetsPath() + "'"));
    }

    @Test
    void getActiveProfileStatsPageDefaultsReturnsNotFoundWhenPathIsNotConfigured() {
        ProfileServiceImpl service = new ProfileServiceImpl(
                new ObjectMapper(),
                tempDir.resolve("profiles").toString(),
                new ClassPathResource("profile.json")
        );
        service.initialize();

        ResponseStatusException exception = assertThrows(ResponseStatusException.class, service::getActiveProfileStatsPageDefaults);

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        assertEquals("Stats page defaults path is not configured for active profile 'default'", exception.getReason());
    }
}