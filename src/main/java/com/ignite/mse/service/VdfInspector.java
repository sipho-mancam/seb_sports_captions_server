package com.ignite.mse.service;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

@Component
public class VdfInspector {

    private static final Pattern VDF_URL_PATTERN = Pattern.compile("https?://[^\\s\"']+vdf[^\\s\"']*", Pattern.CASE_INSENSITIVE);

    public String findVdfLinkInXml(String xmlText) {
        try {
            Document document = XmlSupport.parse(xmlText, "inline VDF search");
            NodeList nodes = document.getElementsByTagName("*");
            for (int index = 0; index < nodes.getLength(); index++) {
                Node node = nodes.item(index);
                if (!(node instanceof Element element) || !"link".equals(XmlSupport.localName(element))) {
                    continue;
                }
                String href = element.getAttribute("href").trim();
                String type = element.getAttribute("type").trim().toLowerCase();
                if (href.toLowerCase().contains("vdf") || type.contains("vdf")) {
                    return href;
                }
            }
        } catch (RuntimeException ignored) {
        }

        Matcher matcher = VDF_URL_PATTERN.matcher(xmlText);
        return matcher.find() ? matcher.group() : null;
    }

    public List<FieldValuePair> extractFielddefNameValues(String vdfXml) {
        try {
            Document document = XmlSupport.parse(vdfXml, "VDF document");
            NodeList nodes = document.getElementsByTagName("*");
            List<FieldValuePair> rows = new ArrayList<>();
            for (int index = 0; index < nodes.getLength(); index++) {
                Node node = nodes.item(index);
                if (!(node instanceof Element element) || !"fielddef".equals(XmlSupport.localName(element))) {
                    continue;
                }
                String name = element.getAttribute("name").trim();
                if (name.isBlank()) {
                    continue;
                }
                String value = "";
                NodeList children = element.getChildNodes();
                for (int childIndex = 0; childIndex < children.getLength(); childIndex++) {
                    Node child = children.item(childIndex);
                    if (child instanceof Element childElement && "value".equals(XmlSupport.localName(childElement))) {
                        value = childElement.getTextContent().trim();
                        break;
                    }
                }
                rows.add(new FieldValuePair(name, value));
            }
            return List.copyOf(rows);
        } catch (RuntimeException ignored) {
            return List.of();
        }
    }

    public String resolveRelative(String baseUrl, String href) {
        return URI.create(baseUrl).resolve(href).toString();
    }

    public record FieldValuePair(String name, String value) {
    }
}