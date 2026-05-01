package com.ignite.mse.controller;

import com.ignite.mse.dto.BucketEntriesResponse;
import com.ignite.mse.dto.CreatePageResponse;
import com.ignite.mse.dto.DiscoverBucketsRequest;
import com.ignite.mse.dto.ImageValidationRequest;
import com.ignite.mse.dto.ImageValidationResponse;
import com.ignite.mse.dto.LoadShowsResponse;
import com.ignite.mse.dto.PageCreationRequest;
import com.ignite.mse.dto.PrepareTemplateRequest;
import com.ignite.mse.dto.PrepareTemplateResponse;
import com.ignite.mse.dto.ShowBucketsResponse;
import com.seb4vision.SportsCaptionsServer.service.ProfileService;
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
    private final ProfileService profileService;

    public MseController(
            MseDirectoryService mseDirectoryService,
            PageCreationService pageCreationService,
            ProfileService profileService
    ) {
        this.mseDirectoryService = mseDirectoryService;
        this.pageCreationService = pageCreationService;
        this.profileService = profileService;
    }

    @GetMapping("/shows")
    public LoadShowsResponse loadShows() {
        return mseDirectoryService.loadShows(profileService.getActiveProfile().mseUrl());
    }

    @PostMapping("/shows/buckets")
    public ShowBucketsResponse discoverBuckets(@Valid @RequestBody DiscoverBucketsRequest request) {
        return mseDirectoryService.discoverShowBuckets(request.showEntry(), profileService.getActiveProfile().mseUrl());
    }

    @GetMapping("/buckets/entries")
    public BucketEntriesResponse loadBucketEntries(@RequestParam String bucketUrl) {
        return mseDirectoryService.loadBucketEntries(bucketUrl);
    }

    @PostMapping("/templates/prepare")
    public PrepareTemplateResponse prepareTemplate(@Valid @RequestBody PrepareTemplateRequest request) {
        return pageCreationService.prepareTemplateForPageCreation(
                request.templateEntry().elementCollectionUri(),
                request.templateEntry());
    }

    @PostMapping("/pages")
    public CreatePageResponse createPage(@Valid @RequestBody PageCreationRequest request) {
        return pageCreationService.createPage(
                request.elementCollectionUri(),
                request.modelUri(),
                request.fieldValues(),
                request.templateName());
    }

    @PostMapping("/images/validate")
    public ImageValidationResponse validateImage(@Valid @RequestBody ImageValidationRequest request) {
        return pageCreationService.validateImage(request.imageValue());
    }
}