package com.queuesense.dao;

import com.queuesense.exception.DataAccessException;
import com.queuesense.model.Customer;
import com.queuesense.model.Priority;
import com.queuesense.model.Token;
import com.queuesense.model.TokenStatus;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class SqliteTokenDao implements TokenDao {
    private final Database db;

    public SqliteTokenDao(Database db) { this.db = db; }

    private static Instant instant(String s) { return s == null ? null : Instant.parse(s); }

    private static Token map(ResultSet rs) throws SQLException {
        int counter = rs.getInt("counter_id");
        Integer counterId = rs.wasNull() ? null : counter;
        return new Token(rs.getInt("id"), LocalDate.parse(rs.getString("queue_date")), rs.getInt("token_number"),
                new Customer(rs.getString("customer_name"), rs.getString("phone")),
                Priority.valueOf(rs.getString("priority")), TokenStatus.valueOf(rs.getString("status")),
                counterId, instant(rs.getString("created_at")), instant(rs.getString("called_at")),
                instant(rs.getString("completed_at")));
    }

    @Override
    public Token create(Customer c, Priority p, LocalDate date, Instant createdAt) {
        // The number is computed inside the INSERT; UNIQUE(queue_date, token_number) is the safety net.
        DataAccessException last = null;
        for (int attempt = 0; attempt < 5; attempt++) {
            try {
                int id = db.insert("INSERT INTO tokens(queue_date, token_number, customer_name, phone, priority, status, created_at) "
                        + "VALUES (?, (SELECT COALESCE(MAX(token_number), 0) + 1 FROM tokens WHERE queue_date = ?), ?, ?, ?, ?, ?)",
                        date.toString(), date.toString(), c.getName(), c.getPhone(), p.name(),
                        TokenStatus.WAITING.name(), createdAt.toString());
                return findById(id).orElseThrow(() -> new DataAccessException("Token vanished after insert."));
            } catch (DataAccessException e) {
                last = e;
                if (e.getMessage() == null || !e.getMessage().toUpperCase().contains("UNIQUE")) throw e;
            }
        }
        throw last;
    }

    @Override
    public Optional<Token> findById(int id) {
        List<Token> r = db.query("SELECT * FROM tokens WHERE id=?", SqliteTokenDao::map, id);
        return r.isEmpty() ? Optional.empty() : Optional.of(r.get(0));
    }

    @Override
    public List<Token> findByDateAndStatus(LocalDate date, TokenStatus status) {
        return db.query("SELECT * FROM tokens WHERE queue_date=? AND status=?", SqliteTokenDao::map,
                date.toString(), status.name());
    }

    @Override
    public List<Token> findByStatus(TokenStatus status) {
        return db.query("SELECT * FROM tokens WHERE status=?", SqliteTokenDao::map, status.name());
    }

    @Override
    public Optional<Token> findServingAtCounter(int counterId) {
        List<Token> r = db.query("SELECT * FROM tokens WHERE status='SERVING' AND counter_id=? LIMIT 1",
                SqliteTokenDao::map, counterId);
        return r.isEmpty() ? Optional.empty() : Optional.of(r.get(0));
    }

    @Override
    public void update(Token t) {
        db.update("UPDATE tokens SET status=?, counter_id=?, called_at=?, completed_at=? WHERE id=?",
                t.getStatus().name(), t.getCounterId(),
                t.getCalledAt() == null ? null : t.getCalledAt().toString(),
                t.getCompletedAt() == null ? null : t.getCompletedAt().toString(), t.getId());
    }

    @Override
    public Map<TokenStatus, Integer> countByStatus(LocalDate date) {
        Map<TokenStatus, Integer> m = new EnumMap<>(TokenStatus.class);
        for (TokenStatus s : TokenStatus.values()) m.put(s, 0);
        db.query("SELECT status, COUNT(*) AS c FROM tokens WHERE queue_date=? GROUP BY status",
                rs -> { m.put(TokenStatus.valueOf(rs.getString("status")), rs.getInt("c")); return null; },
                date.toString());
        return m;
    }
}
