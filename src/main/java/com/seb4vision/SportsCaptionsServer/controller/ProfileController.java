package com.seb4vision.SportsCaptionsServer.controller;

import com.seb4vision.SportsCaptionsServer.dto.CreateProfileRequest;
import com.seb4vision.SportsCaptionsServer.dto.SetActiveProfileRequest;
import com.seb4vision.SportsCaptionsServer.model.Profile;
import com.seb4vision.SportsCaptionsServer.service.ProfileService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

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

    @PostMapping("/active")
    public Profile setActiveProfile(@Valid @RequestBody SetActiveProfileRequest request) {
        return profileService.setActiveProfile(request.name());
    }
}