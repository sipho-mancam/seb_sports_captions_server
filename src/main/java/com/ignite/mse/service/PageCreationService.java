package com.ignite.mse.service;

import com.ignite.mse.dto.CreatePageResponse;
import com.ignite.mse.dto.FieldDefinition;
import com.ignite.mse.dto.ImageValidationResponse;
import com.ignite.mse.dto.PrepareTemplateResponse;
import com.ignite.mse.exception.ApiException;
import com.ignite.mse.model.FeedEntry;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

@Service
public class PageCreationService {

    private static final AtomicLong SLUG_COUNTER = new AtomicLong();

    private final AtomFeedClient feedClient;
    private final VdfInspector vdfInspector;
    private final TemplateFieldDefinitionExtractor fieldExtractor;
    private final VdfPayloadBuilder payloadBuilder;
    private final ElementCreationClient elementClient;

    public PageCreationService(
            AtomFeedClient feedClient,
            VdfInspector vdfInspector,
            TemplateFieldDefinitionExtractor fieldExtractor,
            VdfPayloadBuilder payloadBuilder,
            ElementCreationClient elementClient) {
        this.feedClient = feedClient;
        this.vdfInspector = vdfInspector;
        this.fieldExtractor = fieldExtractor;
        this.payloadBuilder = payloadBuilder;
        this.elementClient = elementClient;
    }

    public PrepareTemplateResponse prepareTemplateForPageCreation(String elementCollectionUri, FeedEntry templateEntry) {
        String directVdf = feedClient.firstLink(templateEntry.links(), null, null, "vdf");
        if (directVdf == null) {
            directVdf = feedClient.firstLink(templateEntry.links(), null, "vdf", null);
        }

        String templateXml = templateEntry.xml();
        if (directVdf == null) {
            String entryUrl = feedClient.firstLink(templateEntry.links(), "self", "type=entry", null);
            if (entryUrl == null) {
                entryUrl = feedClient.firstLink(templateEntry.links(), "edit", "type=entry", null);
            }
            if (entryUrl == null) {
                entryUrl = feedClient.firstLink(templateEntry.links(), "alternate", "type=feed", null);
            }
            if (entryUrl != null) {
                templateXml = feedClient.getText(entryUrl, "application/atom+xml");
                directVdf = vdfInspector.findVdfLinkInXml(templateXml);
            }
        }

        if (directVdf == null || directVdf.isBlank()) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Could not locate a VDF link for the selected template.");
        }

        String baseLink = feedClient.firstLink(templateEntry.links(), "alternate", null, null);
        String vdfUrl = URI.create(baseLink == null ? "" : baseLink).resolve(directVdf).toString();
        String vdfXml = fetchVdf(vdfUrl);
        List<FieldDefinition> fields = fieldExtractor.extractFields(vdfXml);
        String modelUri = extractModelUri(vdfXml, vdfUrl);
        if (modelUri.isBlank()) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Could not determine model URI from the returned VDF.");
        }

        return new PrepareTemplateResponse(templateXml, vdfUrl, vdfXml, fields, elementCollectionUri, modelUri);
    }

    public CreatePageResponse createPage(String elementCollectionUri, String modelUri, Map<String, String> fieldValues, String templateName) {
        if (elementCollectionUri == null || elementCollectionUri.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Element collection URI is missing for the selected show.");
        }
        if (!elementCollectionUri.contains("/element_collection/")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Create page must POST to an Element Collection URI.");
        }
        if (modelUri == null || !modelUri.contains("/models/vdf/")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid model URI: expected a /models/vdf/ URI.");
        }

        String slug = buildSlug();
        VdfPayloadBuilder.PayloadBuildResult payloadBuildResult = payloadBuilder.buildPayloadResult(modelUri, fieldValues);
        String payloadXml = payloadBuildResult.payloadXml();
        AtomFeedClient.HttpExchangeResponse response = elementClient.postElement(elementCollectionUri, payloadXml, slug);
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            HttpStatus responseStatus = HttpStatus.resolve(response.statusCode());
            throw new ApiException(
                responseStatus == null ? HttpStatus.BAD_GATEWAY : responseStatus,
                buildPageCreationFailureMessage(response)
            );
        }
        dumpPayloadIfCreated(templateName, payloadXml, response.statusCode());
        return new CreatePageResponse(
                response.statusCode(),
                response.location(),
                response.body(),
                payloadXml,
                slug,
                payloadBuildResult.missingImages());
    }

    public ImageValidationResponse validateImage(String imageValue) {
        return new ImageValidationResponse(payloadBuilder.imageExists(imageValue));
    }

    private String buildPageCreationFailureMessage(AtomFeedClient.HttpExchangeResponse response) {
        String responseBody = response.body() == null ? "" : response.body().trim();
        if (responseBody.isBlank()) {
            return "Page creation failed with status " + response.statusCode() + ".";
        }

        return "Page creation failed with status " + response.statusCode() + ": " + responseBody;
    }

    private String extractModelUri(String vdfXml, String vdfUrl) {
        List<String> candidates = new ArrayList<>();
        candidates.add(vdfUrl);

        try {
            Document document = XmlSupport.parse(vdfXml, vdfUrl);
            Element root = document.getDocumentElement();
            String model = root.getAttribute("model").trim();
            if (!model.isBlank()) {
                candidates.add(URI.create(vdfUrl).resolve(model).toString());
            }

            NodeList nodes = document.getElementsByTagName("*");
            for (int index = 0; index < nodes.getLength(); index++) {
                Node node = nodes.item(index);
                if (!(node instanceof Element element) || !"link".equals(XmlSupport.localName(element))) {
                    continue;
                }
                String rel = element.getAttribute("rel").trim().toLowerCase();
                String href = element.getAttribute("href").trim();
                if (!href.isBlank() && List.of("master_template", "alternate", "self", "related").contains(rel)) {
                    candidates.add(URI.create(vdfUrl).resolve(href).toString());
                }
            }
        } catch (RuntimeException ignored) {
        }

        for (String candidate : candidates) {
            String normalized = normalizeModelUri(candidate);
            if (isValidVdfModelUri(normalized)) {
                return normalized;
            }
        }
        return "";
    }

    private String normalizeModelUri(String uri) {
        if (uri == null || uri.isBlank()) {
            return "";
        }
        return uri.replace("/models/master_template/", "/models/vdf/");
    }

    private boolean isValidVdfModelUri(String uri) {
        return uri != null && uri.contains("/models/vdf/");
    }

    private String buildSlug() {
        return Long.toString(SLUG_COUNTER.incrementAndGet());
    }

    private void dumpPayloadIfCreated(String templateName, String payloadXml, int statusCode) {
        if (statusCode != HttpStatus.CREATED.value()) {
            return;
        }

        String baseName = templateName == null || templateName.isBlank() ? "Untitled" : templateName.trim();
        String randomSuffix = UUID.randomUUID().toString().substring(0, 8);
        String safeFileName = baseName.replaceAll("[\\\\/:*?\"<>|]", "_") + "-" + randomSuffix + ".xml";
        Path outputPath = Path.of(safeFileName);
        try {
            Files.writeString(
                    outputPath,
                    payloadXml,
                    StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING);
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to dump page creation payload to '" + outputPath + "'", exception);
        }
    }

    private String fetchVdf(String vdfUrl) {
        try {
            return feedClient.getText(vdfUrl, "*/*");
        } catch (RuntimeException exception) {
            return feedClient.getText(vdfUrl, "application/xml");
        }
    }
}