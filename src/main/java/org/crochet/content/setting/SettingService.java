package org.crochet.content.setting;


import java.util.List;

public interface SettingService {
    void create(SettingRequest request);

    void update(SettingRequest request);

    void delete(String key);

    List<SettingResponse> getAll();

    SettingResponse getById(String key);
}
