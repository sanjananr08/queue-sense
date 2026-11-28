package com.queuesense.dao;

import com.queuesense.model.Role;
import com.queuesense.model.User;
import com.queuesense.model.UserFactory;

import java.util.List;
import java.util.Optional;

public class SqliteUserDao implements UserDao {
    private final Database db;

    public SqliteUserDao(Database db) { this.db = db; }

    @Override
    public Optional<User> authenticate(String username, String passwordHash) {
        List<User> rows = db.query("SELECT id, username, full_name, role FROM users WHERE username=? AND password_hash=?",
                rs -> UserFactory.create(Role.valueOf(rs.getString("role")), rs.getInt("id"),
                        rs.getString("username"), rs.getString("full_name")),
                username, passwordHash);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }
}
