package com.seb4vision.SportsCaptionsServer.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.seb4vision.SportsCaptionsServer.model.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

@Service
public class GraphicManifestServiceImpl implements GraphicManifestService {

    private final ObjectMapper objectMapper;
    private final ProfileService profileService;

    public GraphicManifestServiceImpl(ObjectMapper objectMapper, ProfileService profileService) {
        this.objectMapper = objectMapper;
        this.profileService = profileService;
    }

    @Override
    public List<String> getAvailableManifestIds() {
        Path manifestDirectory = getManifestDirectory();

        try (Stream<Path> files = Files.list(manifestDirectory)) {
            return files
                    .filter(Files::isRegularFile)
                    .map(Path::getFileName)
                    .map(Path::toString)
                    .filter(fileName -> fileName.endsWith(".json"))
                    .map(this::stripJsonExtension)
                    .sorted(Comparator.naturalOrder())
                    .toList();
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to read graphic manifest directory", exception);
        }
    }

    @Override
    public JsonNode getManifest(String manifestId) {
        Path manifestDirectory = getManifestDirectory();
        Path manifestPath = manifestDirectory.resolve(normalizeManifestFileName(manifestId)).normalize();

        if (!manifestPath.startsWith(manifestDirectory)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Manifest id is invalid");
        }

        if (!Files.exists(manifestPath) || !Files.isRegularFile(manifestPath)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Graphic manifest '" + manifestId + "' was not found");
        }

        try {
            return objectMapper.readTree(manifestPath.toFile());
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to read graphic manifest '" + manifestId + "'", exception);
        }
    }

    private Path getManifestDirectory() {
        Profile activeProfile = profileService.getActiveProfile();
        Path manifestDirectory = Path.of(activeProfile.graphicManifestPath()).normalize();

        if (!Files.exists(manifestDirectory) || !Files.isDirectory(manifestDirectory)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Graphic manifest path does not exist for active profile '" + activeProfile.name() + "'"
            );
        }

        return manifestDirectory;
    }

    private String normalizeManifestFileName(String manifestId) {
        String trimmedManifestId = manifestId == null ? "" : manifestId.trim();
        if (trimmedManifestId.isBlank() || trimmedManifestId.contains("/") || trimmedManifestId.contains("\\")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Manifest id is invalid");
        }

        return trimmedManifestId.endsWith(".json") ? trimmedManifestId : trimmedManifestId + ".json";
    }

    private String stripJsonExtension(String fileName) {
        return fileName.substring(0, fileName.length() - ".json".length());
    }
}