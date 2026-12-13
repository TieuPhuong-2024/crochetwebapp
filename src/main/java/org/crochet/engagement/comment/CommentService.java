package org.crochet.engagement.comment;

import lombok.RequiredArgsConstructor;
import org.crochet.blog.entity.BlogPost;
import org.crochet.blog.repository.BlogPostRepository;
import org.crochet.catalog.freepattern.FreePattern;
import org.crochet.catalog.freepattern.FreePatternRepository;
import org.crochet.catalog.product.Product;
import org.crochet.catalog.product.ProductRepository;
import org.crochet.common.dto.PaginationResponse;
import org.crochet.common.enums.ResultCode;
import org.crochet.common.exception.ResourceNotFoundException;
import org.crochet.common.exception.UnauthorizedException;
import org.crochet.engagement.notification.CommentCreatedEvent;
import org.crochet.media.service.UploadLifecycleService;
import org.crochet.security.SecurityUtils;
import org.crochet.user.entity.User;
import org.crochet.user.repository.UserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CommentService {
    private static final String SINGLE_TARGET_ERROR =
            "Phải chỉ định chính xác một trong ba loại ID: blogPostId, productId hoặc freePatternId";

    private final CommentRepository commentRepo;
    private final BlogPostRepository blogPostRepo;
    private final ProductRepository productRepo;
    private final FreePatternRepository freePatternRepo;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final UploadLifecycleService uploads;

    @Transactional
    public CommentResponse createOrUpdate(CommentRequest request) {
        User user = SecurityUtils.getCurrentUser();
        if (user == null) {
            throw new UnauthorizedException(
                    ResultCode.MSG_USER_LOGIN_REQUIRED.message(),
                    ResultCode.MSG_USER_LOGIN_REQUIRED.code());
        }

        Comment parent = resolveParent(request.getParentId());
        CommentTarget target = resolveTarget(request);

        Comment comment;
        if (!StringUtils.hasText(request.getId())) {
            comment = Comment.builder()
                    .blogPost(target.blogPost())
                    .product(target.product())
                    .freePattern(target.freePattern())
                    .user(user)
                    .parent(parent)
                    .build();
        } else {
            comment = commentRepo.findById(request.getId())
                    .orElseThrow(() -> notFound(ResultCode.MSG_COMMENT_NOT_FOUND));
        }

        comment.setContent(request.getContent());
        comment.setCreatedDate(LocalDateTime.now());

        User mentionedUser = null;
        if (StringUtils.hasText(request.getMentionedUserId())) {
            mentionedUser = userRepository.findById(request.getMentionedUserId())
                    .orElseThrow(() -> notFound(ResultCode.MSG_USER_NOT_FOUND));
            comment.setMentionedUserId(request.getMentionedUserId());
        }

        uploads.attach(new UploadLifecycleService.References().content(comment.getContent()));
        comment = commentRepo.save(comment);
        eventPublisher.publishEvent(new CommentCreatedEvent(comment));

        CommentResponse response = CommentMapper.INSTANCE.toResponse(comment);
        if (mentionedUser != null) {
            response.setMentionedUsername(mentionedUser.getName());
        } else {
            enrichMentionedUser(comment, response);
        }
        return response;
    }

    @Transactional(readOnly = true)
    public PaginationResponse<CommentResponse> getRootCommentsByBlogPost(String blogPostId, int pageNo, int pageSize) {
        return getPaginatedComments(
                () -> requireExists(blogPostRepo.findById(blogPostId), ResultCode.MSG_BLOG_NOT_FOUND),
                pageable -> commentRepo.findByBlogPostIdAndParentIsNullOrderByCreatedDateDesc(blogPostId, pageable),
                pageNo, pageSize, true);
    }

    @Transactional(readOnly = true)
    public PaginationResponse<CommentResponse> getCommentsByBlogPost(String blogPostId, int pageNo, int pageSize) {
        return getPaginatedComments(
                () -> requireExists(blogPostRepo.findById(blogPostId), ResultCode.MSG_BLOG_NOT_FOUND),
                pageable -> commentRepo.findByBlogPostIdOrderByCreatedDateDesc(blogPostId, pageable),
                pageNo, pageSize, false);
    }

    @Transactional(readOnly = true)
    public PaginationResponse<CommentResponse> getRootCommentsByProduct(String productId, int pageNo, int pageSize) {
        return getPaginatedComments(
                () -> requireExists(productRepo.findById(productId), ResultCode.MSG_PRODUCT_NOT_FOUND),
                pageable -> commentRepo.findByProductIdAndParentIsNullOrderByCreatedDateDesc(productId, pageable),
                pageNo, pageSize, true);
    }

    @Transactional(readOnly = true)
    public PaginationResponse<CommentResponse> getCommentsByProduct(String productId, int pageNo, int pageSize) {
        return getPaginatedComments(
                () -> requireExists(productRepo.findById(productId), ResultCode.MSG_PRODUCT_NOT_FOUND),
                pageable -> commentRepo.findByProductIdOrderByCreatedDateDesc(productId, pageable),
                pageNo, pageSize, false);
    }

    @Transactional(readOnly = true)
    public PaginationResponse<CommentResponse> getRootCommentsByFreePattern(String freePatternId, int pageNo, int pageSize) {
        return getPaginatedComments(
                () -> requireExists(freePatternRepo.findById(freePatternId), ResultCode.MSG_FREE_PATTERN_NOT_FOUND),
                pageable -> commentRepo.findByFreePatternIdAndParentIsNullOrderByCreatedDateDesc(freePatternId, pageable),
                pageNo, pageSize, true);
    }

    @Transactional(readOnly = true)
    public PaginationResponse<CommentResponse> getCommentsByFreePattern(String freePatternId, int pageNo, int pageSize) {
        return getPaginatedComments(
                () -> requireExists(freePatternRepo.findById(freePatternId), ResultCode.MSG_FREE_PATTERN_NOT_FOUND),
                pageable -> commentRepo.findByFreePatternIdOrderByCreatedDateDesc(freePatternId, pageable),
                pageNo, pageSize, false);
    }

    @Transactional(readOnly = true)
    public List<CommentResponse> getRepliesByCommentId(String commentId) {
        requireExists(commentRepo.findById(commentId), ResultCode.MSG_COMMENT_NOT_FOUND);
        List<Comment> replies = commentRepo.findByParentIdOrderByCreatedDateAsc(commentId);
        return mapAndEnrichComments(replies, false);
    }

    @Transactional
    public void deleteComment(String commentId) {
        User currentUser = SecurityUtils.getCurrentUser();
        Comment comment = commentRepo.findById(commentId)
                .orElseThrow(() -> notFound(ResultCode.MSG_COMMENT_NOT_FOUND));

        if (currentUser == null || (!Objects.equals(currentUser.getId(), comment.getUser().getId())
                && !SecurityUtils.hasRole("ROLE_ADMIN"))) {
            throw notFound(ResultCode.MSG_FORBIDDEN);
        }

        if (comment.getParent() == null) {
            List<Comment> replies = commentRepo.findByParentIdOrderByCreatedDateAsc(commentId);
            commentRepo.deleteAll(replies);
        }

        commentRepo.delete(comment);
    }

    public long countRootCommentsByBlogPost(String blogPostId) {
        return commentRepo.countByBlogPostIdAndParentIsNull(blogPostId);
    }

    public long countCommentsByBlogPost(String blogPostId) {
        return commentRepo.countByBlogPostId(blogPostId);
    }

    public long countRootCommentsByProduct(String productId) {
        return commentRepo.countByProductIdAndParentIsNull(productId);
    }

    public long countCommentsByProduct(String productId) {
        return commentRepo.countByProductId(productId);
    }

    public long countRootCommentsByFreePattern(String freePatternId) {
        return commentRepo.countByFreePatternIdAndParentIsNull(freePatternId);
    }

    public long countCommentsByFreePattern(String freePatternId) {
        return commentRepo.countByFreePatternId(freePatternId);
    }

    private Comment resolveParent(String parentId) {
        if (!StringUtils.hasText(parentId)) {
            return null;
        }
        Comment parent = commentRepo.findById(parentId)
                .orElseThrow(() -> notFound(ResultCode.MSG_COMMENT_NOT_FOUND));
        return parent.getParent() != null ? parent.getParent() : parent;
    }

    private CommentTarget resolveTarget(CommentRequest request) {
        boolean hasBlog = StringUtils.hasText(request.getBlogPostId());
        boolean hasProduct = StringUtils.hasText(request.getProductId());
        boolean hasFreePattern = StringUtils.hasText(request.getFreePatternId());

        int idCount = (hasBlog ? 1 : 0) + (hasProduct ? 1 : 0) + (hasFreePattern ? 1 : 0);
        if (idCount != 1) {
            throw new IllegalArgumentException(SINGLE_TARGET_ERROR);
        }

        if (hasBlog) {
            BlogPost blog = blogPostRepo.findById(request.getBlogPostId())
                    .orElseThrow(() -> notFound(ResultCode.MSG_BLOG_NOT_FOUND));
            return new CommentTarget(blog, null, null);
        }
        if (hasProduct) {
            Product product = productRepo.findById(request.getProductId())
                    .orElseThrow(() -> notFound(ResultCode.MSG_PRODUCT_NOT_FOUND));
            return new CommentTarget(null, product, null);
        }
        FreePattern freePattern = freePatternRepo.findById(request.getFreePatternId())
                .orElseThrow(() -> notFound(ResultCode.MSG_FREE_PATTERN_NOT_FOUND));
        return new CommentTarget(null, null, freePattern);
    }

    private PaginationResponse<CommentResponse> getPaginatedComments(
            Runnable targetExistenceCheck,
            Function<Pageable, Page<Comment>> pageFetcher,
            int pageNo,
            int pageSize,
            boolean includeReplyCount) {
        targetExistenceCheck.run();
        Pageable pageable = PageRequest.of(pageNo, pageSize);
        Page<Comment> commentPage = pageFetcher.apply(pageable);
        List<CommentResponse> contents = mapAndEnrichComments(commentPage.getContent(), includeReplyCount);

        return PaginationResponse.<CommentResponse>builder()
                .contents(contents)
                .pageNo(pageNo)
                .pageSize(pageSize)
                .totalElements(commentPage.getTotalElements())
                .totalPages(commentPage.getTotalPages())
                .last(commentPage.isLast())
                .build();
    }

    private List<CommentResponse> mapAndEnrichComments(List<Comment> comments, boolean includeReplyCount) {
        Map<String, String> mentionedUsernames = loadMentionedUsernames(comments);
        return comments.stream()
                .map(comment -> {
                    CommentResponse response = CommentMapper.INSTANCE.toResponse(comment);
                    if (includeReplyCount) {
                        response.setReplyCount(commentRepo.countByParentId(comment.getId()));
                    }
                    if (StringUtils.hasText(comment.getMentionedUserId())) {
                        response.setMentionedUsername(mentionedUsernames.get(comment.getMentionedUserId()));
                    }
                    return response;
                })
                .toList();
    }

    private Map<String, String> loadMentionedUsernames(List<Comment> comments) {
        Set<String> mentionedUserIds = comments.stream()
                .map(Comment::getMentionedUserId)
                .filter(StringUtils::hasText)
                .collect(Collectors.toSet());
        if (mentionedUserIds.isEmpty()) {
            return Map.of();
        }
        return userRepository.findAllById(mentionedUserIds).stream()
                .filter(user -> user.getName() != null)
                .collect(Collectors.toMap(User::getId, User::getName, (first, second) -> first));
    }

    private void enrichMentionedUser(Comment comment, CommentResponse response) {
        if (StringUtils.hasText(comment.getMentionedUserId())) {
            userRepository.findById(comment.getMentionedUserId())
                    .ifPresent(mentionedUser -> response.setMentionedUsername(mentionedUser.getName()));
        }
    }

    private static <T> void requireExists(Optional<T> entity, ResultCode notFoundCode) {
        entity.orElseThrow(() -> notFound(notFoundCode));
    }

    private static ResourceNotFoundException notFound(ResultCode code) {
        return new ResourceNotFoundException(code.message(), code.code());
    }

    private record CommentTarget(BlogPost blogPost, Product product, FreePattern freePattern) {
    }
}
