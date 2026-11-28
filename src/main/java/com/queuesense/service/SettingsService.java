package com.queuesense.service;

import com.queuesense.dao.SettingsDao;
import com.queuesense.exception.QueueException;
import com.queuesense.model.Settings;

public class SettingsService {
    private final SettingsDao dao;

    public SettingsService(SettingsDao dao) { this.dao = dao; }

    public Settings get() { return dao.load(); }

    public Settings save(Object avgMinutes, Object threshold) {
        Settings s = new Settings(wholeNumber(avgMinutes), wholeNumber(threshold));
        dao.save(s);
        return s;
    }

    private static int wholeNumber(Object o) {
        try {
            if (o instanceof Number n && n.doubleValue() == Math.rint(n.doubleValue())) return n.intValue();
            return Integer.parseInt(String.valueOf(o).trim());
        } catch (NumberFormatException e) {
            throw new QueueException("Settings must be whole numbers.");
        }
    }
}
