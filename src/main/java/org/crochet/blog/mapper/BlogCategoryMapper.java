package org.crochet.blog.mapper;

import org.crochet.blog.entity.BlogCategory;
import org.crochet.blog.dto.BlogCategoryRequest;
import org.crochet.blog.dto.BlogCategoryResponse;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;
import org.mapstruct.factory.Mappers;
import org.crochet.common.mapper.AbstractMapper;
import org.crochet.common.mapper.PartialUpdate;

@Mapper(
        unmappedTargetPolicy = ReportingPolicy.IGNORE,
        uses = {BlogPostMapper.class}
)
public interface BlogCategoryMapper extends AbstractMapper<BlogCategory, BlogCategoryResponse>, PartialUpdate<BlogCategory, BlogCategoryRequest> {
    BlogCategoryMapper INSTANCE = Mappers.getMapper(BlogCategoryMapper.class);
}