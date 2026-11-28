package com.queuesense.model;

import com.queuesense.exception.QueueException;

public class Settings {
    private final int avgServiceMinutes;
    private final int queueThreshold;

    public Settings(int avgServiceMinutes, int queueThreshold) {
        if (avgServiceMinutes < 1 || avgServiceMinutes > 120) {
            throw new QueueException("Average service time must be between 1 and 120 minutes.");
        }
        if (queueThreshold < 1 || queueThreshold > 100) {
            throw new QueueException("Queue threshold must be between 1 and 100 customers.");
        }
        this.avgServiceMinutes = avgServiceMinutes;
        this.queueThreshold = queueThreshold;
    }

    public static Settings defaults() { return new Settings(5, 5); }

    public int getAvgServiceMinutes() { return avgServiceMinutes; }
    public int getQueueThreshold() { return queueThreshold; }
}
