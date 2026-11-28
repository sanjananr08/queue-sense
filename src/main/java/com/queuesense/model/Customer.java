package com.queuesense.model;

import com.queuesense.exception.QueueException;

/** Encapsulation: a Customer cannot exist with invalid data. */
public class Customer {
    private final String name;
    private final String phone;

    public Customer(String name, String phone) {
        if (name == null || name.trim().length() < 2) {
            throw new QueueException("Customer name must have at least 2 characters.");
        }
        if (phone == null || !phone.trim().matches("[0-9]{7,15}")) {
            throw new QueueException("Phone must contain 7 to 15 digits only.");
        }
        this.name = name.trim();
        this.phone = phone.trim();
    }

    public String getName() { return name; }
    public String getPhone() { return phone; }
}
