package com.franchise.infrastructure.adapter.out.persistence;

import jakarta.persistence.*;

@Entity
@Table(name = "franchises")
public class FranchiseEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @Column(nullable = false, length = 120)
    String name;
    @Version
    long version;

    protected FranchiseEntity() {}

    public Long getId() { return id; }
}
