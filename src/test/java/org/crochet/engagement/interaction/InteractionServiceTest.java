package org.crochet.engagement.interaction;

import org.crochet.blog.repository.BlogPostRepository;
import org.crochet.catalog.freepattern.FreePatternRepository;
import org.crochet.catalog.pattern.PatternRepository;
import org.crochet.catalog.product.ProductRepository;
import org.crochet.common.enums.TargetType;
import org.crochet.common.exception.ResourceNotFoundException;
import org.crochet.user.entity.User;
import org.crochet.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InteractionServiceTest {

    @Mock
    private LikeRepository likeRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private PatternRepository patternRepository;

    @Mock
    private BlogPostRepository blogPostRepository;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private FreePatternRepository freePatternRepository;

    @InjectMocks
    private InteractionService interactionService;

    @Test
    void increaseViewCount_incrementsPatternViewCount() {
        when(patternRepository.incrementViewCount("pat-1")).thenReturn(1);

        interactionService.increaseViewCount("pat-1", TargetType.PATTERN);

        verify(patternRepository).incrementViewCount("pat-1");
        verifyNoInteractions(blogPostRepository, productRepository, freePatternRepository);
    }

    @Test
    void increaseViewCount_incrementsBlogViewCount() {
        when(blogPostRepository.incrementViewCount("blog-1")).thenReturn(1);

        interactionService.increaseViewCount("blog-1", TargetType.BLOG);

        verify(blogPostRepository).incrementViewCount("blog-1");
        verifyNoInteractions(patternRepository, productRepository, freePatternRepository);
    }

    @Test
    void increaseViewCount_incrementsProductViewCount() {
        when(productRepository.incrementViewCount("prod-1")).thenReturn(1);

        interactionService.increaseViewCount("prod-1", TargetType.PRODUCT);

        verify(productRepository).incrementViewCount("prod-1");
        verifyNoInteractions(patternRepository, blogPostRepository, freePatternRepository);
    }

    @Test
    void increaseViewCount_incrementsFreePatternViewCount() {
        when(freePatternRepository.incrementViewCount("fp-1")).thenReturn(1);

        interactionService.increaseViewCount("fp-1", TargetType.FREE_PATTERN);

        verify(freePatternRepository).incrementViewCount("fp-1");
        verifyNoInteractions(patternRepository, blogPostRepository, productRepository);
    }

    @ParameterizedTest
    @EnumSource(TargetType.class)
    void increaseViewCount_throwsResourceNotFound_whenTargetNotFound(TargetType targetType) {
        stubIncrementViewCount(targetType, "missing-id", 0);

        assertThatThrownBy(() -> interactionService.increaseViewCount("missing-id", targetType))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining(targetType.name())
                .hasMessageContaining("missing-id");
    }

    @Test
    void toggleLike_throwsResourceNotFound_whenUserDoesNotExist() {
        when(userRepository.existsById("unknown-user")).thenReturn(false);

        assertThatThrownBy(() -> interactionService.toggleLike("unknown-user", "prod-1", TargetType.PRODUCT))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("User not found");

        verifyNoInteractions(likeRepository, patternRepository, blogPostRepository, productRepository, freePatternRepository);
    }

    @ParameterizedTest
    @EnumSource(TargetType.class)
    void toggleLike_addsLikeAndIncrementsCount_whenNotYetLiked(TargetType targetType) {
        var userRef = new User();
        userRef.setId("user-1");

        when(userRepository.existsById("user-1")).thenReturn(true);
        when(likeRepository.existsByUserIdAndTargetIdAndTargetType("user-1", "target-1", targetType))
                .thenReturn(false);
        when(userRepository.getReferenceById("user-1")).thenReturn(userRef);
        stubIncrementLikeCount(targetType, "target-1", 1);

        boolean liked = interactionService.toggleLike("user-1", "target-1", targetType);

        assertThat(liked).isTrue();
        var likeCaptor = ArgumentCaptor.forClass(Like.class);
        verify(likeRepository).save(likeCaptor.capture());
        assertThat(likeCaptor.getValue().getUser()).isSameAs(userRef);
        assertThat(likeCaptor.getValue().getTargetId()).isEqualTo("target-1");
        assertThat(likeCaptor.getValue().getTargetType()).isEqualTo(targetType);
        assertThat(likeCaptor.getValue().getCreatedDate()).isNotNull();
        verify(likeRepository, never()).deleteByUserIdAndTargetIdAndTargetType(any(), any(), any());
    }

    @ParameterizedTest
    @EnumSource(TargetType.class)
    void toggleLike_removesLikeAndDecrementsCount_whenAlreadyLiked(TargetType targetType) {
        when(userRepository.existsById("user-1")).thenReturn(true);
        when(likeRepository.existsByUserIdAndTargetIdAndTargetType("user-1", "target-1", targetType))
                .thenReturn(true);
        stubDecrementLikeCount(targetType, "target-1", 1);

        boolean liked = interactionService.toggleLike("user-1", "target-1", targetType);

        assertThat(liked).isFalse();
        verify(likeRepository).deleteByUserIdAndTargetIdAndTargetType("user-1", "target-1", targetType);
        verify(likeRepository, never()).save(any(Like.class));
    }

    @Test
    void toggleLike_throwsResourceNotFound_whenAddingLikeForMissingTarget() {
        var userRef = new User();
        userRef.setId("user-1");

        when(userRepository.existsById("user-1")).thenReturn(true);
        when(likeRepository.existsByUserIdAndTargetIdAndTargetType("user-1", "missing-id", TargetType.BLOG))
                .thenReturn(false);
        when(userRepository.getReferenceById("user-1")).thenReturn(userRef);
        when(blogPostRepository.incrementLikeCount("missing-id")).thenReturn(0);

        assertThatThrownBy(() -> interactionService.toggleLike("user-1", "missing-id", TargetType.BLOG))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("BLOG")
                .hasMessageContaining("missing-id");
    }

    @Test
    void toggleLike_throwsResourceNotFound_whenRemovingLikeForMissingTarget() {
        when(userRepository.existsById("user-1")).thenReturn(true);
        when(likeRepository.existsByUserIdAndTargetIdAndTargetType("user-1", "missing-id", TargetType.PATTERN))
                .thenReturn(true);
        when(patternRepository.decrementLikeCount("missing-id")).thenReturn(0);

        assertThatThrownBy(() -> interactionService.toggleLike("user-1", "missing-id", TargetType.PATTERN))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("PATTERN")
                .hasMessageContaining("missing-id");
    }

    private void stubIncrementViewCount(TargetType targetType, String targetId, int updated) {
        switch (targetType) {
            case PATTERN -> when(patternRepository.incrementViewCount(targetId)).thenReturn(updated);
            case BLOG -> when(blogPostRepository.incrementViewCount(targetId)).thenReturn(updated);
            case PRODUCT -> when(productRepository.incrementViewCount(targetId)).thenReturn(updated);
            case FREE_PATTERN -> when(freePatternRepository.incrementViewCount(targetId)).thenReturn(updated);
        }
    }

    private void stubIncrementLikeCount(TargetType targetType, String targetId, int updated) {
        switch (targetType) {
            case PATTERN -> when(patternRepository.incrementLikeCount(targetId)).thenReturn(updated);
            case BLOG -> when(blogPostRepository.incrementLikeCount(targetId)).thenReturn(updated);
            case PRODUCT -> when(productRepository.incrementLikeCount(targetId)).thenReturn(updated);
            case FREE_PATTERN -> when(freePatternRepository.incrementLikeCount(targetId)).thenReturn(updated);
        }
    }

    private void stubDecrementLikeCount(TargetType targetType, String targetId, int updated) {
        switch (targetType) {
            case PATTERN -> when(patternRepository.decrementLikeCount(targetId)).thenReturn(updated);
            case BLOG -> when(blogPostRepository.decrementLikeCount(targetId)).thenReturn(updated);
            case PRODUCT -> when(productRepository.decrementLikeCount(targetId)).thenReturn(updated);
            case FREE_PATTERN -> when(freePatternRepository.decrementLikeCount(targetId)).thenReturn(updated);
        }
    }
}
