package com.queuesense.service;

public class AdaptiveService {
    private final AllocationStrategy strategy;
    private final SettingsService settings;
    private final CounterService counters;
    private final QueueService queue;

    public AdaptiveService(AllocationStrategy strategy, SettingsService settings,
                           CounterService counters, QueueService queue) {
        this.strategy = strategy;
        this.settings = settings;
        this.counters = counters;
        this.queue = queue;
    }

    /** waiting x average minutes / open counters, rounded up (no open counter counts as one). */
    public int estimatedWaitMinutes(int waitingCount) {
        int open = Math.max(counters.getOpen().size(), 1);
        int work = waitingCount * settings.get().getAvgServiceMinutes();
        return (work + open - 1) / open;
    }

    public int estimatedWaitMinutes() { return estimatedWaitMinutes(queue.getWaiting().size()); }

    public Recommendation recommend(int waitingCount) {
        return strategy.recommend(waitingCount, counters.getAll(), settings.get());
    }
}
