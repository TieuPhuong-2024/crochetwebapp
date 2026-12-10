package org.crochet.content.banner;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;
import org.mapstruct.factory.Mappers;
import org.crochet.common.mapper.AbstractMapper;
import org.crochet.common.mapper.PartialUpdate;

@Mapper(
        unmappedTargetPolicy = ReportingPolicy.IGNORE,
        uses = {BannerTypeMapper.class}
)
public interface BannerMapper extends AbstractMapper<Banner, BannerResponse>, PartialUpdate<Banner, BannerRequest> {
    BannerMapper INSTANCE = Mappers.getMapper(BannerMapper.class);

    @Mapping(target = "bannerType", ignore = true)
    Banner toEntity(BannerRequest request);
}