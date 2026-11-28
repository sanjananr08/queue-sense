package com.queuesense.dao.memory;

import com.queuesense.dao.TokenDao;
import com.queuesense.model.Customer;
import com.queuesense.model.Priority;
import com.queuesense.model.Token;
import com.queuesense.model.TokenStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** In-memory DAO: used by the self-test and by the optional QS_STORAGE=memory demo mode. */
public class MemoryTokenDao implements TokenDao {
    private final Map<Integer, Token> rows = new LinkedHashMap<>();
    private int nextId = 1;

    @Override
    public synchronized Token create(Customer c, Priority p, LocalDate date, Instant at) {
        int number = 1;
        for (Token t : rows.values()) {
            if (t.getQueueDate().equals(date)) number = Math.max(number, t.getTokenNumber() + 1);
        }
        Token t = new Token(nextId++, date, number, c, p, TokenStatus.WAITING, null, at, null, null);
        rows.put(t.getId(), t);
        return t;
    }

    @Override public synchronized Optional<Token> findById(int id) { return Optional.ofNullable(rows.get(id)); }

    @Override
    public synchronized List<Token> findByDateAndStatus(LocalDate d, TokenStatus s) {
        List<Token> out = new ArrayList<>();
        for (Token t : rows.values()) if (t.getQueueDate().equals(d) && t.getStatus() == s) out.add(t);
        return out;
    }

    @Override
    public synchronized List<Token> findByStatus(TokenStatus s) {
        List<Token> out = new ArrayList<>();
        for (Token t : rows.values()) if (t.getStatus() == s) out.add(t);
        return out;
    }

    @Override
    public synchronized Optional<Token> findServingAtCounter(int counterId) {
        for (Token t : rows.values()) {
            if (t.getStatus() == TokenStatus.SERVING && t.getCounterId() != null && t.getCounterId() == counterId) {
                return Optional.of(t);
            }
        }
        return Optional.empty();
    }

    @Override public synchronized void update(Token t) { rows.put(t.getId(), t); }

    @Override
    public synchronized Map<TokenStatus, Integer> countByStatus(LocalDate d) {
        Map<TokenStatus, Integer> m = new EnumMap<>(TokenStatus.class);
        for (TokenStatus s : TokenStatus.values()) m.put(s, 0);
        for (Token t : rows.values()) if (t.getQueueDate().equals(d)) m.merge(t.getStatus(), 1, Integer::sum);
        return m;
    }
}
