package com.queuesense.dao;

import com.queuesense.model.Customer;
import com.queuesense.model.Priority;
import com.queuesense.model.Token;
import com.queuesense.model.TokenStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface TokenDao {
    Token create(Customer customer, Priority priority, LocalDate queueDate, Instant createdAt);
    Optional<Token> findById(int id);
    List<Token> findByDateAndStatus(LocalDate date, TokenStatus status);
    List<Token> findByStatus(TokenStatus status);
    Optional<Token> findServingAtCounter(int counterId);
    void update(Token token);
    Map<TokenStatus, Integer> countByStatus(LocalDate date);
}
