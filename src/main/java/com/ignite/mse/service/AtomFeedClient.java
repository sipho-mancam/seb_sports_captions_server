package com.ignite.mse.service;

import com.ignite.mse.config.MseClientProperties;
import com.ignite.mse.exception.ApiException;
import com.ignite.mse.model.FeedData;
import com.ignite.mse.model.FeedEntry;
import com.ignite.mse.model.FeedLink;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

@Component
public class AtomFeedClient {

    private static final String ATOM_NS = "http://www.w3.org/2005/Atom";
    private static final String XML_NS = "http://www.w3.org/XML/1998/namespace";

    private final HttpClient httpClient;
    private final Duration timeout;

    public AtomFeedClient(MseClientProperties properties) {
        this.timeout = Duration.ofSeconds(properties.getTimeoutSeconds());
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(timeout)
                .build();
    }

    public String getText(String url, String accept) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(timeout)
                .header(HttpHeaders.ACCEPT, accept)
                .GET()
                .build();
        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 400) {
                throw new ApiException(HttpStatus.BAD_GATEWAY,
                        "Request to " + url + " failed with status " + response.statusCode());
            }
            return response.body();
        } catch (IOException | InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Failed requesting " + url, exception);
        }
    }

    public FeedData fetchFeed(String url) {
        String xml = getText(url, "application/atom+xml");
        return parseFeed(xml, url);
    }

    public FeedData parseFeed(String xmlText, String sourceUrl) {
        Document document = XmlSupport.parse(xmlText, sourceUrl);
        Element root = document.getDocumentElement();
        if (!"feed".equals(XmlSupport.localName(root))) {
            throw new ApiException(HttpStatus.BAD_GATEWAY,
                    "Expected Atom feed at " + sourceUrl + ", got " + XmlSupport.localName(root));
        }

        String baseUrl = root.getAttributeNS(XML_NS, "base");
        if (baseUrl == null || baseUrl.isBlank()) {
            baseUrl = sourceUrl;
        }

        List<FeedEntry> entries = new ArrayList<>();
        NodeList children = root.getChildNodes();
        for (int index = 0; index < children.getLength(); index++) {
            Node child = children.item(index);
            if (!(child instanceof Element element) || !ATOM_NS.equals(element.getNamespaceURI()) || !"entry".equals(element.getLocalName())) {
                continue;
            }

            String title = readChildText(element, "title");
            String summary = readChildText(element, "summary");
            String id = readChildText(element, "id");
            List<String> categories = new ArrayList<>();
            List<FeedLink> links = new ArrayList<>();

            NodeList entryChildren = element.getChildNodes();
            for (int entryIndex = 0; entryIndex < entryChildren.getLength(); entryIndex++) {
                Node entryChild = entryChildren.item(entryIndex);
                if (!(entryChild instanceof Element entryElement) || !ATOM_NS.equals(entryElement.getNamespaceURI())) {
                    continue;
                }

                switch (Objects.requireNonNullElse(entryElement.getLocalName(), "")) {
                    case "category" -> {
                        String term = entryElement.getAttribute("term").trim();
                        if (!term.isBlank()) {
                            categories.add(term);
                        }
                    }
                    case "link" -> {
                        String href = entryElement.getAttribute("href").trim();
                        if (!href.isBlank()) {
                            links.add(new FeedLink(
                                    resolve(baseUrl, href),
                                    entryElement.getAttribute("rel").trim(),
                                    entryElement.getAttribute("type").trim()));
                        }
                    }
                    default -> {
                    }
                }
            }

            entries.add(new FeedEntry(title, summary, id, List.copyOf(categories), List.copyOf(links), XmlSupport.toString(element), null));
        }

        return new FeedData(baseUrl, List.copyOf(entries), xmlText);
    }

    public String firstLink(List<FeedLink> links, String rel, String typeContains, String hrefContains) {
        for (FeedLink link : links) {
            if (rel != null && !rel.equals(link.rel())) {
                continue;
            }
            if (typeContains != null && (link.type() == null || !link.type().contains(typeContains))) {
                continue;
            }
            if (hrefContains != null && (link.href() == null || !link.href().contains(hrefContains))) {
                continue;
            }
            return link.href();
        }
        return null;
    }

    public String getOrigin(String url) {
        URI uri = URI.create(url);
        int port = uri.getPort();
        return port > 0
                ? uri.getScheme() + "://" + uri.getHost() + ":" + port
                : uri.getScheme() + "://" + uri.getHost();
    }

    public HttpExchangeResponse postXml(String url, String body, String contentType, String accept, String slug) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                .timeout(timeout)
                .header(HttpHeaders.CONTENT_TYPE, contentType)
                .header(HttpHeaders.ACCEPT, accept)
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (slug != null && !slug.isBlank()) {
            builder.header("Slug", slug);
        }

        try {
            HttpResponse<String> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            return new HttpExchangeResponse(
                    response.statusCode(),
                    response.headers().firstValue(HttpHeaders.LOCATION).orElse(""),
                    response.body());
        } catch (IOException | InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Failed posting XML to " + url, exception);
        }
    }

    private static String readChildText(Element parent, String localName) {
        NodeList nodes = parent.getElementsByTagNameNS(ATOM_NS, localName);
        if (nodes.getLength() == 0) {
            return "";
        }
        return nodes.item(0).getTextContent().trim();
    }

    private static String resolve(String baseUrl, String href) {
        try {
            return new URI(baseUrl).resolve(href).toString();
        } catch (URISyntaxException exception) {
            return href;
        }
    }

    public record HttpExchangeResponse(int statusCode, String location, String body) {
    }
}