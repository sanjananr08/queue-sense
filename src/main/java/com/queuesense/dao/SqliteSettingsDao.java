package com.queuesense.dao;

import com.queuesense.model.Settings;

import java.util.HashMap;
import java.util.Map;

public class SqliteSettingsDao implements SettingsDao {
    private final Database db;

    public SqliteSettingsDao(Database db) { this.db = db; }

    @Override
    public Settings load() {
        Map<String, String> kv = new HashMap<>();
        db.query("SELECT key, value FROM settings", rs -> { kv.put(rs.getString(1), rs.getString(2)); return null; });
        try {
            return new Settings(Integer.parseInt(kv.getOrDefault("avg_service_minutes", "5")),
                                Integer.parseInt(kv.getOrDefault("queue_threshold", "5")));
        } catch (RuntimeException e) {
            return Settings.defaults();
        }
    }

    @Override
    public void save(Settings s) {
        db.update("INSERT OR REPLACE INTO settings(key,value) VALUES('avg_service_minutes',?)", String.valueOf(s.getAvgServiceMinutes()));
        db.update("INSERT OR REPLACE INTO settings(key,value) VALUES('queue_threshold',?)", String.valueOf(s.getQueueThreshold()));
    }
}
