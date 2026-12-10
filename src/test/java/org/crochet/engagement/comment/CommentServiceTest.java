package org.crochet.engagement.comment;

import org.crochet.blog.entity.BlogPost;
import org.crochet.blog.repository.BlogPostRepository;
import org.crochet.catalog.freepattern.FreePattern;
import org.crochet.catalog.freepattern.FreePatternRepository;
import org.crochet.catalog.product.Product;
import org.crochet.catalog.product.ProductRepository;
import org.crochet.common.exception.ResourceNotFoundException;
import org.crochet.common.exception.UnauthorizedException;
import org.crochet.engagement.notification.CommentCreatedEvent;
import org.crochet.media.service.UploadLifecycleService;
import org.crochet.user.entity.User;
import org.crochet.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CommentServiceTest {

    @Mock
    private CommentRepository commentRepo;

    @Mock
    private BlogPostRepository blogPostRepo;

    @Mock
    private ProductRepository productRepo;

    @Mock
    private FreePatternRepository freePatternRepo;

    @Mock
    private UserRepository userRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private UploadLifecycleService uploads;

    @InjectMocks
    private CommentService commentService;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createOrUpdate_throwsUnauthorizedWhenNoAuthenticatedUser() {
        var request = new CommentRequest();
        request.setBlogPostId("blog-1");
        request.setContent("Hello");

        assertThatThrownBy(() -> commentService.createOrUpdate(request))
                .isInstanceOf(UnauthorizedException.class);
        verifyNoInteractions(commentRepo, eventPublisher, uploads);
    }

    @Test
    void createOrUpdate_rejectsZeroTargets() {
        authenticate(user("u-1", "Alice"), "ROLE_USER");
        var request = new CommentRequest();
        request.setContent("Missing target");

        assertThatThrownBy(() -> commentService.createOrUpdate(request))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(commentRepo, eventPublisher, uploads);
    }

    @Test
    void createOrUpdate_rejectsMultipleTargets() {
        authenticate(user("u-1", "Alice"), "ROLE_USER");
        var request = new CommentRequest();
        request.setBlogPostId("blog-1");
        request.setProductId("prod-1");
        request.setContent("Too many targets");

        assertThatThrownBy(() -> commentService.createOrUpdate(request))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(commentRepo, eventPublisher, uploads);
    }

    @Test
    void createOrUpdate_createsBlogCommentWithMentionAndPublishesEvent() {
        var author = user("u-1", "Alice");
        var mentioned = user("u-2", "Bob");
        var blog = BlogPost.builder().id("blog-1").build();
        authenticate(author, "ROLE_USER");

        when(blogPostRepo.findById("blog-1")).thenReturn(Optional.of(blog));
        when(userRepository.findById("u-2")).thenReturn(Optional.of(mentioned));
        when(commentRepo.save(any(Comment.class))).thenAnswer(inv -> {
            Comment saved = inv.getArgument(0);
            saved.setId("c-1");
            return saved;
        });

        var request = new CommentRequest();
        request.setBlogPostId("blog-1");
        request.setContent("Nice post @Bob");
        request.setMentionedUserId("u-2");

        CommentResponse response = commentService.createOrUpdate(request);

        assertThat(response.getId()).isEqualTo("c-1");
        assertThat(response.getContent()).isEqualTo("Nice post @Bob");
        assertThat(response.getUserId()).isEqualTo("u-1");
        assertThat(response.getUsername()).isEqualTo("Alice");
        assertThat(response.getMentionedUserId()).isEqualTo("u-2");
        assertThat(response.getMentionedUsername()).isEqualTo("Bob");

        verify(uploads).attach(any(UploadLifecycleService.References.class));
        ArgumentCaptor<CommentCreatedEvent> eventCaptor = ArgumentCaptor.forClass(CommentCreatedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().getComment().getBlogPost()).isSameAs(blog);
        assertThat(eventCaptor.getValue().getComment().getId()).isEqualTo("c-1");
    }

    @Test
    void createOrUpdate_createsProductCommentAndFlattensNestedReplyParent() {
        var author = user("u-1", "Alice");
        var product = Product.builder().id("prod-1").build();
        var rootParent = Comment.builder().id("c-root").user(author).build();
        var childReply = Comment.builder().id("c-reply").parent(rootParent).user(author).build();
        authenticate(author, "ROLE_USER");

        when(commentRepo.findById("c-reply")).thenReturn(Optional.of(childReply));
        when(productRepo.findById("prod-1")).thenReturn(Optional.of(product));
        when(commentRepo.save(any(Comment.class))).thenAnswer(inv -> {
            Comment saved = inv.getArgument(0);
            saved.setId("c-new");
            return saved;
        });

        var request = new CommentRequest();
        request.setProductId("prod-1");
        request.setParentId("c-reply");
        request.setContent("Reply to reply");

        CommentResponse response = commentService.createOrUpdate(request);

        assertThat(response.getParentId()).isEqualTo("c-root");
        ArgumentCaptor<Comment> savedCaptor = ArgumentCaptor.forClass(Comment.class);
        verify(commentRepo).save(savedCaptor.capture());
        assertThat(savedCaptor.getValue().getProduct()).isSameAs(product);
        assertThat(savedCaptor.getValue().getParent()).isSameAs(rootParent);
    }

    @Test
    void createOrUpdate_createsFreePatternComment() {
        var author = user("u-1", "Alice");
        var freePattern = FreePattern.builder().id("fp-1").build();
        authenticate(author, "ROLE_USER");

        when(freePatternRepo.findById("fp-1")).thenReturn(Optional.of(freePattern));
        when(commentRepo.save(any(Comment.class))).thenAnswer(inv -> {
            Comment saved = inv.getArgument(0);
            saved.setId("c-fp");
            return saved;
        });

        var request = new CommentRequest();
        request.setFreePatternId("fp-1");
        request.setContent("Lovely pattern");

        CommentResponse response = commentService.createOrUpdate(request);

        assertThat(response.getId()).isEqualTo("c-fp");
        ArgumentCaptor<Comment> savedCaptor = ArgumentCaptor.forClass(Comment.class);
        verify(commentRepo).save(savedCaptor.capture());
        assertThat(savedCaptor.getValue().getFreePattern()).isSameAs(freePattern);
    }

    @Test
    void getRootCommentsByBlogPost_populatesReplyCountAndMentionedUser() {
        var author = user("u-1", "Alice");
        var mentioned = user("u-2", "Bob");
        var c1 = Comment.builder()
                .id("c-1")
                .content("Root 1")
                .user(author)
                .mentionedUserId("u-2")
                .createdDate(LocalDateTime.now())
                .build();
        var c2 = Comment.builder()
                .id("c-2")
                .content("Root 2")
                .user(author)
                .createdDate(LocalDateTime.now())
                .build();
        var page = new PageImpl<>(List.of(c1, c2), PageRequest.of(0, 10), 2);

        when(blogPostRepo.findById("blog-1")).thenReturn(Optional.of(BlogPost.builder().id("blog-1").build()));
        when(commentRepo.findByBlogPostIdAndParentIsNullOrderByCreatedDateDesc("blog-1", PageRequest.of(0, 10)))
                .thenReturn(page);
        when(commentRepo.countByParentId("c-1")).thenReturn(3L);
        when(commentRepo.countByParentId("c-2")).thenReturn(0L);
        when(userRepository.findAllById(Set.of("u-2"))).thenReturn(List.of(mentioned));

        var result = commentService.getRootCommentsByBlogPost("blog-1", 0, 10);

        assertThat(result.getPageNo()).isZero();
        assertThat(result.getPageSize()).isEqualTo(10);
        assertThat(result.getTotalElements()).isEqualTo(2);
        assertThat(result.getContents()).hasSize(2);
        assertThat(result.getContents().get(0).getReplyCount()).isEqualTo(3L);
        assertThat(result.getContents().get(0).getMentionedUsername()).isEqualTo("Bob");
        assertThat(result.getContents().get(1).getReplyCount()).isZero();
        assertThat(result.getContents().get(1).getMentionedUsername()).isNull();
    }

    @Test
    void getCommentsByProduct_returnsFlatPageWithMentionedUserAndNoReplyCounts() {
        var author = user("u-1", "Alice");
        var mentioned = user("u-2", "Bob");
        var c1 = Comment.builder()
                .id("c-1")
                .content("Flat comment")
                .user(author)
                .mentionedUserId("u-2")
                .build();
        var page = new PageImpl<>(List.of(c1), PageRequest.of(1, 5), 6);

        when(productRepo.findById("prod-1")).thenReturn(Optional.of(Product.builder().id("prod-1").build()));
        when(commentRepo.findByProductIdOrderByCreatedDateDesc("prod-1", PageRequest.of(1, 5)))
                .thenReturn(page);
        when(userRepository.findAllById(Set.of("u-2"))).thenReturn(List.of(mentioned));

        var result = commentService.getCommentsByProduct("prod-1", 1, 5);

        assertThat(result.getPageNo()).isEqualTo(1);
        assertThat(result.getPageSize()).isEqualTo(5);
        assertThat(result.getTotalElements()).isEqualTo(6);
        assertThat(result.getContents()).singleElement().satisfies(item -> {
            assertThat(item.getId()).isEqualTo("c-1");
            assertThat(item.getMentionedUsername()).isEqualTo("Bob");
        });
        verify(commentRepo, never()).countByParentId(any());
    }

    @Test
    void getRootCommentsByFreePattern_throwsWhenFreePatternMissing() {
        when(freePatternRepo.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> commentService.getRootCommentsByFreePattern("missing", 0, 10))
                .isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(commentRepo);
    }

    @Test
    void getRepliesByCommentId_returnsEnrichedReplies() {
        var author = user("u-1", "Alice");
        var mentioned = user("u-2", "Bob");
        var parent = Comment.builder().id("c-root").user(author).build();
        var reply = Comment.builder()
                .id("c-reply-1")
                .parent(parent)
                .user(author)
                .content("Thanks @Bob")
                .mentionedUserId("u-2")
                .build();

        when(commentRepo.findById("c-root")).thenReturn(Optional.of(parent));
        when(commentRepo.findByParentIdOrderByCreatedDateAsc("c-root")).thenReturn(List.of(reply));
        when(userRepository.findAllById(Set.of("u-2"))).thenReturn(List.of(mentioned));

        List<CommentResponse> replies = commentService.getRepliesByCommentId("c-root");

        assertThat(replies).singleElement().satisfies(r -> {
            assertThat(r.getId()).isEqualTo("c-reply-1");
            assertThat(r.getParentId()).isEqualTo("c-root");
            assertThat(r.getMentionedUsername()).isEqualTo("Bob");
        });
    }

    @Test
    void deleteComment_ownerDeletesRootCommentAndItsReplies() {
        var owner = user("u-1", "Alice");
        authenticate(owner, "ROLE_USER");
        var root = Comment.builder().id("c-root").user(owner).build();
        var reply = Comment.builder().id("c-reply").parent(root).user(owner).build();

        when(commentRepo.findById("c-root")).thenReturn(Optional.of(root));
        when(commentRepo.findByParentIdOrderByCreatedDateAsc("c-root")).thenReturn(List.of(reply));

        commentService.deleteComment("c-root");

        verify(commentRepo).deleteAll(List.of(reply));
        verify(commentRepo).delete(root);
    }

    @Test
    void deleteComment_adminCanDeleteAnotherUsersReply() {
        var owner = user("u-1", "Alice");
        var admin = user("admin-1", "Admin");
        authenticate(admin, "ROLE_ADMIN");
        var parent = Comment.builder().id("c-root").user(owner).build();
        var reply = Comment.builder().id("c-reply").parent(parent).user(owner).build();

        when(commentRepo.findById("c-reply")).thenReturn(Optional.of(reply));

        commentService.deleteComment("c-reply");

        verify(commentRepo, never()).findByParentIdOrderByCreatedDateAsc(any());
        verify(commentRepo).delete(reply);
    }

    @Test
    void deleteComment_throwsWhenNonOwnerNonAdmin() {
        var owner = user("u-1", "Alice");
        var other = user("u-2", "Bob");
        authenticate(other, "ROLE_USER");
        var root = Comment.builder().id("c-root").user(owner).build();

        when(commentRepo.findById("c-root")).thenReturn(Optional.of(root));

        assertThatThrownBy(() -> commentService.deleteComment("c-root"))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(commentRepo, never()).delete(any());
    }

    @Test
    void countMethods_delegateToRepository() {
        when(commentRepo.countByBlogPostIdAndParentIsNull("b1")).thenReturn(1L);
        when(commentRepo.countByBlogPostId("b1")).thenReturn(2L);
        when(commentRepo.countByProductIdAndParentIsNull("p1")).thenReturn(3L);
        when(commentRepo.countByProductId("p1")).thenReturn(4L);
        when(commentRepo.countByFreePatternIdAndParentIsNull("f1")).thenReturn(5L);
        when(commentRepo.countByFreePatternId("f1")).thenReturn(6L);

        assertThat(commentService.countRootCommentsByBlogPost("b1")).isEqualTo(1L);
        assertThat(commentService.countCommentsByBlogPost("b1")).isEqualTo(2L);
        assertThat(commentService.countRootCommentsByProduct("p1")).isEqualTo(3L);
        assertThat(commentService.countCommentsByProduct("p1")).isEqualTo(4L);
        assertThat(commentService.countRootCommentsByFreePattern("f1")).isEqualTo(5L);
        assertThat(commentService.countCommentsByFreePattern("f1")).isEqualTo(6L);
    }

    private static User user(String id, String name) {
        return User.builder().id(id).name(name).imageUrl("https://cdn/" + id + ".png").build();
    }

    private static void authenticate(User user, String role) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        user, null, List.of(new SimpleGrantedAuthority(role))));
    }
}
