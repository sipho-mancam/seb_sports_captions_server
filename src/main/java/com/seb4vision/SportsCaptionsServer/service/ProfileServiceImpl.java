package com.seb4vision.SportsCaptionsServer.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.seb4vision.SportsCaptionsServer.dto.CreateProfileRequest;
import com.seb4vision.SportsCaptionsServer.model.Profile;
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
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Comparator;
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
        Profile profile = new Profile(
                request.name().trim(),
                request.graphicManifestPath().trim(),
                request.mseUrl().trim()
        );

        Path profilePath = getProfilePath(profile.name());
        if (Files.exists(profilePath)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Profile '" + profile.name() + "' already exists"
            );
        }

        writeProfile(profilePath, profile);
        return profile;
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
            return objectMapper.readValue(inputStream, Profile.class);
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
            return objectMapper.readValue(profilePath.toFile(), Profile.class);
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to read profile from " + profilePath, exception);
        }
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