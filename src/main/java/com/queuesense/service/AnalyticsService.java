package com.queuesense.service;

import com.queuesense.dao.TokenDao;
import com.queuesense.model.Token;
import com.queuesense.model.TokenStatus;

import java.time.LocalDate;
import java.util.Map;
import java.util.function.Supplier;

public class AnalyticsService {
    private final TokenDao tokens;
    private final Supplier<LocalDate> today;

    public AnalyticsService(TokenDao tokens, Supplier<LocalDate> today) {
        this.tokens = tokens;
        this.today = today;
    }

    public Map<TokenStatus, Integer> statusCounts() { return tokens.countByStatus(today.get()); }

    public double averageServiceMinutes() {
        double sum = 0;
        int n = 0;
        for (Token t : tokens.findByDateAndStatus(today.get(), TokenStatus.COMPLETED)) {
            if (t.serviceMinutes().isPresent()) { sum += t.serviceMinutes().getAsDouble(); n++; }
        }
        return n == 0 ? 0.0 : Math.round(sum / n * 10.0) / 10.0;
    }
}
