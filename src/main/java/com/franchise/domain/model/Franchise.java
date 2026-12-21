package com.franchise.domain.model;

public record Franchise(Long id, String name) {
    public Franchise {
        name = DomainRules.name(name);
    }

    public Franchise rename(String newName) {
        return new Franchise(id, newName);
    }
}
