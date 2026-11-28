package com.queuesense.model;

public class AdminUser extends User {
    public AdminUser(int id, String username, String fullName) { super(id, username, fullName); }
    @Override public Role getRole() { return Role.ADMIN; }
    @Override public boolean canAdminister() { return true; }
}
