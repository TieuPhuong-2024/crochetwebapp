package org.crochet.content.videopopup;

import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;
import org.mapstruct.factory.Mappers;

import java.util.List;
import org.crochet.common.mapper.AbstractMapper;

@Mapper(unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface VideoPopupListMapper extends AbstractMapper<VideoPopupList, VideoPopupListResponse> {
    VideoPopupListMapper INSTANCE = Mappers.getMapper(VideoPopupListMapper.class);

    VideoPopupClip toClip(VideoPopupClipPayload payload);

    VideoPopupClipPayload toClipPayload(VideoPopupClip clip);

    List<VideoPopupClip> toClips(List<VideoPopupClipPayload> payloads);

    @Override
    VideoPopupListResponse toResponse(VideoPopupList entity);

    List<VideoPopupListResponse> toResponses(List<VideoPopupList> entities);
}
