package com.seb4vision.SportsCaptionsServer.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.seb4vision.SportsCaptionsServer.service.GraphicManifestService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/sportscaption/graphics/manifests")
public class GraphicManifestController {

    private final GraphicManifestService graphicManifestService;

    public GraphicManifestController(GraphicManifestService graphicManifestService) {
        this.graphicManifestService = graphicManifestService;
    }

    @GetMapping
    public List<String> getAvailableManifestIds() {
        return graphicManifestService.getAvailableManifestIds();
    }

    @GetMapping("/{manifestId}")
    public JsonNode getManifest(@PathVariable String manifestId) {
        return graphicManifestService.getManifest(manifestId);
    }
}