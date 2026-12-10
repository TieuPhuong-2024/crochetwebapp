package org.crochet.catalog.freepattern;

import org.crochet.catalog.collection.CollectionFreePatternRepository;
import org.crochet.common.enums.TargetType;
import org.crochet.common.exception.ResourceNotFoundException;
import org.crochet.content.setting.Setting;
import org.crochet.content.setting.SettingUtil;
import org.crochet.engagement.comment.CommentRepository;
import org.crochet.engagement.interaction.LikeRepository;
import org.crochet.user.entity.User;
import org.crochet.user.enums.RoleType;
import org.crochet.user.service.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FreePatternQueryServiceTest {
    @Mock private FreePatternRepository freePatternRepository;
    @Mock private FreePatternRepositoryCustom freePatternRepositoryCustom;
    @Mock private SettingUtil settingUtil;
    @Mock private UserService userService;
    @Mock private CommentRepository commentRepository;
    @Mock private CollectionFreePatternRepository collectionFreePatternRepository;
    @Mock private LikeRepository likeRepository;

    @InjectMocks private FreePatternQueryService queryService;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void findById_returnsEntity_whenPresent() {
        var entity = new FreePattern();
        entity.setId("fp-1");
        when(freePatternRepository.findById("fp-1")).thenReturn(Optional.of(entity));

        assertThat(queryService.findById("fp-1")).isSameAs(entity);
    }

    @Test
    void findById_throwsResourceNotFound_whenMissing() {
        when(freePatternRepository.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> queryService.findById("missing"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void getDetail_enrichesAuthorCommentsAndUserFlags_whenAuthenticated() {
        authenticateAs("viewer-1", RoleType.USER);
        var entity = new FreePattern();
        entity.setId("fp-1");
        entity.setName("Crochet Bunny");
        entity.setCreatedBy("author-1");

        var author = new User();
        author.setId("author-1");
        author.setName("Tieu Phuong");
        author.setImageUrl("https://cdn.test/avatar.jpg");

        when(freePatternRepository.findFrepById("fp-1")).thenReturn(Optional.of(entity));
        when(commentRepository.countByFreePatternId("fp-1")).thenReturn(7L);
        when(likeRepository.existsByUserIdAndTargetIdAndTargetType("viewer-1", "fp-1", TargetType.FREE_PATTERN))
                .thenReturn(true);
        when(collectionFreePatternRepository.existsByFreePatternAndUserOptimized("fp-1", "viewer-1"))
                .thenReturn(true);
        when(userService.getById("author-1")).thenReturn(author);

        var detail = queryService.getDetail("fp-1");

        assertThat(detail.getId()).isEqualTo("fp-1");
        assertThat(detail.getName()).isEqualTo("Crochet Bunny");
        assertThat(detail.getCommentCount()).isEqualTo(7L);
        assertThat(detail.getIsLiked()).isTrue();
        assertThat(detail.getInCollection()).isTrue();
        assertThat(detail.getUserId()).isEqualTo("author-1");
        assertThat(detail.getUsername()).isEqualTo("Tieu Phuong");
        assertThat(detail.getUserAvatar()).isEqualTo("https://cdn.test/avatar.jpg");
    }

    @Test
    void getDetail_setsFalseFlags_whenAnonymous() {
        var entity = new FreePattern();
        entity.setId("fp-1");
        entity.setCreatedBy("author-1");

        when(freePatternRepository.findFrepById("fp-1")).thenReturn(Optional.of(entity));
        when(commentRepository.countByFreePatternId("fp-1")).thenReturn(2L);
        when(userService.getById("author-1")).thenReturn(null);

        var detail = queryService.getDetail("fp-1");

        assertThat(detail.getCommentCount()).isEqualTo(2L);
        assertThat(detail.getIsLiked()).isFalse();
        assertThat(detail.getInCollection()).isFalse();
        verify(likeRepository, never()).existsByUserIdAndTargetIdAndTargetType(any(), any(), any());
        verify(collectionFreePatternRepository, never()).existsByFreePatternAndUserOptimized(any(), any());
    }

    @Test
    void getAllFreePatterns_noFilter_enrichesStatusForAuthenticatedUser() {
        authenticateAs("user-1", RoleType.USER);
        var item1 = FreePatternResponse.builder().id("fp-1").name("One").build();
        var item2 = FreePatternResponse.builder().id("fp-2").name("Two").build();

        when(freePatternRepository.countAllFreePatterns()).thenReturn(5L);
        when(freePatternRepository.getFrepWithPageable(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(item1, item2)));
        when(collectionFreePatternRepository.existFreePatternsInCollection(Set.of("fp-1", "fp-2"), "user-1"))
                .thenReturn(List.of(
                        new Object[]{"fp-1", Boolean.TRUE},
                        new Object[]{"fp-2", Boolean.FALSE}
                ));
        when(likeRepository.findLikedTargetIds("user-1", TargetType.FREE_PATTERN, Set.of("fp-1", "fp-2")))
                .thenReturn(List.of("fp-2"));

        var result = queryService.getAllFreePatterns(0, 2, "createdDate", "DESC", null, null);

        assertThat(result.getContents()).hasSize(2);
        assertThat(result.getTotalElements()).isEqualTo(5L);
        assertThat(result.getTotalPages()).isEqualTo(3);
        assertThat(result.isLast()).isFalse();
        assertThat(item1.getInCollection()).isTrue();
        assertThat(item1.getIsLiked()).isFalse();
        assertThat(item2.getInCollection()).isFalse();
        assertThat(item2.getIsLiked()).isTrue();
    }

    @Test
    void getAllFreePatterns_fallsBackToFalseFlags_whenEnrichmentFails() {
        authenticateAs("user-1", RoleType.USER);
        var item = FreePatternResponse.builder().id("fp-1").build();

        when(freePatternRepository.countAllFreePatterns()).thenReturn(1L);
        when(freePatternRepository.getFrepWithPageable(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(item)));
        when(collectionFreePatternRepository.existFreePatternsInCollection(Set.of("fp-1"), "user-1"))
                .thenThrow(new RuntimeException("DB timeout"));

        var result = queryService.getAllFreePatterns(0, 10, "createdDate", "DESC", null, null);

        assertThat(result.getContents()).hasSize(1);
        assertThat(item.getInCollection()).isFalse();
        assertThat(item.getIsLiked()).isFalse();
        assertThat(result.isLast()).isTrue();
    }

    @Test
    void getLimitedFreePatterns_returnsEmptyList_whenSettingsMissing() {
        when(settingUtil.getSettingsMap()).thenReturn(Collections.emptyMap());

        var result = queryService.getLimitedFreePatterns();

        assertThat(result).isEmpty();
        verify(freePatternRepository, never()).findLimitedNumFreePattern(any());
    }

    @Test
    void getLimitedFreePatterns_usesConfiguredSettings_andSetsAnonymousFlags() {
        var item = FreePatternResponse.builder().id("fp-1").build();
        when(settingUtil.getSettingsMap()).thenReturn(Map.of(
                "homepage.fp.direction", new Setting("homepage.fp.direction", "asc"),
                "homepage.fp.orderBy", new Setting("homepage.fp.orderBy", "name"),
                "homepage.fp.limit", new Setting("homepage.fp.limit", "6")
        ));
        when(freePatternRepository.findLimitedNumFreePattern(any(Pageable.class)))
                .thenReturn(List.of(item));

        var result = queryService.getLimitedFreePatterns();

        assertThat(result).containsExactly(item);
        assertThat(item.getInCollection()).isFalse();
        assertThat(item.getIsLiked()).isFalse();
    }

    @Test
    void getFreePatternIds_delegatesWithPageable() {
        when(freePatternRepository.getFreePatternIds(PageRequest.of(1, 20)))
                .thenReturn(List.of("fp-1", "fp-2"));

        assertThat(queryService.getFreePatternIds(1, 20)).containsExactly("fp-1", "fp-2");
    }

    @Test
    void existByFreePatternAndUser_handlesNullAndPresentUser() {
        assertThat(queryService.existByFreePatternAndUser("fp-1", null)).isFalse();
        verify(collectionFreePatternRepository, never()).existsByFreePatternAndUserOptimized(any(), any());

        var user = new User();
        user.setId("user-1");
        when(collectionFreePatternRepository.existsByFreePatternAndUserOptimized("fp-1", "user-1"))
                .thenReturn(true);

        assertThat(queryService.existByFreePatternAndUser("fp-1", user)).isTrue();
    }

    @Test
    void existLikeByFreePatternAndUser_handlesNullAndPresentUser() {
        assertThat(queryService.existLikeByFreePatternAndUser("fp-1", null)).isFalse();
        verify(likeRepository, never()).existsByUserIdAndTargetIdAndTargetType(any(), any(), any());

        var user = new User();
        user.setId("user-1");
        when(likeRepository.existsByUserIdAndTargetIdAndTargetType("user-1", "fp-1", TargetType.FREE_PATTERN))
                .thenReturn(true);

        assertThat(queryService.existLikeByFreePatternAndUser("fp-1", user)).isTrue();
    }

    @Test
    void getLikedFreePatterns_returnsPaginatedResults() {
        var item = FreePatternResponse.builder().id("fp-1").build();
        when(freePatternRepository.countLikedFreePatterns("user-1")).thenReturn(1L);
        when(freePatternRepository.getLikedFreePatterns(eq("user-1"), any(Pageable.class)))
                .thenReturn(List.of(item));

        var result = queryService.getLikedFreePatterns("user-1", 0, 10, "createdDate", "DESC");

        assertThat(result.getContents()).containsExactly(item);
        assertThat(result.getTotalElements()).isEqualTo(1L);
        assertThat(result.getTotalPages()).isEqualTo(1);
        assertThat(result.isLast()).isTrue();
        assertThat(item.getInCollection()).isFalse();
        assertThat(item.getIsLiked()).isFalse();
    }

    private void authenticateAs(String userId, RoleType role) {
        var user = new User();
        user.setId(userId);
        user.setRole(role);
        var auth = new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }
}
