package org.crochet.user.service;

import org.crochet.auth.dto.ChangePasswordRequest;
import org.crochet.user.dto.UserProfileRequest;
import org.crochet.user.dto.UserProfileResponse;

public interface UserProfileService {
    UserProfileResponse loadUserProfile(String userId);

    UserProfileResponse updateUserProfile(UserProfileRequest request);

    void changePassword(ChangePasswordRequest request);
}
