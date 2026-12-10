package org.crochet.service.impl;

import lombok.RequiredArgsConstructor;
import org.crochet.enums.ResultCode;
import org.crochet.exception.ResourceNotFoundException;
import org.crochet.model.Setting;
import org.crochet.payload.request.SettingRequest;
import org.crochet.payload.response.SettingResponse;
import org.crochet.mapper.SettingMapper;
import org.crochet.repository.SettingRepository;
import org.crochet.service.SettingService;
import org.crochet.service.UploadLifecycleService;
import org.crochet.util.SettingUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@RequiredArgsConstructor
@Service
public class SettingServiceImpl implements SettingService {
    private final SettingRepository settingRepository;
    private final SettingUtil settingUtil;
    private final UploadLifecycleService uploads;

    /**
     * Create a new setting
     *
     * @param request SettingRequest
     */
    @Transactional
    @Override
    public void create(SettingRequest request) {
        Setting setting = Setting.builder()
                .key(request.getKey())
                .value(request.getValue())
                .build();
        uploads.attach(new UploadLifecycleService.References().content(setting.getValue()));
        settingRepository.save(setting);
        settingUtil.clearCache();
    }

    /**
     * Update an existing setting
     *
     * @param request SettingRequest
     */
    @Transactional
    @Override
    public void update(SettingRequest request) {
        Setting setting = settingRepository.findById(request.getKey())
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                ResultCode.MSG_SETTINGS_NOT_FOUND.message(),
                                ResultCode.MSG_SETTINGS_NOT_FOUND.code()
                        ));
        setting.setValue(request.getValue());
        uploads.attach(new UploadLifecycleService.References().content(setting.getValue()));
        settingRepository.save(setting);
        settingUtil.clearCache();
    }

    /**
     * Delete a setting
     *
     * @param key String
     */
    @Transactional
    @Override
    public void delete(String key) {
        settingRepository.deleteById(key);
        settingUtil.clearCache();
    }

    /**
     * Get all settings
     *
     * @return List<SettingResponse>
     */
    @Override
    public List<SettingResponse> getAll() {
        var settings = settingRepository.findSettings();
        return SettingMapper.INSTANCE.toResponses(settings);
    }

    /**
     * Get a setting by key
     *
     * @param key String
     * @return SettingResponse
     */
    @Override
    public SettingResponse getById(String key) {
        var setting = settingRepository.findById(key)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                ResultCode.MSG_SETTINGS_NOT_FOUND.message(),
                                ResultCode.MSG_SETTINGS_NOT_FOUND.code()
                        ));
        return SettingMapper.INSTANCE.toResponse(setting);
    }
}
