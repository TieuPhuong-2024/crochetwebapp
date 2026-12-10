package org.crochet.blog.service.impl;

import com.turkraft.springfilter.converter.FilterSpecification;
import lombok.extern.slf4j.Slf4j;
import org.crochet.common.enums.ResultCode;
import org.crochet.common.enums.TargetType;
import org.crochet.common.exception.ResourceNotFoundException;
import org.crochet.blog.mapper.BlogPostMapper;
import org.crochet.common.mapper.PaginationMapper;
import org.crochet.blog.entity.BlogPost;
import org.crochet.content.setting.Setting;
import org.crochet.blog.dto.BlogPostRequest;
import org.crochet.blog.dto.BlogPostResponse;
import org.crochet.common.dto.PaginationResponse;
import org.crochet.blog.repository.BlogPostRepository;
import org.crochet.engagement.interaction.LikeRepository;
import org.crochet.engagement.comment.CommentRepository;
import org.crochet.blog.service.BlogCategoryService;
import org.crochet.blog.service.BlogPostService;
import org.crochet.media.service.UploadLifecycleService;
import org.crochet.security.PermissionService;
import org.crochet.common.util.ObjectUtils;
import org.crochet.security.SecurityUtils;
import org.crochet.content.setting.SettingUtil;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * BlogPostServiceImpl class
 */
@Slf4j
@Service
public class BlogPostServiceImpl implements BlogPostService {
    private final BlogPostRepository blogPostRepo;
    private final BlogCategoryService blogCategoryService;
    private final SettingUtil settingUtil;
    private final PermissionService permissionService;
    private final CommentRepository commentRepository;
    private final LikeRepository likeRepository;
    private final UploadLifecycleService uploads;

    public BlogPostServiceImpl(BlogPostRepository blogPostRepo,
            BlogCategoryService blogCategoryService,
            SettingUtil settingUtil,
            PermissionService permissionService,
            CommentRepository commentRepository,
            LikeRepository likeRepository,
            UploadLifecycleService uploads) {
        this.blogPostRepo = blogPostRepo;
        this.blogCategoryService = blogCategoryService;
        this.settingUtil = settingUtil;
        this.permissionService = permissionService;
        this.commentRepository = commentRepository;
        this.likeRepository = likeRepository;
        this.uploads = uploads;
    }

    /**
     * Creates a new blog post or updates an existing one based on the provided
     * {@link BlogPostRequest}.
     * If the request contains an ID, it updates the existing blog post with the
     * corresponding ID.
     * If the request does not contain an ID, it creates a new blog post.
     *
     * @param request The {@link BlogPostRequest} containing information for
     *                creating or updating the blog post.
     */
    @Transactional
    @Override
    public void createOrUpdatePost(BlogPostRequest request) {
        BlogPost blogPost;

        if (!ObjectUtils.hasText(request.getId())) {
            blogPost = BlogPostMapper.INSTANCE.toEntity(request);
            if (request.getBlogCategoryId() != null) {
                blogPost.setBlogCategory(blogCategoryService.getById(request.getBlogCategoryId()));
            }
        } else {
            blogPost = getById(request.getId());
            permissionService.checkUserPermission(blogPost);
            BlogPostMapper.INSTANCE.partialUpdate(request, blogPost);
        }
        uploads.attach(new UploadLifecycleService.References()
                .files(blogPost.getFiles())
                .content(blogPost.getContent()));
        blogPostRepo.save(blogPost);
    }

    /**
     * Retrieves a paginated list of blog posts based on the provided parameters.
     *
     * @param offset  The page number to retrieve (0-indexed).
     * @param limit   The number of blog posts to include in each page.
     * @param sortBy  The attribute by which the blog posts should be sorted.
     * @param sortDir The sorting direction, either "ASC" (ascending) or "DESC"
     *                (descending).
     * @param spec    The specification used to filter the blog posts.
     * @return A {@link org.crochet.common.dto.PaginationResponse} containing
     *         the paginated list of
     *         blog posts.
     */
    @SuppressWarnings("ConstantValue")
    @Override
    public PaginationResponse<BlogPostResponse> getBlogs(int offset, int limit, String sortBy, String sortDir,
            Specification<BlogPost> spec) {
        Sort sort = Sort.by(Sort.Direction.fromString(sortDir), sortBy);
        Pageable pageable = PageRequest.of(offset, limit, sort);
        var filter = ((FilterSpecification<BlogPost>) spec).getFilter();
        Page<BlogPostResponse> page;
        if (filter != null && ObjectUtils.isNotEmpty(filter.getChildren())) {
            List<BlogPost> blogPosts = blogPostRepo.findAll(spec);
            var blogIds = blogPosts.stream()
                    .map(BlogPost::getId)
                    .toList();
            page = blogPostRepo.findPostWithIds(blogIds, pageable);
        } else {
            page = blogPostRepo.findPostWithPageable(pageable);
        }

        // Thêm số lượng comments cho mỗi bài viết
        var paginationResponse = PaginationMapper.toPagination(page);
        for (BlogPostResponse post : paginationResponse.getContents()) {
            long commentCount = commentRepository.countByBlogPostId(post.getId());
            post.setCommentCount(commentCount);
        }

        var content = paginationResponse.getContents();
        if (!content.isEmpty()) {
            var currentUser = SecurityUtils.getCurrentUser();
            if (currentUser != null) {
                try {
                    var blogIdsSet = content.stream()
                            .map(BlogPostResponse::getId)
                            .collect(Collectors.toSet());
                    List<String> likedIds = likeRepository.findLikedTargetIds(currentUser.getId(),
                            TargetType.BLOG, blogIdsSet);
                    content.forEach(blog -> blog.setIsLiked(likedIds.contains(blog.getId())));
                } catch (Exception e) {
                    log.warn("Failed to retrieve liked status for user {}: {}", currentUser.getId(), e.getMessage());
                    content.forEach(blog -> blog.setIsLiked(false));
                }
            } else {
                content.forEach(blog -> blog.setIsLiked(false));
            }
        }

        return paginationResponse;
    }

    /**
     * Get blog ids
     *
     * @param offset Page number
     * @param limit  Limit
     * @return List of blog ids
     */
    @Override
    public List<String> getBlogIds(int offset, int limit) {
        Pageable pageable = PageRequest.of(offset, limit);
        return blogPostRepo.getBlogIds(pageable);
    }

    /**
     * Retrieves detailed information for a specific blog post identified by the
     * given ID.
     *
     * @param id The unique identifier of the blog post.
     * @return A {@link BlogPostResponse} containing detailed information about the
     *         blog post.
     * @throws ResourceNotFoundException If the specified blog post ID does not
     *                                   correspond to an existing blog post.
     */
    @Override
    public BlogPostResponse getDetail(String id) {
        var blogPost = blogPostRepo.getDetail(id).orElseThrow(
                () -> new ResourceNotFoundException(
                        ResultCode.MSG_BLOG_NOT_FOUND.message(),
                        ResultCode.MSG_BLOG_NOT_FOUND.code()));
        BlogPostResponse response = BlogPostMapper.INSTANCE.toResponse(blogPost);

        // Thêm số lượng comments
        long commentCount = commentRepository.countByBlogPostId(id);
        response.setCommentCount(commentCount);

        response.setViewCount(blogPost.getViewCount() != null ? blogPost.getViewCount() : 0L);
        response.setLikeCount(blogPost.getLikeCount() != null ? blogPost.getLikeCount() : 0L);

        var isLiked = false;
        var currentUser = SecurityUtils.getCurrentUser();
        if (currentUser != null) {
            isLiked = likeRepository.existsByUserIdAndTargetIdAndTargetType(currentUser.getId(), id,
                    TargetType.BLOG);
        }
        response.setIsLiked(isLiked);

        return response;
    }

    /**
     * Retrieves a list of blog posts limited by the constant BLOG_LIMITED.
     *
     * @return A list of {@link BlogPostResponse} containing limited blog posts.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    @Override
    public List<BlogPostResponse> getLimitedBlogPosts() {
        Map<String, Setting> settingsMap = settingUtil.getSettingsMap();
        if (settingsMap.isEmpty()) {
            return List.of();
        }
        String direction = settingsMap.getOrDefault(
                "homepage.blog.direction",
                new Setting("homepage.blog.direction", "desc")).getValue();
        String orderBy = settingsMap.getOrDefault(
                "homepage.blog.orderBy",
                new Setting("homepage.blog.orderBy", "createdDate")).getValue();
        String limit = settingsMap.getOrDefault(
                "homepage.blog.limit",
                new Setting("homepage.blog.limit", "12")).getValue();
        Sort sort = Sort.by(Sort.Direction.fromString(direction), orderBy);
        Pageable pageable = PageRequest.of(0, Integer.parseInt(limit), sort);
        List<BlogPostResponse> posts = blogPostRepo.findLimitedNumPosts(pageable);

        // Thêm số lượng comments cho mỗi bài viết
        for (BlogPostResponse post : posts) {
            long commentCount = commentRepository.countByBlogPostId(post.getId());
            post.setCommentCount(commentCount);
        }

        if (!posts.isEmpty()) {
            var currentUser = SecurityUtils.getCurrentUser();
            if (currentUser != null) {
                try {
                    var blogIdsSet = posts.stream()
                            .map(BlogPostResponse::getId)
                            .collect(Collectors.toSet());
                    List<String> likedIds = likeRepository.findLikedTargetIds(currentUser.getId(),
                            TargetType.BLOG, blogIdsSet);
                    posts.forEach(blog -> blog.setIsLiked(likedIds.contains(blog.getId())));
                } catch (Exception e) {
                    log.warn("Failed to retrieve liked status for user {}: {}", currentUser.getId(), e.getMessage());
                    posts.forEach(blog -> blog.setIsLiked(false));
                }
            } else {
                posts.forEach(blog -> blog.setIsLiked(false));
            }
        }

        return posts;
    }

    /**
     * Deletes the blog post identified by the given ID.
     *
     * @param id The unique identifier of the blog post to delete.
     * @throws ResourceNotFoundException If the specified blog post ID does not
     *                                   correspond to an existing blog post.
     */
    @Transactional
    @Override
    public void deletePost(String id) {
        var blogPost = getById(id);
        permissionService.checkUserPermission(blogPost);
        blogPostRepo.delete(blogPost);
    }

    /**
     * Retrieves a blog post identified by the given ID.
     *
     * @param id The unique identifier of the blog post to retrieve.
     * @return The {@link BlogPost} identified by the given ID.
     * @throws ResourceNotFoundException If the specified blog post ID does not
     *                                   correspond to an existing blog post.
     */
    @Override
    public BlogPost getById(String id) {
        return blogPostRepo.findById(id).orElseThrow(
                () -> new ResourceNotFoundException(
                        ResultCode.MSG_BLOG_NOT_FOUND.message(),
                        ResultCode.MSG_BLOG_NOT_FOUND.code()));
    }
}
