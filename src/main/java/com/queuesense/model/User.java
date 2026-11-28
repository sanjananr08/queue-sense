package com.queuesense.model;

/** Abstract: nobody is "just a user" - every person who logs in is an Admin or a Staff member. */
public abstract class User {
    private final int id;
    private final String username;
    private final String fullName;

    protected User(int id, String username, String fullName) {
        this.id = id;
        this.username = username;
        this.fullName = fullName;
    }

    public int getId() { return id; }
    public String getUsername() { return username; }
    public String getFullName() { return fullName; }

    public abstract Role getRole();
    public abstract boolean canAdminister();
}
