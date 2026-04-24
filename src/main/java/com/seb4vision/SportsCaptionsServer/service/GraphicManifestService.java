package com.seb4vision.SportsCaptionsServer.service;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;

public interface GraphicManifestService {

    List<String> getAvailableManifestIds();

    JsonNode getManifest(String manifestId);
}