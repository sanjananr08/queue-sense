package com.queuesense.exception;

/** A broken business rule. The message is safe to show to the user (shown as a warning). */
public class QueueException extends RuntimeException {
    private static final long serialVersionUID = 1L;
    public QueueException(String message) { super(message); }
}
