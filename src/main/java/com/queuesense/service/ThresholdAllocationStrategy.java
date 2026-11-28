package com.queuesense.service;

import com.queuesense.model.Counter;
import com.queuesense.model.Settings;

import java.util.List;

public class ThresholdAllocationStrategy implements AllocationStrategy {
    @Override
    public Recommendation recommend(int waitingCount, List<Counter> counters, Settings settings) {
        int open = 0;
        Counter firstClosed = null;
        for (Counter c : counters) {
            if (c.isOpen()) open++;
            else if (firstClosed == null) firstClosed = c;
        }
        if (open == 0 && waitingCount > 0) {
            return new Recommendation("No counter is open. Open "
                    + (firstClosed == null ? "a counter" : firstClosed.getName()) + " now.", firstClosed, true);
        }
        if (waitingCount >= settings.getQueueThreshold()) {
            if (firstClosed != null) {
                return new Recommendation(waitingCount + " customers waiting (threshold "
                        + settings.getQueueThreshold() + "). Recommend opening " + firstClosed.getName() + ".",
                        firstClosed, true);
            }
            return new Recommendation("Queue is long but all counters are already open.", null, true);
        }
        return new Recommendation("Queue load is normal. No action needed.", null, false);
    }
}
