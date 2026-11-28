package com.queuesense.model;

import com.queuesense.exception.QueueException;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.OptionalDouble;

/** A queue ticket with a guarded life cycle: WAITING -> SERVING -> COMPLETED / SKIPPED. */
public class Token implements Comparable<Token> {
    private final int id;
    private final LocalDate queueDate;
    private final int tokenNumber;
    private final Customer customer;
    private final Priority priority;
    private TokenStatus status;
    private Integer counterId;
    private final Instant createdAt;
    private Instant calledAt;
    private Instant completedAt;

    public Token(int id, LocalDate queueDate, int tokenNumber, Customer customer, Priority priority,
                 TokenStatus status, Integer counterId, Instant createdAt, Instant calledAt, Instant completedAt) {
        this.id = id;
        this.queueDate = queueDate;
        this.tokenNumber = tokenNumber;
        this.customer = customer;
        this.priority = priority;
        this.status = status;
        this.counterId = counterId;
        this.createdAt = createdAt;
        this.calledAt = calledAt;
        this.completedAt = completedAt;
    }

    public int getId() { return id; }
    public LocalDate getQueueDate() { return queueDate; }
    public int getTokenNumber() { return tokenNumber; }
    public Customer getCustomer() { return customer; }
    public Priority getPriority() { return priority; }
    public TokenStatus getStatus() { return status; }
    public Integer getCounterId() { return counterId; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getCalledAt() { return calledAt; }
    public Instant getCompletedAt() { return completedAt; }

    /** For example N004 or P005. */
    public String getLabel() { return String.format("%s%03d", priority.getPrefix(), tokenNumber); }

    public void markServing(int counter, Instant now) {
        if (status != TokenStatus.WAITING) throw new QueueException(getLabel() + " is not waiting.");
        status = TokenStatus.SERVING;
        counterId = counter;
        calledAt = now;
    }

    public void markCompleted(Instant now) {
        if (status != TokenStatus.SERVING) throw new QueueException(getLabel() + " is not being served.");
        status = TokenStatus.COMPLETED;
        completedAt = now;
    }

    public void markSkipped(Instant now) {
        if (status != TokenStatus.WAITING && status != TokenStatus.SERVING) {
            throw new QueueException(getLabel() + " cannot be skipped.");
        }
        status = TokenStatus.SKIPPED;
        completedAt = now;
    }

    public OptionalDouble serviceMinutes() {
        if (status == TokenStatus.COMPLETED && calledAt != null && completedAt != null) {
            return OptionalDouble.of(Math.max(Duration.between(calledAt, completedAt).toMillis() / 60000.0, 0));
        }
        return OptionalDouble.empty();
    }

    /** Queue order: priority first, then arrival time, then token number. */
    @Override
    public int compareTo(Token other) {
        if (priority != other.priority) {
            return priority == Priority.PRIORITY ? -1 : 1;
        }
        int byTime = createdAt.compareTo(other.createdAt);
        return byTime != 0 ? byTime : Integer.compare(tokenNumber, other.tokenNumber);
    }
}
