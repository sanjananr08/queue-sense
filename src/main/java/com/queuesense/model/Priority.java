package com.queuesense.model;

public enum Priority {
    NORMAL("N"), PRIORITY("P");

    private final String prefix;
    Priority(String prefix) { this.prefix = prefix; }
    public String getPrefix() { return prefix; }
}
