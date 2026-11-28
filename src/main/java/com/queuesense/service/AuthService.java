package com.queuesense.service;

import com.queuesense.dao.UserDao;
import com.queuesense.exception.QueueException;
import com.queuesense.model.User;
import com.queuesense.util.PasswordHasher;

public class AuthService {
    private final UserDao users;

    public AuthService(UserDao users) { this.users = users; }

    public User login(String username, String password) {
        if (username == null || username.isBlank() || password == null || password.isEmpty()) {
            throw new QueueException("Enter both username and password.");
        }
        return users.authenticate(username.trim(), PasswordHasher.hash(password))
                .orElseThrow(() -> new QueueException("Invalid username or password."));
    }
}
