package com.seb4vision.SportsCaptionsServer.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.util.UriUtils;

import java.io.IOException;
import java.net.URI;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class RugbyVizServiceImpl implements RugbyVizService {

    private static final Pattern PATH_PARAMETER_PATTERN = Pattern.compile("\\{([^/{}]+)}");
    private static final String DATA_QUERY_PATH = "/api/v1/sportscaption/rugbyviz/data";

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String tournamentsPath;
    private final String matchSearchPath;
    private final String matchStatsPath;
    private final String username;
    private final String password;
    private final String bearerToken;
    private final JsonNode manifestRoot;
    private final String manifestSource;

    public RugbyVizServiceImpl(
            RestClient.Builder restClientBuilder,
            ObjectMapper objectMapper,
            @Value("${rugbyviz.api.base-url:https://api.rugbyviz.com}") String baseUrl,
            @Value("${rugbyviz.api.tournaments-path:/api/tournaments}") String tournamentsPath,
            @Value("${rugbyviz.api.match-search-path:/rugby/v1/match/search}") String matchSearchPath,
            @Value("${rugbyviz.api.match-stats-path:/rugby/v1/matchstats/{matchId}}") String matchStatsPath,
            @Value("${rugbyviz.api.manifest-location:classpath:rugby_api_manifest.json}") Resource manifestResource,
            @Value("${rugbyviz.api.username:}") String username,
            @Value("${rugbyviz.api.password:}") String password,
            @Value("${rugbyviz.api.bearer-token:}") String bearerToken
    ) {
        this.restClient = restClientBuilder.baseUrl(baseUrl).build();
        this.objectMapper = objectMapper;
        this.tournamentsPath = tournamentsPath;
        this.matchSearchPath = matchSearchPath;
        this.matchStatsPath = matchStatsPath;
        this.username = username;
        this.password = password;
        this.bearerToken = bearerToken;
        this.manifestRoot = readManifest(manifestResource);
        this.manifestSource = readManifestSource(this.manifestRoot);
    }

    @Override
    public JsonNode getTournaments() {
        RestClient.RequestHeadersSpec<?> request = restClient.get().uri(tournamentsPath);
        request = applyAuthentication(request);

        return request.retrieve().body(JsonNode.class);
    }

    @Override
    public JsonNode searchMatchesByDate(LocalDate date, Long compId, Long seasonId) {
        String searchDate = date.toString();
        String currentDate = LocalDate.now().toString();

        RestClient.RequestHeadersSpec<?> request = restClient.get().uri(uriBuilder -> uriBuilder
                .path(matchSearchPath)
                .queryParam("from", searchDate)
                .queryParam("to", currentDate)
                .build());

        request = applyAuthentication(request);

        JsonNode response = request.retrieve().body(JsonNode.class);
        if (response == null) {
            return objectMapper.createArrayNode();
        }

        return filterResponseByCompetitionAndSeason(response, compId, seasonId);
    }

    @Override
    public JsonNode getMatchStats(Long matchId) {
        RestClient.RequestHeadersSpec<?> request = restClient.get().uri(uriBuilder -> uriBuilder
                .path(matchStatsPath)
                .queryParam("aggregates", "all")
                .build(matchId));

        request = applyAuthentication(request);

        return request.retrieve().body(JsonNode.class);
    }

    @Override
    public JsonNode getManifestCatalog() {
        ObjectNode catalog = objectMapper.createObjectNode();
        catalog.put("source", manifestSource);
        catalog.put("queryEndpoint", DATA_QUERY_PATH);

        ArrayNode items = objectMapper.createArrayNode();
        JsonNode dataTypes = manifestRoot.path("dataTypes");
        if (dataTypes.isArray()) {
            for (JsonNode dataTypeNode : dataTypes) {
                String dataType = dataTypeNode.asText();
                JsonNode definition = manifestRoot.path(dataType);
                if (definition.isMissingNode()) {
                    continue;
                }

                if (hasTypes(definition)) {
                    for (JsonNode typeNode : definition.path("types")) {
                        String type = typeNode.asText();
                        JsonNode typeDefinition = definition.path(type);
                        if (!typeDefinition.isMissingNode()) {
                            items.add(buildCatalogEntry(dataType, type, typeDefinition));
                        }
                    }
                    continue;
                }

                items.add(buildCatalogEntry(dataType, null, definition));
            }
        }

        catalog.set("items", items);
        return catalog;
    }

    @Override
    public JsonNode getManifestData(String dataType, String type, Map<String, String> parameters) {
        JsonNode endpointDefinition = resolveEndpointDefinition(dataType, type);
        String endpointTemplate = endpointDefinition.path("endpoint").asText(null);

        if (!StringUtils.hasText(endpointTemplate)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "No endpoint configured for dataType '" + dataType + "'"
            );
        }

        Map<String, String> requestParameters = new LinkedHashMap<>(parameters);
        String resolvedEndpoint = replacePathParameters(endpointTemplate, requestParameters);
        URI requestUri = buildManifestUri(resolvedEndpoint, requestParameters);

        RestClient.RequestHeadersSpec<?> request = restClient.get().uri(requestUri);
        request = applyAuthentication(request);

        return request.retrieve().body(JsonNode.class);
    }

    private ObjectNode buildCatalogEntry(String dataType, String type, JsonNode definition) {
        String endpointTemplate = definition.path("endpoint").asText("");
        ObjectNode entry = objectMapper.createObjectNode();
        entry.put("dataType", dataType);
        if (StringUtils.hasText(type)) {
            entry.put("type", type);
        }
        entry.put("sourceUri", ensureTrailingSlash(manifestSource) + endpointTemplate);
        entry.put("queryUri", buildQueryTemplate(dataType, type, endpointTemplate));
        entry.set("requiredParameters", extractRequiredParameters(endpointTemplate, type));
        return entry;
    }

    private boolean hasTypes(JsonNode definition) {
        JsonNode types = definition.path("types");
        return types.isArray() && !types.isEmpty();
    }

    private String buildQueryTemplate(String dataType, String type, String endpointTemplate) {
        UriComponentsBuilder uriBuilder = UriComponentsBuilder.fromPath(DATA_QUERY_PATH)
                .queryParam("dataType", encodeQueryValue(dataType));

        if (StringUtils.hasText(type)) {
            uriBuilder.queryParam("type", encodeQueryValue(type));
        }

        for (String parameter : extractPathParameters(endpointTemplate)) {
            uriBuilder.queryParam(parameter, "{" + parameter + "}");
        }

        return uriBuilder.build(false).toUriString();
    }

    private String encodeQueryValue(String value) {
        return UriUtils.encodeQueryParam(value, java.nio.charset.StandardCharsets.UTF_8);
    }

    private ArrayNode extractRequiredParameters(String endpointTemplate, String type) {
        ArrayNode requiredParameters = objectMapper.createArrayNode();
        if (StringUtils.hasText(type)) {
            requiredParameters.add("type");
        }

        for (String parameter : extractPathParameters(endpointTemplate)) {
            requiredParameters.add(parameter);
        }

        return requiredParameters;
    }

    private List<String> extractPathParameters(String endpointTemplate) {
        Matcher matcher = PATH_PARAMETER_PATTERN.matcher(endpointTemplate);
        List<String> parameters = new ArrayList<>();

        while (matcher.find()) {
            parameters.add(matcher.group(1));
        }

        return parameters;
    }

    private JsonNode resolveEndpointDefinition(String dataType, String type) {
        JsonNode dataTypeNode = manifestRoot.path(dataType);
        if (dataTypeNode.isMissingNode()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Unsupported dataType '" + dataType + "'"
            );
        }

        JsonNode supportedTypes = dataTypeNode.path("types");
        if (supportedTypes.isArray() && !supportedTypes.isEmpty()) {
            if (!StringUtils.hasText(type)) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "The 'type' parameter is required for dataType '" + dataType + "'"
                );
            }

            boolean supported = false;
            for (JsonNode supportedType : supportedTypes) {
                if (type.equalsIgnoreCase(supportedType.asText())) {
                    supported = true;
                    break;
                }
            }

            if (!supported) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Unsupported type '" + type + "' for dataType '" + dataType + "'"
                );
            }

            return dataTypeNode.path(type);
        }

        return dataTypeNode;
    }

    private String replacePathParameters(String endpointTemplate, Map<String, String> parameters) {
        Matcher matcher = PATH_PARAMETER_PATTERN.matcher(endpointTemplate);
        StringBuilder resolvedEndpoint = new StringBuilder();
        List<String> consumedParameters = new ArrayList<>();

        while (matcher.find()) {
            String parameterName = matcher.group(1);
            String parameterValue = parameters.get(parameterName);

            if (!StringUtils.hasText(parameterValue)) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Missing required parameter '" + parameterName + "'"
                );
            }

            matcher.appendReplacement(resolvedEndpoint, Matcher.quoteReplacement(parameterValue));
            consumedParameters.add(parameterName);
        }

        matcher.appendTail(resolvedEndpoint);
        consumedParameters.forEach(parameters::remove);
        return resolvedEndpoint.toString();
    }

    private URI buildManifestUri(String resolvedEndpoint, Map<String, String> parameters) {
        URI baseUri = URI.create(ensureTrailingSlash(manifestSource));
        URI endpointUri = baseUri.resolve(resolvedEndpoint);
        UriComponentsBuilder uriBuilder = UriComponentsBuilder.fromUri(endpointUri);

        parameters.forEach((key, value) -> {
            if (StringUtils.hasText(value)) {
                uriBuilder.queryParam(key, value);
            }
        });

        return uriBuilder.build(true).toUri();
    }

    private JsonNode readManifest(Resource manifestResource) {
        try {
            return objectMapper.readTree(manifestResource.getInputStream());
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to load RugbyViz API manifest", exception);
        }
    }

    private String readManifestSource(JsonNode manifest) {
        String source = manifest.path("source").asText(null);
        if (!StringUtils.hasText(source)) {
            throw new IllegalStateException("RugbyViz API manifest is missing the source field");
        }

        return source;
    }

    private String ensureTrailingSlash(String value) {
        return value.endsWith("/") ? value : value + "/";
    }

    private JsonNode filterResponseByCompetitionAndSeason(JsonNode response, Long compId, Long seasonId) {
        if (response.isArray()) {
            return filterMatchArray((ArrayNode) response, compId, seasonId);
        }

        if (response.isObject()) {
            ObjectNode copy = response.deepCopy();

            for (String key : new String[]{"matches", "data", "items", "results"}) {
                JsonNode node = copy.get(key);
                if (node != null && node.isArray()) {
                    copy.set(key, filterMatchArray((ArrayNode) node, compId, seasonId));
                    return copy;
                }
            }
        }

        return objectMapper.createArrayNode();
    }

    private ArrayNode filterMatchArray(ArrayNode source, Long compId, Long seasonId) {
        ArrayNode filtered = objectMapper.createArrayNode();

        for (JsonNode match : source) {
            if (isMatchingCompetitionAndSeason(match, compId, seasonId)) {
                filtered.add(match);
            }
        }

        return filtered;
    }

    private boolean isMatchingCompetitionAndSeason(JsonNode match, Long compId, Long seasonId) {
        if (match == null || !match.isObject()) {
            return false;
        }

        long matchCompId = getNestedLong(match, "compId", "competitionId", "competition.id", "comp.id");
        long matchSeasonId = getNestedLong(match, "seasonId", "season.id");

        return matchCompId == compId && matchSeasonId == seasonId;
    }

    private long getNestedLong(JsonNode node, String... paths) {
        for (String path : paths) {
            JsonNode current = node;
            String[] segments = path.split("\\.");
            boolean exists = true;

            for (String segment : segments) {
                if (current == null || current.isMissingNode()) {
                    exists = false;
                    break;
                }
                current = current.path(segment);
            }

            if (exists && current != null && current.canConvertToLong()) {
                return current.longValue();
            }
        }

        return Long.MIN_VALUE;
    }

    private RestClient.RequestHeadersSpec<?> applyAuthentication(RestClient.RequestHeadersSpec<?> request) {
        if (StringUtils.hasText(username) && StringUtils.hasText(password)) {
            return request.headers(headers -> headers.setBasicAuth(username, password));
        }

        if (StringUtils.hasText(bearerToken)) {
            return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerToken);
        }

        return request;
    }
}