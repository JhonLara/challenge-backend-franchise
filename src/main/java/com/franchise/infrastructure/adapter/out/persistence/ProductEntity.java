package com.franchise.infrastructure.adapter.out.persistence;

import jakarta.persistence.*;

@Entity
@Table(name = "products")
public class ProductEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @Column(nullable = false, length = 120)
    String name;
    @Column(nullable = false)
    int stock;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "branch_id", nullable = false)
    BranchEntity branch;
    @Version
    long version;

    protected ProductEntity() {}
}
