package com.queuesense.service;

import com.queuesense.model.Counter;
import com.queuesense.model.Settings;

import java.util.List;

/** Strategy pattern: a pluggable recommendation rule. */
public interface AllocationStrategy {
    Recommendation recommend(int waitingCount, List<Counter> counters, Settings settings);
}
