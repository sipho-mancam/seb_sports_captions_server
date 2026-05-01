package com.ignite.mse.service;

import com.ignite.mse.exception.ApiException;
import com.seb4vision.SportsCaptionsServer.model.Profile;
import com.seb4vision.SportsCaptionsServer.service.ProfileService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

@Component
public class VdfPayloadBuilder {

    private static final String IMAGE_TOKEN_PREFIX = "#img:";

    private final ProfileService profileService;

    public VdfPayloadBuilder(ProfileService profileService) {
        this.profileService = profileService;
    }

    public String buildPayload(String modelUri, Map<String, String> fieldValues) {
        if (modelUri == null || modelUri.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Missing model URI for payload construction.");
        }

        StringBuilder builder = new StringBuilder();
        builder.append("<payload xmlns=\"http://www.vizrt.com/types\" model=\"")
                .append(HtmlUtils.htmlEscape(modelUri))
                .append("\">");

        fieldValues.forEach((key, value) -> builder.append("<field name=\"")
                .append(HtmlUtils.htmlEscape(key))
                .append("\"><value>")
                .append(HtmlUtils.htmlEscape(resolveFieldValue(value)))
                .append("</value></field>"));

        builder.append("</payload>");
        return builder.toString();
    }

    private String resolveFieldValue(String value) {
        if (value == null) {
            return "";
        }

        String trimmedValue = value.trim();
        if (trimmedValue.startsWith(IMAGE_TOKEN_PREFIX)) {
            return resolveImageFieldValue(trimmedValue);
        }

        return sanitizeFieldValue(trimmedValue);
    }

    private String sanitizeFieldValue(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }

        String normalizedWhitespace = value.replaceAll("\\s+", " ").trim();
        return normalizedWhitespace
            .replaceAll("[^\\p{IsAlphabetic}\\p{IsDigit} -]", " ")
                .toUpperCase(Locale.ROOT);
    }

    private String resolveImageFieldValue(String value) {
        Profile activeProfile = profileService.getActiveProfile();
        String imageAssetsLocation = activeProfile.imageAssetsPath();
        if (imageAssetsLocation == null || imageAssetsLocation.isBlank()) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Image assets path is not configured for active profile '" + activeProfile.name() + "'."
            );
        }

        Path imageAssetsRoot = Path.of(imageAssetsLocation).normalize();
        if (!Files.isDirectory(imageAssetsRoot)) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Image assets path does not exist for active profile '" + activeProfile.name() + "'."
            );
        }

        String[] parts = value.substring(IMAGE_TOKEN_PREFIX.length()).split(":", -1);
        if (parts.length == 0 || parts[0].isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Image field token is invalid: " + value);
        }

        Path resolvedPath = parts.length >= 3
                ? resolvePlayerImage(imageAssetsRoot, parts)
                : resolveTeamImage(imageAssetsRoot, parts);

        return resolvedPath.toAbsolutePath().normalize().toString();
    }

    private Path resolveTeamImage(Path imageAssetsRoot, String[] parts) {
        String teamName = parts[0].trim();
        Path searchRoot = imageAssetsRoot.resolve("teams");
        if (parts.length >= 2 && !parts[1].isBlank()) {
            searchRoot = searchRoot.resolve(parts[1].trim());
        }

        return findSingleMatch(searchRoot, teamName, false, "team image");
    }

    private Path resolvePlayerImage(Path imageAssetsRoot, String[] parts) {
        String teamName = parts[0].trim();
        String playerName = parts[2].trim();
        if (playerName.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Player image token is missing a player name.");
        }

        Path playersRoot = imageAssetsRoot.resolve("players");
        Path teamDirectory = findSingleMatch(playersRoot, teamName, true, "player team directory");
        Path searchRoot = teamDirectory;

        if (parts.length >= 4 && !parts[3].isBlank()) {
            searchRoot = findSingleMatch(teamDirectory, parts[3].trim(), true, "player image size directory");
        }

        return findSingleMatch(searchRoot, playerName, false, "player image");
    }

    private Path findSingleMatch(Path root, String searchValue, boolean directory, String targetDescription) {
        if (!Files.isDirectory(root)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Image search directory does not exist: " + root);
        }

        Predicate<Path> typeFilter = directory ? Files::isDirectory : Files::isRegularFile;
        try (java.util.stream.Stream<Path> paths = Files.walk(root)) {
            List<Path> candidates = paths
                    .filter(path -> !path.equals(root))
                    .filter(typeFilter)
                    .sorted(Comparator.comparing(path -> path.getFileName().toString(), String.CASE_INSENSITIVE_ORDER))
                    .toList();

            return selectBestMatch(candidates, searchValue, directory, targetDescription);
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to search for " + targetDescription + " in " + root, exception);
        }
    }

    private Path selectBestMatch(List<Path> candidates, String searchValue, boolean directory, String targetDescription) {
        String trimmedSearchValue = searchValue == null ? "" : searchValue.trim();
        if (trimmedSearchValue.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Image search value is blank for " + targetDescription + ".");
        }

        List<Path> fullMatches = filterMatches(candidates, name -> name.contains(normalizeLookupToken(trimmedSearchValue)), directory);
        if (fullMatches.size() == 1) {
            return fullMatches.get(0);
        }

        String[] tokens = normalizeLookupToken(trimmedSearchValue).split(" ");
        if (tokens.length > 1) {
            List<Path> tokenMatches = filterMatches(candidates, name -> containsAllTokens(name, tokens), directory);
            if (tokenMatches.size() == 1) {
                return tokenMatches.get(0);
            }

            String surname = tokens[tokens.length - 1];
            List<Path> surnameMatches = filterMatches(candidates, name -> name.contains(surname), directory);
            if (surnameMatches.size() == 1) {
                return surnameMatches.get(0);
            }
        }

        throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "Unable to resolve " + targetDescription + " for '" + trimmedSearchValue + "'."
        );
    }

    private List<Path> filterMatches(List<Path> candidates, java.util.function.Function<String, Boolean> matcher, boolean directory) {
        return candidates.stream()
                .filter(path -> matcher.apply(normalizePathName(path, directory)))
                .toList();
    }

    private boolean containsAllTokens(String candidate, String[] tokens) {
        for (String token : tokens) {
            if (!candidate.contains(token)) {
                return false;
            }
        }
        return true;
    }

    private String normalizePathName(Path path, boolean directory) {
        String fileName = path.getFileName().toString();
        String name = directory ? fileName : stripExtension(fileName);
        return normalizeLookupToken(name);
    }

    private String normalizeLookupToken(String value) {
        return value == null
                ? ""
                : value.toLowerCase(Locale.ROOT)
                        .replaceAll("[^\\p{IsAlphabetic}\\p{IsDigit}]+", " ")
                        .trim()
                        .replaceAll("\\s+", " ");
    }

    private String stripExtension(String value) {
        int extensionIndex = value.lastIndexOf('.');
        return extensionIndex <= 0 ? value : value.substring(0, extensionIndex);
    }
}