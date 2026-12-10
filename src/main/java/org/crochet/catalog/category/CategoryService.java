package org.crochet.catalog.category;


import java.util.List;

public interface CategoryService {
    List<CategoryResponse> create(CategoryCreationRequest request);

    CategoryResponse update(CategoryUpdateRequest request);

    List<CategoryResponse> getAllCategories();

    CategoryResponse getById(String id);

    Category findById(String id);

    void delete(String id);
}
