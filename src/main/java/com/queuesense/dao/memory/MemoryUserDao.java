package com.queuesense.dao.memory;

import com.queuesense.dao.UserDao;
import com.queuesense.model.Role;
import com.queuesense.model.User;
import com.queuesense.model.UserFactory;
import com.queuesense.util.PasswordHasher;

import java.util.Optional;

public class MemoryUserDao implements UserDao {
    private final String adminHash;
    private final String staffHash;

    public MemoryUserDao(String adminPassword, String staffPassword) {
        this.adminHash = PasswordHasher.hash(adminPassword);
        this.staffHash = PasswordHasher.hash(staffPassword);
    }

    @Override
    public Optional<User> authenticate(String username, String passwordHash) {
        if ("admin".equals(username) && adminHash.equals(passwordHash)) {
            return Optional.of(UserFactory.create(Role.ADMIN, 1, "admin", "Administrator"));
        }
        if ("staff".equals(username) && staffHash.equals(passwordHash)) {
            return Optional.of(UserFactory.create(Role.STAFF, 2, "staff", "Staff Member"));
        }
        return Optional.empty();
    }
}
