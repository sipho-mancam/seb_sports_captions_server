package com.ignite.mse.dto;

import java.util.List;

public record PrepareTemplateResponse(
        String templateXml,
        String vdfUrl,
        String vdfXml,
        List<FieldDefinition> fields,
        String elementCollectionUri,
        String modelUri) {
}