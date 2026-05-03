package com.ignite.mse.service;

import com.ignite.mse.exception.ApiException;
import com.seb4vision.SportsCaptionsServer.model.Profile;
import com.seb4vision.SportsCaptionsServer.service.ProfileService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

@Component
public class VdfPayloadBuilder {

    private static final String IMAGE_TOKEN_PREFIX = "#img:";
    private static final Logger logger = LoggerFactory.getLogger(VdfPayloadBuilder.class);

    private final ProfileService profileService;

    public VdfPayloadBuilder(ProfileService profileService) {
        this.profileService = profileService;
    }

    public String buildPayload(String modelUri, Map<String, String> fieldValues) {
        return buildPayloadResult(modelUri, fieldValues).payloadXml();
    }

    public PayloadBuildResult buildPayloadResult(String modelUri, Map<String, String> fieldValues) {
        if (modelUri == null || modelUri.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Missing model URI for payload construction.");
        }

        StringBuilder builder = new StringBuilder();
        builder.append("<payload xmlns=\"http://www.vizrt.com/types\" model=\"")
                .append(HtmlUtils.htmlEscape(modelUri))
                .append("\">");

        List<String> missingImages = new ArrayList<>();

        fieldValues.forEach((key, value) -> builder.append("<field name=\"")
                .append(HtmlUtils.htmlEscape(key))
                .append("\"><value>")
            .append(HtmlUtils.htmlEscape(resolveFieldValue(key, value, missingImages)))
                .append("</value></field>"));

        builder.append("</payload>");
        return new PayloadBuildResult(builder.toString(), List.copyOf(missingImages));
    }

    public boolean imageExists(String imageValue) {
        if (imageValue == null || imageValue.isBlank()) {
            return false;
        }

        try {
            String trimmedValue = imageValue.trim();
            if (!trimmedValue.startsWith(IMAGE_TOKEN_PREFIX)) {
                return false;
            }

            resolveImageFieldValue(trimmedValue);
            return true;
        } catch (ApiException | IllegalStateException exception) {
            logger.info("Image validation failed for '{}': {}", imageValue, exception.getMessage());
            return false;
        }
    }

    private String resolveFieldValue(String fieldKey, String value, List<String> missingImages) {
        if (value == null) {
            return "";
        }

        String trimmedValue = value.trim();
        if (trimmedValue.startsWith(IMAGE_TOKEN_PREFIX)) {
            try {
                return resolveImageFieldValue(trimmedValue);
            } catch (ApiException | IllegalStateException exception) {
                logger.warn("Image lookup failed for '{}' in field '{}': {}", trimmedValue, fieldKey, exception.getMessage());
                missingImages.add(trimmedValue);
                return "";
            }
        }

        return sanitizeFieldValue(trimmedValue);
    }

    private String sanitizeFieldValue(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }

        String normalizedWhitespace = value.replaceAll("\\s+", " ").trim();
        return normalizedWhitespace
            .replaceAll("[^\\p{IsAlphabetic}\\p{IsDigit} % -]", " ")
                .toUpperCase(Locale.ROOT);
    }

    private String resolveImageFieldValue(String value) {
        Path imageAssetsRoot = getImageAssetsRoot();

        String[] parts = value.substring(IMAGE_TOKEN_PREFIX.length()).split(":", -1);
        if (parts.length == 0 || parts[0].isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Image field token is invalid: " + value);
        }

        Path resolvedPath = parts.length >= 3
                ? resolvePlayerImage(imageAssetsRoot, parts)
                : resolveTeamImage(imageAssetsRoot, parts);

        return resolvedPath.toAbsolutePath().normalize().toString();
    }

    private Path getImageAssetsRoot() {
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

        return imageAssetsRoot;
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

        logger.info(
                "Searching {} in '{}' for '{}'",
                targetDescription,
                root.toAbsolutePath().normalize(),
                searchValue
        );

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

        String normalizedSearchValue = normalizeLookupToken(trimmedSearchValue);
        logger.info(
                "Candidate {} entries for '{}': {}",
                targetDescription,
                trimmedSearchValue,
                candidates.stream().map(path -> path.toAbsolutePath().normalize().toString()).toList()
        );

        List<Path> fullMatches = filterMatches(candidates, name -> name.contains(normalizedSearchValue), directory);
        Path resolved = resolveSingleMatch(fullMatches, targetDescription, trimmedSearchValue, "full-name");
        if (resolved != null) {
            return resolved;
        }

        String[] tokens = normalizedSearchValue.split(" ");
        if (tokens.length > 1) {
            List<Path> tokenMatches = filterMatches(candidates, name -> containsAllTokens(name, tokens), directory);
            resolved = resolveSingleMatch(tokenMatches, targetDescription, trimmedSearchValue, "tokenized");
            if (resolved != null) {
                return resolved;
            }

            String surname = tokens[tokens.length - 1];
            List<Path> surnameMatches = filterMatches(candidates, name -> name.contains(surname), directory);
            resolved = resolveSingleMatch(surnameMatches, targetDescription, trimmedSearchValue, "surname");
            if (resolved != null) {
                return resolved;
            }
        }

        logger.warn("No {} match found for '{}'", targetDescription, trimmedSearchValue);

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
                : Normalizer.normalize(value, Normalizer.Form.NFD)
                        .replaceAll("\\p{M}+", "")
                        .toLowerCase(Locale.ROOT)
                        .replaceAll("[^\\p{IsAlphabetic}\\p{IsDigit}]+", " ")
                        .trim()
                        .replaceAll("\\s+", " ");
    }

    private Path resolveSingleMatch(List<Path> matches, String targetDescription, String searchValue, String strategy) {
        if (matches.size() == 1) {
            Path match = matches.get(0);
            logger.info(
                    "Resolved {} for '{}' using {} search: {}",
                    targetDescription,
                    searchValue,
                    strategy,
                    match.toAbsolutePath().normalize()
            );
            return match;
        }

        if (!matches.isEmpty()) {
            Path preferredMatch = selectPreferredMatch(matches, searchValue);
            logger.info(
                    "Multiple {} candidates for '{}' using {} search: {}. Selected: {}",
                    targetDescription,
                    searchValue,
                    strategy,
                    matches.stream().map(path -> path.toAbsolutePath().normalize().toString()).toList(),
                    preferredMatch.toAbsolutePath().normalize()
            );
            return preferredMatch;
        }

        return null;
    }

    private Path selectPreferredMatch(List<Path> matches, String searchValue) {
        String normalizedSearchValue = normalizeLookupToken(searchValue);
        int searchTokenCount = normalizedSearchValue.isBlank() ? 0 : normalizedSearchValue.split(" ").length;

        return matches.stream()
                .min(Comparator
                        .comparingInt((Path path) -> exactMatchRank(path, normalizedSearchValue))
                        .thenComparingInt(path -> extraTokenCount(path, normalizedSearchValue, searchTokenCount))
                        .thenComparingInt(path -> normalizePathName(path, Files.isDirectory(path)).length())
                        .thenComparing(path -> path.toAbsolutePath().normalize().toString(), String.CASE_INSENSITIVE_ORDER))
                .orElse(matches.get(0));
    }

    private int exactMatchRank(Path path, String normalizedSearchValue) {
        String normalizedPathName = normalizePathName(path, Files.isDirectory(path));
        if (normalizedPathName.equals(normalizedSearchValue)) {
            return 0;
        }
        if (normalizedPathName.startsWith(normalizedSearchValue + " ")) {
            return 1;
        }
        if (normalizedPathName.contains(" " + normalizedSearchValue + " ")) {
            return 2;
        }
        if (normalizedPathName.endsWith(" " + normalizedSearchValue)) {
            return 3;
        }
        return 4;
    }

    private int extraTokenCount(Path path, String normalizedSearchValue, int searchTokenCount) {
        String normalizedPathName = normalizePathName(path, Files.isDirectory(path));
        int pathTokenCount = normalizedPathName.isBlank() ? 0 : normalizedPathName.split(" ").length;
        return Math.max(0, pathTokenCount - searchTokenCount);
    }

    public record PayloadBuildResult(String payloadXml, List<String> missingImages) {
    }

    private String stripExtension(String value) {
        int extensionIndex = value.lastIndexOf('.');
        return extensionIndex <= 0 ? value : value.substring(0, extensionIndex);
    }
}