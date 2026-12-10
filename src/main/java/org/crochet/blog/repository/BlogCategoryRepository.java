package org.crochet.blog.repository;

import org.crochet.blog.entity.BlogCategory;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BlogCategoryRepository extends JpaRepository<BlogCategory, String> {
}
