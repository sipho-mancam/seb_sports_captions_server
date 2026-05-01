package com.seb4vision.SportsCaptionsServer.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ignite.mse.model.FeedEntry;
import com.seb4vision.SportsCaptionsServer.dto.CreateProfileRequest;
import com.seb4vision.SportsCaptionsServer.model.Profile;
import com.seb4vision.SportsCaptionsServer.model.ProfilePage;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Comparator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

@Service
public class ProfileServiceImpl implements ProfileService {

    private static final String ACTIVE_PROFILE_FILE_NAME = "active-profile.txt";

    private final ObjectMapper objectMapper;
    private final Path storageDirectory;
    private final Resource defaultProfileResource;

    public ProfileServiceImpl(
            ObjectMapper objectMapper,
            @Value("${sportscaption.profiles.storage-dir:profiles}") String storageDirectory,
            @Value("classpath:profile.json") Resource defaultProfileResource
    ) {
        this.objectMapper = objectMapper;
        this.storageDirectory = Path.of(storageDirectory);
        this.defaultProfileResource = defaultProfileResource;
    }

    @PostConstruct
    void initialize() {
        try {
            Files.createDirectories(storageDirectory);
            Profile defaultProfile = loadDefaultProfile();
            ensureStored(defaultProfile);
            ensureActiveProfile(defaultProfile.name());
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to initialize profile storage", exception);
        }
    }

    @Override
    public Profile createProfile(CreateProfileRequest request) {
        validateCreateProfilePaths(request);

        Profile profile = new Profile(
                request.name().trim(),
                request.graphicManifestPath().trim(),
                request.mseUrl().trim(),
                null,
                List.of(),
                request.statsPageDefaultsPath().trim(),
                request.imageAssetsPath().trim()
        );

        Path profilePath = getProfilePath(profile.name());
        writeProfile(profilePath, profile);
        return profile;
    }

    private void validateCreateProfilePaths(CreateProfileRequest request) {
        List<String> invalidPaths = new ArrayList<>();

        collectMissingPath("graphic_manifest_path", request.graphicManifestPath(), invalidPaths);
        collectMissingPath("stats_page_defaults_path", request.statsPageDefaultsPath(), invalidPaths);
        collectMissingPath("image_assets_path", request.imageAssetsPath(), invalidPaths);

        if (!invalidPaths.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "The following paths do not exist: " + String.join(", ", invalidPaths)
            );
        }
    }

    private void collectMissingPath(String fieldName, String rawPath, List<String> invalidPaths) {
        String trimmedPath = rawPath.trim();

        try {
            Path resolvedPath = Path.of(trimmedPath).normalize();
            if (!Files.exists(resolvedPath)) {
                invalidPaths.add(fieldName + "='" + trimmedPath + "'");
            }
        } catch (InvalidPathException exception) {
            invalidPaths.add(fieldName + "='" + trimmedPath + "'");
        }
    }

    @Override
    public List<Profile> getProfiles() {
        try (Stream<Path> files = Files.list(storageDirectory)) {
            return files
                    .filter(path -> path.getFileName().toString().endsWith(".json"))
                    .map(this::readProfile)
                    .sorted(Comparator.comparing(Profile::name, String.CASE_INSENSITIVE_ORDER))
                    .toList();
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to read profiles", exception);
        }
    }

    @Override
    public Profile setActiveProfile(String profileName) {
        Profile profile = getProfile(profileName);

        try {
            Files.writeString(
                    getActiveProfilePath(),
                    profile.name(),
                    StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING
            );
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to persist active profile", exception);
        }

        return profile;
    }

    @Override
    public Profile getActiveProfile() {
        try {
            String profileName = Files.readString(getActiveProfilePath(), StandardCharsets.UTF_8).trim();
            return getProfile(profileName);
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to read active profile", exception);
        }
    }

    @Override
    public JsonNode getActiveProfileStatsPageDefaults() {
        Profile activeProfile = getActiveProfile();
        String statsDefaultsLocation = activeProfile.statsPageDefaultsPath();
        if (statsDefaultsLocation == null || statsDefaultsLocation.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Stats page defaults path is not configured for active profile '" + activeProfile.name() + "'"
            );
        }

        Path statsDefaultsPath = Path.of(statsDefaultsLocation).normalize();

        if (!Files.exists(statsDefaultsPath)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Stats page defaults path does not exist for active profile '" + activeProfile.name() + "'"
            );
        }

        try {
            return objectMapper.readTree(statsDefaultsPath.toFile());
        } catch (IOException exception) {
            throw new IllegalStateException(
                    "Unable to read stats page defaults from " + statsDefaultsPath,
                    exception
            );
        }
    }

    @Override
    public Profile updateActiveProfileSelectedShow(FeedEntry showEntry) {
        Profile activeProfile = getActiveProfile();
        Profile updatedProfile = new Profile(
                activeProfile.name(),
                activeProfile.graphicManifestPath(),
                activeProfile.mseUrl(),
                showEntry,
            normalizePages(activeProfile.pages()),
            activeProfile.statsPageDefaultsPath(),
            activeProfile.imageAssetsPath()
        );

        writeProfile(getProfilePath(activeProfile.name()), updatedProfile);
        return updatedProfile;
    }

    @Override
    public Profile addPageToActiveProfile(ProfilePage page) {
        Profile activeProfile = getActiveProfile();
        List<ProfilePage> updatedPages = new ArrayList<>(normalizePages(activeProfile.pages()));
        updatedPages.add(page);

        Profile updatedProfile = new Profile(
                activeProfile.name(),
                activeProfile.graphicManifestPath(),
                activeProfile.mseUrl(),
                activeProfile.selectedShow(),
            List.copyOf(updatedPages),
            activeProfile.statsPageDefaultsPath(),
            activeProfile.imageAssetsPath()
        );

        writeProfile(getProfilePath(activeProfile.name()), updatedProfile);
        return updatedProfile;
    }

    private void ensureStored(Profile profile) {
        Path profilePath = getProfilePath(profile.name());
        if (!Files.exists(profilePath)) {
            writeProfile(profilePath, profile);
        }
    }

    private void ensureActiveProfile(String defaultProfileName) throws IOException {
        Files.writeString(
                getActiveProfilePath(),
                defaultProfileName,
                StandardCharsets.UTF_8,
                StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING
        );
    }

    private Profile loadDefaultProfile() {
        try (InputStream inputStream = defaultProfileResource.getInputStream()) {
            return normalizeProfile(objectMapper.readValue(inputStream, Profile.class));
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to load default profile", exception);
        }
    }

    private Profile getProfile(String profileName) {
        Path profilePath = getProfilePath(profileName);
        if (!Files.exists(profilePath)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Profile '" + profileName + "' was not found"
            );
        }

        return readProfile(profilePath);
    }

    private Profile readProfile(Path profilePath) {
        try {
            return normalizeProfile(objectMapper.readValue(profilePath.toFile(), Profile.class));
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to read profile from " + profilePath, exception);
        }
    }

    private Profile normalizeProfile(Profile profile) {
        return new Profile(
                profile.name(),
                profile.graphicManifestPath(),
                profile.mseUrl(),
                profile.selectedShow(),
                normalizePages(profile.pages()),
                profile.statsPageDefaultsPath(),
                profile.imageAssetsPath()
        );
    }

    private List<ProfilePage> normalizePages(List<ProfilePage> pages) {
        return pages == null ? List.of() : List.copyOf(pages);
    }

    private void writeProfile(Path profilePath, Profile profile) {
        try {
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(profilePath.toFile(), profile);
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to write profile '" + profile.name() + "'", exception);
        }
    }

    private Path getProfilePath(String profileName) {
        return storageDirectory.resolve(toFileName(profileName) + ".json");
    }

    private Path getActiveProfilePath() {
        return storageDirectory.resolve(ACTIVE_PROFILE_FILE_NAME);
    }

    private String toFileName(String profileName) {
        String normalized = profileName.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-");
        if (normalized.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Profile name is invalid");
        }

        String fileName = normalized.replaceAll("^-+|-+$", "");
        if (fileName.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Profile name is invalid");
        }

        return fileName;
    }
}