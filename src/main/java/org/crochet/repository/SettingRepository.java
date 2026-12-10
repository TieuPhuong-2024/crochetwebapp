package org.crochet.repository;

import org.crochet.model.Setting;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface SettingRepository extends JpaRepository<Setting, String> {
    @Query("select s from Setting s")
    List<Setting> findSettings();
}
