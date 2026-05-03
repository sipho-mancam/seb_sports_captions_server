package com.ignite.mse.service;

import com.ignite.mse.exception.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PageCreationServiceTest {

    @Test
    void createPageThrowsWhenElementCreationFails() {
        VdfPayloadBuilder payloadBuilder = mock(VdfPayloadBuilder.class);
        ElementCreationClient elementClient = mock(ElementCreationClient.class);
        when(payloadBuilder.buildPayloadResult(anyString(), org.mockito.ArgumentMatchers.anyMap()))
                .thenReturn(new VdfPayloadBuilder.PayloadBuildResult("<payload />", List.of()));
        when(elementClient.postElement(anyString(), anyString(), anyString()))
                .thenReturn(new AtomFeedClient.HttpExchangeResponse(500, null, "Upstream failure"));

        PageCreationService service = new PageCreationService(
                mock(AtomFeedClient.class),
                mock(VdfInspector.class),
                mock(TemplateFieldDefinitionExtractor.class),
                payloadBuilder,
                elementClient
        );

        ApiException exception = assertThrows(ApiException.class, () -> service.createPage(
                "http://localhost/element_collection/1",
                "http://localhost/models/vdf/1",
                Map.of("field", "value"),
                "template"
        ));

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, exception.getStatus());
        assertEquals("Page creation failed with status 500: Upstream failure", exception.getMessage());
    }

    @Test
    void createPageReturnsMissingImagesInResponse() {
        VdfPayloadBuilder payloadBuilder = mock(VdfPayloadBuilder.class);
        ElementCreationClient elementClient = mock(ElementCreationClient.class);
        when(payloadBuilder.buildPayloadResult(anyString(), org.mockito.ArgumentMatchers.anyMap()))
                .thenReturn(new VdfPayloadBuilder.PayloadBuildResult("<payload />", List.of("#img:Missing Team")));
        when(elementClient.postElement(anyString(), anyString(), anyString()))
                .thenReturn(new AtomFeedClient.HttpExchangeResponse(201, "http://localhost/page/1", "Created"));

        PageCreationService service = new PageCreationService(
                mock(AtomFeedClient.class),
                mock(VdfInspector.class),
                mock(TemplateFieldDefinitionExtractor.class),
                payloadBuilder,
                elementClient
        );

        var response = service.createPage(
                "http://localhost/element_collection/1",
                "http://localhost/models/vdf/1",
                Map.of("field", "value"),
                "template"
        );

        assertEquals(201, response.statusCode());
        assertEquals(List.of("#img:Missing Team"), response.missingImages());
        assertTrue(response.payloadXml().contains("<payload />"));
    }

    @Test
    void createPageUsesIncrementingGlobalSlugCounter() {
        VdfPayloadBuilder payloadBuilder = mock(VdfPayloadBuilder.class);
        ElementCreationClient elementClient = mock(ElementCreationClient.class);
        when(payloadBuilder.buildPayloadResult(anyString(), org.mockito.ArgumentMatchers.anyMap()))
                .thenReturn(new VdfPayloadBuilder.PayloadBuildResult("<payload />", List.of()));
        when(elementClient.postElement(anyString(), anyString(), anyString()))
                .thenReturn(new AtomFeedClient.HttpExchangeResponse(201, "http://localhost/page/1", "Created"));

        PageCreationService service = new PageCreationService(
                mock(AtomFeedClient.class),
                mock(VdfInspector.class),
                mock(TemplateFieldDefinitionExtractor.class),
                payloadBuilder,
                elementClient
        );

        var firstResponse = service.createPage(
                "http://localhost/element_collection/1",
                "http://localhost/models/vdf/1",
                Map.of("field", "value"),
                "template-a"
        );
        var secondResponse = service.createPage(
                "http://localhost/element_collection/1",
                "http://localhost/models/vdf/1",
                Map.of("field", "value"),
                "template-b"
        );

        assertTrue(firstResponse.slug().matches("\\d+"));
        assertTrue(secondResponse.slug().matches("\\d+"));
        assertNotEquals(firstResponse.slug(), secondResponse.slug());
        assertEquals(Long.parseLong(firstResponse.slug()) + 1, Long.parseLong(secondResponse.slug()));
    }
}