package com.ignite.mse.service;

import com.ignite.mse.dto.FieldDefinition;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

@Component
public class TemplateFieldDefinitionExtractor {

    public List<FieldDefinition> extractFields(String vdfXml) {
        Document document = XmlSupport.parse(vdfXml, "template VDF");
        NodeList nodes = document.getElementsByTagName("*");
        List<FieldDefinition> fields = new ArrayList<>();
        for (int index = 0; index < nodes.getLength(); index++) {
            Node node = nodes.item(index);
            if (!(node instanceof Element element) || !"fielddef".equals(XmlSupport.localName(element))) {
                continue;
            }

            String name = element.getAttribute("name").trim();
            if (name.isBlank()) {
                continue;
            }
            String label = element.getAttribute("label").trim();
            String value = "";
            NodeList children = element.getChildNodes();
            for (int childIndex = 0; childIndex < children.getLength(); childIndex++) {
                Node child = children.item(childIndex);
                if (child instanceof Element childElement && "value".equals(XmlSupport.localName(childElement))) {
                    value = childElement.getTextContent().trim();
                    break;
                }
            }

            fields.add(new FieldDefinition(name, label.isBlank() ? name : label, value));
        }
        return List.copyOf(fields);
    }
}