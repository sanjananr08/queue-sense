package com.queuesense.dao.memory;

import com.queuesense.dao.SettingsDao;
import com.queuesense.model.Settings;

public class MemorySettingsDao implements SettingsDao {
    private Settings settings = Settings.defaults();
    @Override public synchronized Settings load() { return settings; }
    @Override public synchronized void save(Settings s) { settings = s; }
}
