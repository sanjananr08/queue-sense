package com.queuesense.service;

import com.queuesense.dao.CounterDao;
import com.queuesense.dao.TokenDao;
import com.queuesense.exception.QueueException;
import com.queuesense.model.Counter;
import com.queuesense.model.Customer;
import com.queuesense.model.Priority;
import com.queuesense.model.Token;
import com.queuesense.model.TokenStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.function.Supplier;

/** Core queue rules. Talks only to DAO interfaces, never to SQL. */
public class QueueService {
    private final TokenDao tokens;
    private final CounterDao counters;
    private final Supplier<Instant> clock;
    private final Supplier<LocalDate> today;

    public QueueService(TokenDao tokens, CounterDao counters, Supplier<Instant> clock, Supplier<LocalDate> today) {
        this.tokens = tokens;
        this.counters = counters;
        this.clock = clock;
        this.today = today;
    }

    public Token register(String name, String phone, boolean priority) {
        Customer customer = new Customer(name, phone);   // validates
        return tokens.create(customer, priority ? Priority.PRIORITY : Priority.NORMAL, today.get(), clock.get());
    }

    /** Waiting tokens in service order (uses Token.compareTo). */
    public List<Token> getWaiting() {
        List<Token> list = tokens.findByDateAndStatus(today.get(), TokenStatus.WAITING);
        Collections.sort(list);
        return list;
    }

    public List<Token> getServing() {
        List<Token> list = tokens.findByStatus(TokenStatus.SERVING);
        list.sort(Comparator.comparing((Token t) -> t.getCounterId() == null ? 0 : t.getCounterId()));
        return list;
    }

    public int positionOf(Token token) {
        List<Token> waiting = getWaiting();
        for (int i = 0; i < waiting.size(); i++) if (waiting.get(i).getId() == token.getId()) return i + 1;
        return 0;
    }

    public Token callNext(int counterId) {
        Counter counter = counters.findById(counterId).orElseThrow(() -> new QueueException("Counter not found."));
        if (!counter.isOpen()) throw new QueueException(counter.getName() + " is closed.");
        if (tokens.findServingAtCounter(counterId).isPresent()) {
            throw new QueueException(counter.getName() + " is still serving a customer. Complete or skip first.");
        }
        List<Token> waiting = getWaiting();
        if (waiting.isEmpty()) throw new QueueException("No customers are waiting.");
        Token next = waiting.get(0);
        next.markServing(counterId, clock.get());
        tokens.update(next);
        return next;
    }

    private Token require(int tokenId) {
        return tokens.findById(tokenId).orElseThrow(() -> new QueueException("Token not found."));
    }

    public Token complete(int tokenId) {
        Token t = require(tokenId);
        t.markCompleted(clock.get());
        tokens.update(t);
        return t;
    }

    public Token skip(int tokenId) {
        Token t = require(tokenId);
        t.markSkipped(clock.get());
        tokens.update(t);
        return t;
    }
}
