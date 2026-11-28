package com.queuesense.dao;

import com.queuesense.model.Counter;

import java.util.List;
import java.util.Optional;

public class SqliteCounterDao implements CounterDao {
    private final Database db;

    public SqliteCounterDao(Database db) { this.db = db; }

    @Override
    public List<Counter> findAll() {
        return db.query("SELECT * FROM counters ORDER BY id",
                rs -> new Counter(rs.getInt("id"), rs.getString("name"), rs.getInt("is_open") == 1));
    }

    @Override
    public Optional<Counter> findById(int id) {
        List<Counter> r = db.query("SELECT * FROM counters WHERE id=?",
                rs -> new Counter(rs.getInt("id"), rs.getString("name"), rs.getInt("is_open") == 1), id);
        return r.isEmpty() ? Optional.empty() : Optional.of(r.get(0));
    }

    @Override
    public void update(Counter c) {
        db.update("UPDATE counters SET is_open=? WHERE id=?", c.isOpen() ? 1 : 0, c.getId());
    }
}
