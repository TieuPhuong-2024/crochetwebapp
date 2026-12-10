package org.crochet.mapper;

import org.crochet.model.Setting;
import org.crochet.payload.response.SettingResponse;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;
import org.mapstruct.factory.Mappers;

import java.util.Collection;
import java.util.List;

@Mapper(unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface SettingMapper {
    SettingMapper INSTANCE = Mappers.getMapper(SettingMapper.class);

    SettingResponse toResponse(Setting setting);

    List<SettingResponse> toResponses(Collection<Setting> settings);
}
