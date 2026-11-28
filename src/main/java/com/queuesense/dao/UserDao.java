package com.queuesense.dao;

import com.queuesense.model.User;

import java.util.Optional;

public interface UserDao {
    Optional<User> authenticate(String username, String passwordHash);
}
