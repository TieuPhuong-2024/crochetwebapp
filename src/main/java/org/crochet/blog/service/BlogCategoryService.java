package org.crochet.blog.service;

import org.crochet.blog.entity.BlogCategory;
import org.crochet.blog.dto.BlogCategoryRequest;
import org.crochet.blog.dto.BlogCategoryResponse;

import java.util.List;

public interface BlogCategoryService {
    void createOrUpdate(BlogCategoryRequest request);

    BlogCategoryResponse getDetail(String id);

    List<BlogCategoryResponse> getAll();

    void delete(String id);

    BlogCategory getById(String id);
}
