package com.franchise.infrastructure.adapter.out.persistence;

import jakarta.persistence.*;

@Entity
@Table(name = "branches")
public class BranchEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @Column(nullable = false, length = 120)
    String name;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "franchise_id", nullable = false)
    FranchiseEntity franchise;
    @Version
    long version;

    protected BranchEntity() {}

    public Long getId() { return id; }
}
