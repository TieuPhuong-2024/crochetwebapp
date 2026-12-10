package org.crochet.blog.service;

import org.crochet.blog.entity.BlogPost;
import org.crochet.blog.dto.BlogPostRequest;
import org.crochet.blog.dto.BlogPostResponse;
import org.crochet.common.dto.PaginationResponse;
import org.springframework.data.jpa.domain.Specification;

import java.util.List;

public interface BlogPostService {
    void createOrUpdatePost(BlogPostRequest request);

    PaginationResponse<BlogPostResponse> getBlogs(int offset, int limit, String sortBy, String sortDir,
                                        Specification<BlogPost> spec);

    BlogPostResponse getDetail(String id);

    List<BlogPostResponse> getLimitedBlogPosts();

    List<String> getBlogIds(int offset, int limit);

    void deletePost(String id);

    BlogPost getById(String id);
}
