package com.franchise.domain.model;

public record Product(Long id, Long branchId, String name, int stock) {
    public Product {
        if (branchId == null || branchId <= 0) {
            throw new IllegalArgumentException("A product must belong to a branch");
        }
        name = DomainRules.name(name);
        stock = DomainRules.stock(stock);
    }

    public Product rename(String newName) {
        return new Product(id, branchId, newName, stock);
    }

    public Product changeStock(int newStock) {
        return new Product(id, branchId, name, newStock);
    }
}
