package com.franchise.application.service;

import com.franchise.domain.exception.ResourceNotFoundException;
import com.franchise.domain.model.*;
import com.franchise.domain.port.InventoryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional
public class InventoryService {
    private final InventoryRepository repository;

    public InventoryService(InventoryRepository repository) {
        this.repository = repository;
    }

    public Franchise createFranchise(String name) {
        return repository.saveFranchise(new Franchise(null, name));
    }

    public Branch createBranch(long franchiseId, String name) {
        requireFranchise(franchiseId);
        return repository.saveBranch(new Branch(null, franchiseId, name));
    }

    public Product createProduct(long branchId, String name, int stock) {
        requireBranch(branchId);
        return repository.saveProduct(new Product(null, branchId, name, stock));
    }

    public void deleteProduct(long branchId, long productId) {
        requireBranch(branchId);
        repository.findProduct(productId)
                .filter(product -> product.branchId().equals(branchId))
                .orElseThrow(() -> new ResourceNotFoundException("Product in branch " + branchId, productId));
        repository.deleteProduct(productId);
    }

    public Product updateStock(long productId, int stock) {
        return repository.saveProduct(requireProduct(productId).changeStock(stock));
    }

    public Franchise renameFranchise(long franchiseId, String name) {
        return repository.saveFranchise(requireFranchise(franchiseId).rename(name));
    }

    public Branch renameBranch(long branchId, String name) {
        return repository.saveBranch(requireBranch(branchId).rename(name));
    }

    public Product renameProduct(long productId, String name) {
        return repository.saveProduct(requireProduct(productId).rename(name));
    }

    @Transactional(readOnly = true)
    public List<Franchise> findAllFranchises() {
        return repository.findAllFranchises();
    }

    @Transactional(readOnly = true)
    public List<Branch> findBranches(long franchiseId) {
        requireFranchise(franchiseId);
        return repository.findBranches(franchiseId);
    }

    @Transactional(readOnly = true)
    public List<Product> findProducts(long branchId) {
        requireBranch(branchId);
        return repository.findProducts(branchId);
    }

    @Transactional(readOnly = true)
    public List<StockLeader> findStockLeaders(long franchiseId) {
        requireFranchise(franchiseId);
        return repository.findStockLeaders(franchiseId);
    }

    private Franchise requireFranchise(long id) {
        return repository.findFranchise(id)
                .orElseThrow(() -> new ResourceNotFoundException("Franchise", id));
    }

    private Branch requireBranch(long id) {
        return repository.findBranch(id)
                .orElseThrow(() -> new ResourceNotFoundException("Branch", id));
    }

    private Product requireProduct(long id) {
        return repository.findProduct(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product", id));
    }
}
