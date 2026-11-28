package com.queuesense.dao;

import com.queuesense.exception.DataAccessException;
import com.queuesense.util.PasswordHasher;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/** Opens JDBC connections, creates the tables and seeds demo data on first launch. */
public class Database {
    @FunctionalInterface
    public interface RowMapper<T> { T map(ResultSet rs) throws SQLException; }

    private static final String[] SCHEMA = {
        "CREATE TABLE IF NOT EXISTS users(id INTEGER PRIMARY KEY AUTOINCREMENT, username TEXT NOT NULL UNIQUE,"
            + " password_hash TEXT NOT NULL, full_name TEXT NOT NULL, role TEXT NOT NULL CHECK(role IN ('ADMIN','STAFF')))",
        "CREATE TABLE IF NOT EXISTS counters(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL,"
            + " is_open INTEGER NOT NULL DEFAULT 0)",
        "CREATE TABLE IF NOT EXISTS settings(key TEXT PRIMARY KEY, value TEXT NOT NULL)",
        "CREATE TABLE IF NOT EXISTS tokens(id INTEGER PRIMARY KEY AUTOINCREMENT, queue_date TEXT NOT NULL,"
            + " token_number INTEGER NOT NULL, customer_name TEXT NOT NULL, phone TEXT NOT NULL, priority TEXT NOT NULL,"
            + " status TEXT NOT NULL, counter_id INTEGER REFERENCES counters(id), created_at TEXT NOT NULL,"
            + " called_at TEXT, completed_at TEXT, UNIQUE(queue_date, token_number))",
        "CREATE INDEX IF NOT EXISTS idx_tokens_date_status ON tokens(queue_date, status)"
    };

    private final String url;
    private final String adminPassword;
    private final String staffPassword;

    public Database(String path, String adminPassword, String staffPassword) {
        File parent = new File(path).getAbsoluteFile().getParentFile();
        if (parent != null) parent.mkdirs();
        this.url = "jdbc:sqlite:" + path;
        this.adminPassword = adminPassword;
        this.staffPassword = staffPassword;
    }

    public Connection connect() {
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            throw new DataAccessException("SQLite driver (org.sqlite.JDBC) not found. Build with Maven so sqlite-jdbc is included.", e);
        }
        try {
            Connection c = DriverManager.getConnection(url);
            try (Statement s = c.createStatement()) {
                s.execute("PRAGMA foreign_keys=ON");
                s.execute("PRAGMA busy_timeout=10000");
            }
            return c;
        } catch (SQLException e) {
            throw new DataAccessException("Cannot open database: " + e.getMessage(), e);
        }
    }

    public <T> List<T> query(String sql, RowMapper<T> mapper, Object... params) {
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                List<T> out = new ArrayList<>();
                while (rs.next()) out.add(mapper.map(rs));
                return out;
            }
        } catch (SQLException e) {
            throw new DataAccessException(e.getMessage(), e);
        }
    }

    public int update(String sql, Object... params) {
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, params);
            return ps.executeUpdate();
        } catch (SQLException e) {
            throw new DataAccessException(e.getMessage(), e);
        }
    }

    /** Runs an INSERT and returns the new row id (read on the same connection). */
    public int insert(String sql, Object... params) {
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, params);
            ps.executeUpdate();
            try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("SELECT last_insert_rowid()")) {
                rs.next();
                return rs.getInt(1);
            }
        } catch (SQLException e) {
            throw new DataAccessException(e.getMessage(), e);
        }
    }

    private static void bind(PreparedStatement ps, Object[] params) throws SQLException {
        for (int i = 0; i < params.length; i++) {
            Object p = params[i];
            if (p == null) ps.setObject(i + 1, null);
            else if (p instanceof Integer n) ps.setInt(i + 1, n);
            else ps.setString(i + 1, p.toString());
        }
    }

    public void initialize() {
        try (Connection c = connect(); Statement s = c.createStatement()) {
            s.execute("PRAGMA journal_mode=WAL");
            for (String ddl : SCHEMA) s.execute(ddl);
        } catch (SQLException e) {
            throw new DataAccessException("Cannot initialise database: " + e.getMessage(), e);
        }
        if (query("SELECT COUNT(*) FROM users", rs -> rs.getInt(1)).get(0) == 0) {
            update("INSERT INTO users(username,password_hash,full_name,role) VALUES (?,?,?,?)",
                    "admin", PasswordHasher.hash(adminPassword), "Administrator", "ADMIN");
            update("INSERT INTO users(username,password_hash,full_name,role) VALUES (?,?,?,?)",
                    "staff", PasswordHasher.hash(staffPassword), "Staff Member", "STAFF");
        }
        if (query("SELECT COUNT(*) FROM counters", rs -> rs.getInt(1)).get(0) == 0) {
            update("INSERT INTO counters(name,is_open) VALUES (?,?)", "Counter 1", 1);
            update("INSERT INTO counters(name,is_open) VALUES (?,?)", "Counter 2", 1);
            update("INSERT INTO counters(name,is_open) VALUES (?,?)", "Counter 3", 0);
        }
        update("INSERT OR IGNORE INTO settings(key,value) VALUES('avg_service_minutes','5')");
        update("INSERT OR IGNORE INTO settings(key,value) VALUES('queue_threshold','5')");
    }
}
