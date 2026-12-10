package org.crochet.user.service.impl;

import lombok.RequiredArgsConstructor;
import org.crochet.common.enums.ResultCode;
import org.crochet.common.exception.ResourceNotFoundException;
import org.crochet.user.entity.UserProfile;
import org.crochet.user.dto.UserProfileRequest;
import org.crochet.engagement.comment.CommentResponse;
import org.crochet.user.dto.UserProfileResponse;
import org.crochet.catalog.collection.CollectionRepository;
import org.crochet.engagement.comment.CommentRepository;
import org.crochet.user.repository.UserProfileRepository;
import org.crochet.user.repository.UserRepository;
import org.crochet.user.mapper.UserProfileMapper;
import org.crochet.user.service.UserProfileService;
import org.crochet.media.service.UploadLifecycleService;
import org.crochet.security.SecurityUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import org.crochet.auth.dto.ChangePasswordRequest;
import org.crochet.common.exception.BadRequestException;
import org.springframework.security.crypto.password.PasswordEncoder;

@RequiredArgsConstructor
@Service
public class UserProfileServiceImpl implements UserProfileService {

    private final CollectionRepository collectionRepository;
    private final CommentRepository commentRepo;
    private final UserProfileRepository userProfileRepository;
    private final UserRepository userRepo;
    private final PasswordEncoder passwordEncoder;
    private final UploadLifecycleService uploads;

    /**
     * Load user profile
     *
     * @return UserProfileResponse
     */
    @Override
    public UserProfileResponse loadUserProfile(String userId) {
        var user = userRepo.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException(ResultCode.MSG_USER_NOT_FOUND.message(),
                        ResultCode.MSG_USER_NOT_FOUND.code()));

        // Get collections by user id
        var collections = collectionRepository.getAllByUserId(user.getId());

        // Get recent comments by user id
        List<CommentResponse> recentComments = commentRepo.getRecentCommentsByUserId(user.getId());

        // Get user profile
        var userProfile = user.getUserProfile();
        if (userProfile == null) {
            userProfile = new UserProfile();
        }

        var response = UserProfileMapper.INSTANCE.toResponse(user, userProfile);
        response.setCollections(collections);
        response.setRecentComments(recentComments);
        return response;
    }

    /**
     * Update user profile
     *
     * @param request UserProfileRequest
     * @return UserProfileResponse
     */
    @Transactional
    @Override
    public UserProfileResponse updateUserProfile(UserProfileRequest request) {
        var user = SecurityUtils.getCurrentUser();
        if (user == null) {
            throw new ResourceNotFoundException(ResultCode.MSG_USER_NOT_FOUND.message(),
                    ResultCode.MSG_USER_NOT_FOUND.code());
        }

        var userProfile = user.getUserProfile();
        if (userProfile == null) {
            userProfile = new UserProfile();
        }

        UserProfileMapper.INSTANCE.updateUserProfile(request, userProfile);
        UserProfileMapper.INSTANCE.updateUserInfo(request, user);
        uploads.attach(new UploadLifecycleService.References()
                .urls(user.getImageUrl(), userProfile.getBackgroundImageUrl()));
        user = userRepo.save(user);

        userProfile.setUser(user);
        userProfile = userProfileRepository.save(userProfile);

        return UserProfileMapper.INSTANCE.toResponse(user, userProfile);
    }

    /**
     * Change user password
     *
     * @param request ChangePasswordRequest
     */
    @Transactional
    @Override
    public void changePassword(ChangePasswordRequest request) {
        var user = SecurityUtils.getCurrentUser();
        if (user == null) {
            throw new ResourceNotFoundException(ResultCode.MSG_USER_NOT_FOUND.message(),
                    ResultCode.MSG_USER_NOT_FOUND.code());
        }

        var dbUser = userRepo.findById(user.getId())
                .orElseThrow(() -> new ResourceNotFoundException(ResultCode.MSG_USER_NOT_FOUND.message(),
                        ResultCode.MSG_USER_NOT_FOUND.code()));

        if (!passwordEncoder.matches(request.getOldPassword(), dbUser.getPassword())) {
            throw new BadRequestException(
                    ResultCode.MSG_INCORRECT_PASSWORD.message(),
                    ResultCode.MSG_INCORRECT_PASSWORD.code());
        }

        dbUser.setPassword(passwordEncoder.encode(request.getNewPassword()));
        userRepo.save(dbUser);
    }
}
