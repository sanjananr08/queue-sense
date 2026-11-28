package com.queuesense.dao;

import com.queuesense.model.Counter;

import java.util.List;
import java.util.Optional;

public interface CounterDao {
    List<Counter> findAll();
    Optional<Counter> findById(int id);
    void update(Counter counter);
}
