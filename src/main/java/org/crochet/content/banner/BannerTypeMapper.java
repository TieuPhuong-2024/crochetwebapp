package org.crochet.content.banner;

import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;
import org.mapstruct.factory.Mappers;
import org.crochet.common.mapper.AbstractMapper;
import org.crochet.common.mapper.PartialUpdate;

@Mapper(
        unmappedTargetPolicy = ReportingPolicy.IGNORE
)
public interface BannerTypeMapper extends AbstractMapper<BannerType, BannerTypeResponse>,
        PartialUpdate<BannerType, BannerTypeRequest> {
    BannerTypeMapper INSTANCE = Mappers.getMapper(BannerTypeMapper.class);
}