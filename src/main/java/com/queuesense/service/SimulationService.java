package com.queuesense.service;

import com.queuesense.model.Token;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Creates synthetic customers so the system can be demonstrated without typing data. */
public class SimulationService {
    private static final String[] FIRST = {"Asha", "Bala", "Chitra", "Dev", "Esha", "Farhan", "Gita", "Harsh", "Isha", "Jai",
        "Kavya", "Lakshmi", "Manoj", "Nisha", "Omkar", "Priya", "Ravi", "Sneha", "Tarun", "Uma"};
    private static final String[] LAST = {"Rao", "Sen", "Iyer", "Patel", "Nair", "Khan", "Shetty", "Reddy", "Gowda", "Menon"};

    private final QueueService queue;
    private final Random rng;

    public SimulationService(QueueService queue, Random rng) {
        this.queue = queue;
        this.rng = rng;
    }

    public Token addRandomCustomer() {
        String name = FIRST[rng.nextInt(FIRST.length)] + " " + LAST[rng.nextInt(LAST.length)];
        StringBuilder phone = new StringBuilder().append("6789".charAt(rng.nextInt(4)));
        for (int i = 0; i < 9; i++) phone.append(rng.nextInt(10));
        return queue.register(name, phone.toString(), rng.nextDouble() < 0.15);
    }

    public List<Token> addBurst(int count) {
        int n = Math.max(1, Math.min(count, 50));
        List<Token> made = new ArrayList<>();
        for (int i = 0; i < n; i++) made.add(addRandomCustomer());
        return made;
    }
}
