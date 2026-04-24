package com.ignite.mse.service;

import org.springframework.stereotype.Component;

@Component
public class ElementCreationClient {

    private final AtomFeedClient atomFeedClient;

    public ElementCreationClient(AtomFeedClient atomFeedClient) {
        this.atomFeedClient = atomFeedClient;
    }

    public AtomFeedClient.HttpExchangeResponse postElement(String elementCollectionUri, String payloadXml, String slug) {
        return atomFeedClient.postXml(
                elementCollectionUri,
                payloadXml,
                "application/vnd.vizrt.payload+xml",
                "application/atom+xml",
                slug);
    }
}