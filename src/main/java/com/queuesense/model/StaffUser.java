package com.queuesense.model;

public class StaffUser extends User {
    public StaffUser(int id, String username, String fullName) { super(id, username, fullName); }
    @Override public Role getRole() { return Role.STAFF; }
    @Override public boolean canAdminister() { return false; }
}
