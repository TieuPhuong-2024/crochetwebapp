package org.crochet.catalog.freepattern;

import org.crochet.common.util.ImageUtils;
import org.springframework.util.CollectionUtils;
import org.mapstruct.AfterMapping;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;
import org.mapstruct.ReportingPolicy;
import org.mapstruct.factory.Mappers;

import java.util.Collection;
import java.util.List;
import org.crochet.catalog.category.CategoryMapper;
import org.crochet.common.mapper.FileMapper;

@Mapper(unmappedTargetPolicy = ReportingPolicy.IGNORE, uses = { FileMapper.class, CategoryMapper.class })
public interface FreePatternMapper {
    FreePatternMapper INSTANCE = Mappers.getMapper(FreePatternMapper.class);

    @Mapping(target = "isHome", source = "home")
    FreePatternResponse toResponse(FreePattern pattern);

    List<FreePatternResponse> toResponses(Collection<FreePattern> freePatterns);

    @Mapping(target = "category", ignore = true)
    @Mapping(target = "images", ignore = true)
    @Mapping(target = "files", ignore = true)
    FreePattern toEntity(FreePatternRequest request);

    @AfterMapping
    default void afterToEntity(FreePatternRequest req, @MappingTarget FreePattern pattern) {
        afterUpdate(req, pattern);
    }

    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "category", ignore = true)
    @Mapping(target = "images", ignore = true)
    @Mapping(target = "files", ignore = true)
    void update(FreePatternRequest req, @MappingTarget FreePattern freePattern);

    @AfterMapping
    default void afterUpdate(FreePatternRequest req, @MappingTarget FreePattern pattern) {
        if (req.getImages() != null) {
            if (CollectionUtils.isEmpty(req.getImages())) {
                pattern.setImages(null);
            } else {
                var sortedImages = ImageUtils.sortFiles(req.getImages());
                pattern.setImages(FileMapper.INSTANCE.toEntities(sortedImages));
            }
        }
        if (req.getFiles() != null) {
            if (CollectionUtils.isEmpty(req.getFiles())) {
                pattern.setFiles(null);
            } else {
                var sortedFiles = ImageUtils.sortFiles(req.getFiles());
                pattern.setFiles(FileMapper.INSTANCE.toEntities(sortedFiles));
            }
        }
    }
}