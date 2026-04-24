package com.ignite.mse.controller;

import com.ignite.mse.config.MseClientProperties;
import com.ignite.mse.dto.BucketEntriesResponse;
import com.ignite.mse.dto.CreatePageResponse;
import com.ignite.mse.dto.DiscoverBucketsRequest;
import com.ignite.mse.dto.LoadShowsResponse;
import com.ignite.mse.dto.PageCreationRequest;
import com.ignite.mse.dto.PrepareTemplateRequest;
import com.ignite.mse.dto.PrepareTemplateResponse;
import com.ignite.mse.dto.ShowBucketsResponse;
import com.ignite.mse.service.MseDirectoryService;
import com.ignite.mse.service.PageCreationService;
import jakarta.validation.Valid;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequestMapping("/api/mse")
public class MseController {

    private final MseDirectoryService mseDirectoryService;
    private final PageCreationService pageCreationService;
    private final MseClientProperties mseClientProperties;

    public MseController(
            MseDirectoryService mseDirectoryService,
            PageCreationService pageCreationService,
            MseClientProperties mseClientProperties
    ) {
        this.mseDirectoryService = mseDirectoryService;
        this.pageCreationService = pageCreationService;
        this.mseClientProperties = mseClientProperties;
    }

    @GetMapping("/shows")
    public LoadShowsResponse loadShows() {
        return mseDirectoryService.loadShows(mseClientProperties.getRootDirectoryUrl());
    }

    @PostMapping("/shows/buckets")
    public ShowBucketsResponse discoverBuckets(@Valid @RequestBody DiscoverBucketsRequest request) {
        return mseDirectoryService.discoverShowBuckets(request.showEntry(), mseClientProperties.getRootDirectoryUrl());
    }

    @GetMapping("/buckets/entries")
    public BucketEntriesResponse loadBucketEntries(@RequestParam String bucketUrl) {
        return mseDirectoryService.loadBucketEntries(bucketUrl);
    }

    @PostMapping("/templates/prepare")
    public PrepareTemplateResponse prepareTemplate(@Valid @RequestBody PrepareTemplateRequest request) {
        return pageCreationService.prepareTemplateForPageCreation(request.templateEntry());
    }

    @PostMapping("/pages")
    public CreatePageResponse createPage(@Valid @RequestBody PageCreationRequest request) {
        return pageCreationService.createPage(
                request.elementCollectionUri(),
                request.modelUri(),
                request.fieldValues(),
                request.templateName());
    }
}