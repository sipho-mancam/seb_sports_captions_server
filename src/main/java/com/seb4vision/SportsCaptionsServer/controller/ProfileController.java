package com.seb4vision.SportsCaptionsServer.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.seb4vision.SportsCaptionsServer.dto.AddProfilePageRequest;
import com.seb4vision.SportsCaptionsServer.dto.CreateProfileRequest;
import com.seb4vision.SportsCaptionsServer.dto.SetActiveProfileRequest;
import com.seb4vision.SportsCaptionsServer.dto.UpdateSelectedShowRequest;
import com.seb4vision.SportsCaptionsServer.model.Profile;
import com.seb4vision.SportsCaptionsServer.model.ProfilePage;
import com.seb4vision.SportsCaptionsServer.service.ProfileService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/v1/sportscaption/profiles")
public class ProfileController {

    private final ProfileService profileService;

    public ProfileController(ProfileService profileService) {
        this.profileService = profileService;
    }

    @PostMapping
    public Profile createProfile(@Valid @RequestBody CreateProfileRequest request) {
        return profileService.createProfile(request);
    }

    @GetMapping
    public List<Profile> getProfiles() {
        return profileService.getProfiles();
    }

    @GetMapping("/active")
    public Profile getActiveProfile() {
        return profileService.getActiveProfile();
    }

    @GetMapping("/active/stats-page-defaults")
    public JsonNode getActiveProfileStatsPageDefaults() {
        return profileService.getActiveProfileStatsPageDefaults();
    }

    @PostMapping("/active")
    public Profile setActiveProfile(@Valid @RequestBody SetActiveProfileRequest request) {
        return profileService.setActiveProfile(request.name());
    }

    @PostMapping("/active/show")
    public Profile updateActiveProfileSelectedShow(@Valid @RequestBody UpdateSelectedShowRequest request) {
        return profileService.updateActiveProfileSelectedShow(request.showEntry());
    }

    @PostMapping("/active/pages")
    public Profile addPageToActiveProfile(@Valid @RequestBody AddProfilePageRequest request) {
        if (request.statusCode() < 200 || request.statusCode() >= 300) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Page was not created in MSE, so it cannot be added to the active profile.");
        }
        return profileService.addPageToActiveProfile(
                new ProfilePage(request.templateName(), request.location(), request.slug())
        );
    }
}