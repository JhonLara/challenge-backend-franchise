package com.franchise.domain.port;

import com.franchise.domain.model.*;
import java.util.List;
import java.util.Optional;

public interface InventoryRepository {
    Franchise saveFranchise(Franchise franchise);
    Branch saveBranch(Branch branch);
    Product saveProduct(Product product);
    Optional<Franchise> findFranchise(long id);
    Optional<Branch> findBranch(long id);
    Optional<Product> findProduct(long id);
    List<Franchise> findAllFranchises();
    List<Branch> findBranches(long franchiseId);
    List<Product> findProducts(long branchId);
    void deleteProduct(long id);
    List<StockLeader> findStockLeaders(long franchiseId);
}
