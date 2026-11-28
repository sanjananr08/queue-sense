package com.queuesense.service;

import com.queuesense.dao.Database;
import com.queuesense.dao.SqliteCounterDao;
import com.queuesense.dao.SqliteSettingsDao;
import com.queuesense.dao.SqliteTokenDao;
import com.queuesense.dao.SqliteUserDao;
import com.queuesense.dao.CounterDao;
import com.queuesense.dao.SettingsDao;
import com.queuesense.dao.TokenDao;
import com.queuesense.dao.UserDao;
import com.queuesense.dao.memory.MemoryCounterDao;
import com.queuesense.dao.memory.MemorySettingsDao;
import com.queuesense.dao.memory.MemoryTokenDao;
import com.queuesense.dao.memory.MemoryUserDao;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Random;
import java.util.function.Supplier;

/** Creates every object once and injects collaborators through constructors (dependency injection). */
public class AppContext {
    public final AuthService auth;
    public final SettingsService settings;
    public final QueueService queue;
    public final CounterService counters;
    public final AdaptiveService adaptive;
    public final AnalyticsService analytics;
    public final SimulationService simulation;
    /** All state-changing web requests run under this lock, so counters and queue never race. */
    public final Object lock = new Object();

    public AppContext(UserDao users, TokenDao tokens, CounterDao counterDao, SettingsDao settingsDao,
                      Supplier<Instant> clock, Supplier<LocalDate> today) {
        this.auth = new AuthService(users);
        this.settings = new SettingsService(settingsDao);
        this.queue = new QueueService(tokens, counterDao, clock, today);
        this.counters = new CounterService(counterDao, tokens);
        this.adaptive = new AdaptiveService(new ThresholdAllocationStrategy(), settings, counters, queue);
        this.analytics = new AnalyticsService(tokens, today);
        this.simulation = new SimulationService(queue, new Random());
    }

    private static String env(String key, String def) {
        String v = System.getenv(key);
        return v == null || v.isBlank() ? def : v;
    }

    private static Supplier<LocalDate> todayInZone() {
        ZoneId zone;
        try { zone = ZoneId.of(env("QS_TZ", "Asia/Kolkata")); } catch (RuntimeException e) { zone = ZoneId.of("UTC"); }
        final ZoneId z = zone;
        return () -> LocalDate.now(z);
    }

    public static AppContext createWithSqlite() {
        Database db = new Database(env("QS_DB", "database/queuesense.db"),
                env("QS_ADMIN_PASSWORD", "admin123"), env("QS_STAFF_PASSWORD", "staff123"));
        db.initialize();
        return new AppContext(new SqliteUserDao(db), new SqliteTokenDao(db), new SqliteCounterDao(db),
                new SqliteSettingsDao(db), Instant::now, todayInZone());
    }

    public static AppContext createInMemory() {
        return new AppContext(new MemoryUserDao(env("QS_ADMIN_PASSWORD", "admin123"), env("QS_STAFF_PASSWORD", "staff123")),
                new MemoryTokenDao(), new MemoryCounterDao(), new MemorySettingsDao(), Instant::now, todayInZone());
    }
}
