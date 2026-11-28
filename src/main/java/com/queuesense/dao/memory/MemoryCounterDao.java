package com.queuesense.dao.memory;

import com.queuesense.dao.CounterDao;
import com.queuesense.model.Counter;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;

public class MemoryCounterDao implements CounterDao {
    private final TreeMap<Integer, Counter> rows = new TreeMap<>();

    public MemoryCounterDao() {
        rows.put(1, new Counter(1, "Counter 1", true));
        rows.put(2, new Counter(2, "Counter 2", true));
        rows.put(3, new Counter(3, "Counter 3", false));
    }

    @Override public synchronized List<Counter> findAll() { return new ArrayList<>(rows.values()); }
    @Override public synchronized Optional<Counter> findById(int id) { return Optional.ofNullable(rows.get(id)); }
    @Override public synchronized void update(Counter c) { rows.put(c.getId(), c); }
}
