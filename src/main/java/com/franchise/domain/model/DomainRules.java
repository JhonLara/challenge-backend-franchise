package com.franchise.domain.model;

final class DomainRules {
    private DomainRules() {}

    static String name(String name) {
        if (name == null || name.isBlank() || name.length() > 120) {
            throw new IllegalArgumentException("Name must contain between 1 and 120 characters");
        }
        return name.strip();
    }

    static int stock(int stock) {
        if (stock < 0) {
            throw new IllegalArgumentException("Stock cannot be negative");
        }
        return stock;
    }
}
