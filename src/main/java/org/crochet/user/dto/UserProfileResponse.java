package org.crochet.user.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.crochet.common.constant.AppConstant;
import org.crochet.auth.enums.AuthProvider;
import org.crochet.user.enums.RoleType;

import java.time.LocalDate;
import java.util.List;
import org.crochet.catalog.collection.CollectionResponse;
import org.crochet.engagement.comment.CommentResponse;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class UserProfileResponse {
    private String id;
    private String name;
    private String email;
    private String imageUrl;
    private AuthProvider provider;
    private Boolean emailVerified;
    private RoleType role;
    
    // Profile info
    private String phone;
    @JsonFormat(pattern = AppConstant.DATE_NOT_TIME_PATTERN)
    private LocalDate birthDate;
    private String gender;
    private String backgroundImageUrl;
    
    // Collections
    private List<CollectionResponse> collections;
    
    // Recent activities
    private List<CommentResponse> recentComments;
}
