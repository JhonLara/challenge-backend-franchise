package com.franchise.infrastructure.adapter.out.persistence;

import com.franchise.domain.exception.ResourceNotFoundException;
import com.franchise.domain.model.*;
import com.franchise.domain.port.InventoryRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class JpaInventoryAdapter implements InventoryRepository {
    private final FranchiseJpaRepository franchises;
    private final BranchJpaRepository branches;
    private final ProductJpaRepository products;

    public JpaInventoryAdapter(FranchiseJpaRepository franchises, BranchJpaRepository branches,
                               ProductJpaRepository products) {
        this.franchises = franchises;
        this.branches = branches;
        this.products = products;
    }

    @Override
    public Franchise saveFranchise(Franchise franchise) {
        var entity = franchise.id() == null ? new FranchiseEntity() :
                franchises.findById(franchise.id())
                        .orElseThrow(() -> new ResourceNotFoundException("Franchise", franchise.id()));
        entity.name = franchise.name();
        return toDomain(franchises.save(entity));
    }

    @Override
    public Branch saveBranch(Branch branch) {
        var entity = branch.id() == null ? new BranchEntity() :
                branches.findById(branch.id())
                        .orElseThrow(() -> new ResourceNotFoundException("Branch", branch.id()));
        entity.name = branch.name();
        entity.franchise = franchises.getReferenceById(branch.franchiseId());
        return toDomain(branches.save(entity));
    }

    @Override
    public Product saveProduct(Product product) {
        var entity = product.id() == null ? new ProductEntity() :
                products.findById(product.id())
                        .orElseThrow(() -> new ResourceNotFoundException("Product", product.id()));
        entity.name = product.name();
        entity.stock = product.stock();
        entity.branch = branches.getReferenceById(product.branchId());
        return toDomain(products.save(entity));
    }

    @Override
    public Optional<Franchise> findFranchise(long id) {
        return franchises.findById(id).map(JpaInventoryAdapter::toDomain);
    }

    @Override
    public Optional<Branch> findBranch(long id) {
        return branches.findById(id).map(JpaInventoryAdapter::toDomain);
    }

    @Override
    public Optional<Product> findProduct(long id) {
        return products.findById(id).map(JpaInventoryAdapter::toDomain);
    }

    @Override
    public List<Franchise> findAllFranchises() {
        return franchises.findAll(Sort.by("id")).stream()
                .map(JpaInventoryAdapter::toDomain)
                .toList();
    }

    @Override
    public List<Branch> findBranches(long franchiseId) {
        return branches.findByFranchise_IdOrderByIdAsc(franchiseId).stream()
                .map(JpaInventoryAdapter::toDomain)
                .toList();
    }

    @Override
    public List<Product> findProducts(long branchId) {
        return products.findByBranch_IdOrderByIdAsc(branchId).stream()
                .map(JpaInventoryAdapter::toDomain)
                .toList();
    }

    @Override
    public void deleteProduct(long id) {
        products.deleteById(id);
    }

    @Override
    public List<StockLeader> findStockLeaders(long franchiseId) {
        return products.findStockLeaders(franchiseId);
    }

    private static Franchise toDomain(FranchiseEntity entity) {
        return new Franchise(entity.id, entity.name);
    }

    private static Branch toDomain(BranchEntity entity) {
        // Access the identifier using the entity accessor, safe for a lazy proxy.
        return new Branch(entity.id, entity.franchise.getId(), entity.name);
    }

    private static Product toDomain(ProductEntity entity) {
        return new Product(entity.id, entity.branch.getId(), entity.name, entity.stock);
    }
}
