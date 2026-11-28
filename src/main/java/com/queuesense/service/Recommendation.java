package com.queuesense.service;

import com.queuesense.model.Counter;

/** Result object: message, counter to open (may be null) and an urgent flag. */
public class Recommendation {
    private final String message;
    private final Counter counterToOpen;
    private final boolean urgent;

    public Recommendation(String message, Counter counterToOpen, boolean urgent) {
        this.message = message;
        this.counterToOpen = counterToOpen;
        this.urgent = urgent;
    }

    public String getMessage() { return message; }
    public Counter getCounterToOpen() { return counterToOpen; }
    public boolean isUrgent() { return urgent; }
}
