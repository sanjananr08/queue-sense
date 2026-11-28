package com.queuesense.model;

/** Factory pattern: builds the correct User subclass from a stored role. */
public final class UserFactory {
    private UserFactory() { }

    public static User create(Role role, int id, String username, String fullName) {
        return role == Role.ADMIN ? new AdminUser(id, username, fullName)
                                  : new StaffUser(id, username, fullName);
    }
}
