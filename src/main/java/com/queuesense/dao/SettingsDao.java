package com.queuesense.dao;

import com.queuesense.model.Settings;

public interface SettingsDao {
    Settings load();
    void save(Settings settings);
}
