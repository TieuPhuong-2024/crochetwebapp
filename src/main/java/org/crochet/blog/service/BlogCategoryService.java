package org.crochet.blog.service;

import lombok.RequiredArgsConstructor;
import org.crochet.blog.dto.BlogCategoryRequest;
import org.crochet.blog.dto.BlogCategoryResponse;
import org.crochet.blog.entity.BlogCategory;
import org.crochet.blog.mapper.BlogCategoryMapper;
import org.crochet.blog.repository.BlogCategoryRepository;
import org.crochet.common.enums.ResultCode;
import org.crochet.common.exception.ResourceNotFoundException;
import org.crochet.security.PermissionService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

@Service
@RequiredArgsConstructor
public class BlogCategoryService {
    private final BlogCategoryRepository blogCategoryRepository;
    private final PermissionService permissionService;

    @Transactional
    public void createOrUpdate(BlogCategoryRequest request) {
        BlogCategory blogCategory;
        if (!StringUtils.hasText(request.getId())) {
            blogCategory = new BlogCategory();
        } else {
            blogCategory = getById(request.getId());
            permissionService.checkUserPermission(blogCategory);
        }
        BlogCategoryMapper.INSTANCE.partialUpdate(request, blogCategory);
        blogCategoryRepository.save(blogCategory);
    }

    /**
     * Get a blog category detail
     *
     * @param id the blog category id
     * @return the response object
     */
    public BlogCategoryResponse getDetail(String id) {
        BlogCategory blogCategory = getById(id);
        return BlogCategoryMapper.INSTANCE.toResponse(blogCategory);
    }

    /**
     * Get all blog categories
     *
     * @return the list of blog categories
     */
    public List<BlogCategoryResponse> getAll() {
        List<BlogCategory> blogCategories = blogCategoryRepository.findAll();
        return BlogCategoryMapper.INSTANCE.toResponses(blogCategories);
    }

    /**
     * Delete a blog category
     *
     * @param id the blog category id
     */
    @Transactional
    public void delete(String id) {
        BlogCategory blogCategory = getById(id);
        permissionService.checkUserPermission(blogCategory);
        blogCategoryRepository.delete(blogCategory);
    }

    /**
     * Get a blog category by id
     *
     * @param id the blog category id
     * @return the blog category
     */
    public BlogCategory getById(String id) {
        return blogCategoryRepository.findById(id).orElseThrow(
                () -> new ResourceNotFoundException(
                        ResultCode.MSG_BLOG_CATEGORY_NOT_FOUND.message(),
                        ResultCode.MSG_BLOG_CATEGORY_NOT_FOUND.code()
                )
        );
    }
}
