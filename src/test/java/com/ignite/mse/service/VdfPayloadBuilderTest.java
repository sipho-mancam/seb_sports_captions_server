package com.ignite.mse.service;

import com.seb4vision.SportsCaptionsServer.dto.CreateProfileRequest;
import com.seb4vision.SportsCaptionsServer.model.Profile;
import com.seb4vision.SportsCaptionsServer.model.ProfilePage;
import com.seb4vision.SportsCaptionsServer.service.ProfileService;
import com.fasterxml.jackson.databind.JsonNode;
import com.ignite.mse.model.FeedEntry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.util.HtmlUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

class VdfPayloadBuilderTest {

    @TempDir
    Path tempDir;

    @Test
    void buildPayloadPreservesHyphensInFieldValues() {
    VdfPayloadBuilder builder = new VdfPayloadBuilder(profileServiceFor(tempDir));

        String payload = builder.buildPayload(
                "http://localhost/model",
        Map.of("headline", "Alpha-Beta & Gamma")
    );

        assertTrue(payload.contains("<field name=\"headline\"><value>ALPHA-BETA"));
        assertTrue(payload.contains("GAMMA</value></field>"));
    }

    @Test
    void buildPayloadPreservesPercentSignsInFieldValues() {
        VdfPayloadBuilder builder = new VdfPayloadBuilder(profileServiceFor(tempDir));

        String payload = builder.buildPayload(
                "http://localhost/model",
                Map.of("headline", "Win rate 50% & climbing")
        );

        assertTrue(payload.contains("<field name=\"headline\"><value>WIN RATE 50%"));
        assertTrue(payload.contains("CLIMBING</value></field>"));
    }

    @Test
    void buildPayloadPreservesLeadingPercentSignsInFieldValues() {
        VdfPayloadBuilder builder = new VdfPayloadBuilder(profileServiceFor(tempDir));

        String payload = builder.buildPayload(
                "http://localhost/model",
                Map.of("headline", "% Possession")
        );

        assertTrue(payload.contains("<field name=\"headline\"><value>% POSSESSION</value></field>"));
    }

    @Test
    void buildPayloadResolvesTeamLogoTokenToAbsolutePath() throws IOException {
        Path imageAssetsRoot = tempDir.resolve("image_assets");
        Path teamLogo = Files.createDirectories(imageAssetsRoot.resolve("teams").resolve("keyed"))
                .resolve("Sharks.png");
        Files.writeString(teamLogo, "logo");

        VdfPayloadBuilder builder = new VdfPayloadBuilder(profileServiceFor(imageAssetsRoot));

        String payload = builder.buildPayload(
                "http://localhost/model",
            Map.of("logo", "#img:Sharks:keyed")
        );

        assertTrue(payload.contains("<field name=\"logo\"><value>" + teamLogo.toAbsolutePath().normalize() + "</value></field>"));
    }

    @Test
    void buildPayloadResolvesTeamLogoWhenMultipleSharksCandidatesExist() throws IOException {
        Path imageAssetsRoot = tempDir.resolve("image_assets");
        Path teamsRoot = Files.createDirectories(imageAssetsRoot.resolve("teams"));
        Path preferredLogo = teamsRoot.resolve("LOGO_Sale Sharks_POS.png");
        Path alternateLogo = teamsRoot.resolve("LOGO_Sale Sharks_WHT.png");
        Files.writeString(preferredLogo, "logo");
        Files.writeString(alternateLogo, "logo");

        VdfPayloadBuilder builder = new VdfPayloadBuilder(profileServiceFor(imageAssetsRoot));

        String payload = builder.buildPayload(
                "http://localhost/model",
            Map.of("logo", "#img:Sharks")
        );

        assertTrue(payload.contains("<field name=\"logo\"><value>"
                + HtmlUtils.htmlEscape(preferredLogo.toAbsolutePath().normalize().toString())
                + "</value></field>"));
    }

    @Test
    void buildPayloadResolvesPrefixedTeamLogoNameToAbsolutePath() throws IOException {
        Path imageAssetsRoot = tempDir.resolve("image_assets");
        Path teamLogo = Files.createDirectories(imageAssetsRoot.resolve("teams"))
                .resolve("LOGO_ASM Clermont Auvergne.png");
        Files.writeString(teamLogo, "logo");

        VdfPayloadBuilder builder = new VdfPayloadBuilder(profileServiceFor(imageAssetsRoot));

        String payload = builder.buildPayload(
                "http://localhost/model",
            Map.of("logo", "#img:ASM Clermont Auvergne")
        );

        assertTrue(payload.contains("<field name=\"logo\"><value>" + teamLogo.toAbsolutePath().normalize() + "</value></field>"));
    }

    @Test
    void buildPayloadResolvesTeamLogoWhenSearchValueDropsAccents() throws IOException {
        Path imageAssetsRoot = tempDir.resolve("image_assets");
        Path teamLogo = Files.createDirectories(imageAssetsRoot.resolve("teams"))
                .resolve("LOGO_Union Bordeaux Bègles.png");
        Files.writeString(teamLogo, "logo");

        VdfPayloadBuilder builder = new VdfPayloadBuilder(profileServiceFor(imageAssetsRoot));

        String payload = builder.buildPayload(
                "http://localhost/model",
            Map.of("logo", "#img:Bordeaux-Begles")
        );

        assertTrue(payload.contains("<field name=\"logo\"><value>"
            + HtmlUtils.htmlEscape(teamLogo.toAbsolutePath().normalize().toString())
            + "</value></field>"));
    }

    @Test
    void buildPayloadResolvesPlayerPhotoTokenToAbsolutePath() throws IOException {
        Path imageAssetsRoot = tempDir.resolve("image_assets");
        Path playerPhoto = Files.createDirectories(imageAssetsRoot.resolve("players").resolve("Blue Bulls").resolve("large"))
                .resolve("John Smith.png");
        Files.writeString(playerPhoto, "photo");

        VdfPayloadBuilder builder = new VdfPayloadBuilder(profileServiceFor(imageAssetsRoot));

        String payload = builder.buildPayload(
                "http://localhost/model",
            Map.of("photo", "#img:Blue Bulls:keyed:John Smith:large")
        );

        assertTrue(payload.contains("<field name=\"photo\"><value>" + playerPhoto.toAbsolutePath().normalize() + "</value></field>"));
    }

    @Test
    void buildPayloadResolvesReorderedPlayerFileNameToAbsolutePath() throws IOException {
        Path imageAssetsRoot = tempDir.resolve("image_assets");
        Path playerPhoto = Files.createDirectories(imageAssetsRoot.resolve("players").resolve("Blue Bulls").resolve("large"))
                .resolve("SMITH_John.png");
        Files.writeString(playerPhoto, "photo");

        VdfPayloadBuilder builder = new VdfPayloadBuilder(profileServiceFor(imageAssetsRoot));

        String payload = builder.buildPayload(
                "http://localhost/model",
            Map.of("photo", "#img:Blue Bulls:keyed:John Smith:large")
        );

        assertTrue(payload.contains("<field name=\"photo\"><value>" + playerPhoto.toAbsolutePath().normalize() + "</value></field>"));
    }

    @Test
    void buildPayloadResolvesPlayerPhotoWhenTeamDirectoryContainsExtraWords() throws IOException {
        Path imageAssetsRoot = tempDir.resolve("image_assets");
        Path playerPhoto = Files.createDirectories(imageAssetsRoot.resolve("players").resolve("Union Bordeaux Begles").resolve("large"))
                .resolve("Lucu Maxime.png");
        Files.writeString(playerPhoto, "photo");

        VdfPayloadBuilder builder = new VdfPayloadBuilder(profileServiceFor(imageAssetsRoot));

        String payload = builder.buildPayload(
                "http://localhost/model",
            Map.of("photo", "#img:Bordeaux Begles:keyed:Maxime Lucu:large")
        );

        assertTrue(payload.contains("<field name=\"photo\"><value>" + playerPhoto.toAbsolutePath().normalize() + "</value></field>"));
    }

    @Test
    void imageExistsReturnsTrueWhenTokenResolves() throws IOException {
        Path imageAssetsRoot = tempDir.resolve("image_assets");
        Path teamLogo = Files.createDirectories(imageAssetsRoot.resolve("teams"))
                .resolve("LOGO_Sale Sharks_POS.png");
        Files.writeString(teamLogo, "logo");

        VdfPayloadBuilder builder = new VdfPayloadBuilder(profileServiceFor(imageAssetsRoot));

        assertTrue(builder.imageExists("#img:Sharks"));
    }

    @Test
    void imageExistsReturnsFalseWhenTokenDoesNotResolve() {
        Path imageAssetsRoot = tempDir.resolve("image_assets");
        VdfPayloadBuilder builder = new VdfPayloadBuilder(profileServiceFor(imageAssetsRoot));

        assertFalse(builder.imageExists("#img:Missing Team"));
        assertFalse(builder.imageExists("Sharks"));
    }

    private ProfileService profileServiceFor(Path imageAssetsRoot) {
        return new ProfileService() {
            @Override
            public Profile createProfile(CreateProfileRequest request) {
                throw new UnsupportedOperationException();
            }

            @Override
            public List<Profile> getProfiles() {
                throw new UnsupportedOperationException();
            }

            @Override
            public Profile setActiveProfile(String profileName) {
                throw new UnsupportedOperationException();
            }

            @Override
            public Profile getActiveProfile() {
                return new Profile("test", "", "", null, List.of(), null, imageAssetsRoot.toString());
            }

            @Override
            public JsonNode getActiveProfileStatsPageDefaults() {
                throw new UnsupportedOperationException();
            }

            @Override
            public Profile updateActiveProfileSelectedShow(FeedEntry showEntry) {
                throw new UnsupportedOperationException();
            }

            @Override
            public Profile addPageToActiveProfile(ProfilePage page) {
                throw new UnsupportedOperationException();
            }
        };
    }

}