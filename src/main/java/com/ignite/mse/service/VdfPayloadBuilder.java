package com.ignite.mse.service;

import com.ignite.mse.exception.ApiException;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

@Component
public class VdfPayloadBuilder {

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
                .append(HtmlUtils.htmlEscape(value == null ? "" : value))
                .append("</value></field>"));

        builder.append("</payload>");
        return builder.toString();
    }
}