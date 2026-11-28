package com.queuesense.service;

import com.queuesense.dao.CounterDao;
import com.queuesense.dao.TokenDao;
import com.queuesense.exception.QueueException;
import com.queuesense.model.Counter;

import java.util.ArrayList;
import java.util.List;

public class CounterService {
    private final CounterDao counters;
    private final TokenDao tokens;

    public CounterService(CounterDao counters, TokenDao tokens) {
        this.counters = counters;
        this.tokens = tokens;
    }

    public List<Counter> getAll() { return counters.findAll(); }

    public List<Counter> getOpen() {
        List<Counter> open = new ArrayList<>();
        for (Counter c : getAll()) if (c.isOpen()) open.add(c);
        return open;
    }

    private Counter get(int id) {
        return counters.findById(id).orElseThrow(() -> new QueueException("Counter not found."));
    }

    public Counter open(int id) {
        Counter c = get(id);
        c.open();
        counters.update(c);
        return c;
    }

    public Counter close(int id) {
        Counter c = get(id);
        if (tokens.findServingAtCounter(id).isPresent()) {
            throw new QueueException(c.getName() + " is serving a customer and cannot be closed yet.");
        }
        c.close();
        counters.update(c);
        return c;
    }
}
