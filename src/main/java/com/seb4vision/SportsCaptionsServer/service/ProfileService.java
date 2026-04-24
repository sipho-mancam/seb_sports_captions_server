package com.seb4vision.SportsCaptionsServer.service;

import com.seb4vision.SportsCaptionsServer.dto.CreateProfileRequest;
import com.seb4vision.SportsCaptionsServer.model.Profile;

import java.util.List;

public interface ProfileService {

    Profile createProfile(CreateProfileRequest request);

    List<Profile> getProfiles();

    Profile setActiveProfile(String profileName);

    Profile getActiveProfile();
}