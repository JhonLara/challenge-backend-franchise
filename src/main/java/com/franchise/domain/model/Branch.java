package com.franchise.domain.model;

public record Branch(Long id, Long franchiseId, String name) {
    public Branch {
        if (franchiseId == null || franchiseId <= 0) {
            throw new IllegalArgumentException("A branch must belong to a franchise");
        }
        name = DomainRules.name(name);
    }

    public Branch rename(String newName) {
        return new Branch(id, franchiseId, newName);
    }
}
