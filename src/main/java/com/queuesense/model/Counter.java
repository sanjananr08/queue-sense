package com.queuesense.model;

public class Counter {
    private final int id;
    private final String name;
    private boolean open;

    public Counter(int id, String name, boolean open) {
        this.id = id;
        this.name = name;
        this.open = open;
    }

    public int getId() { return id; }
    public String getName() { return name; }
    public boolean isOpen() { return open; }
    public void open() { open = true; }
    public void close() { open = false; }
}
