package com.franchise.application;

import com.franchise.application.service.InventoryService;
import com.franchise.domain.exception.ResourceNotFoundException;
import com.franchise.domain.model.*;
import com.franchise.domain.port.InventoryRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InventoryServiceTest {

    @Mock InventoryRepository repository;
    @InjectMocks InventoryService service;

    @Test
    void createsFranchiseWithNormalizedName() {
        var expected = new Franchise(1L, "Franchise");
        when(repository.saveFranchise(new Franchise(null, "Franchise"))).thenReturn(expected);
        assertEquals(expected, service.createFranchise("  Franchise "));
    }

    @Test
    void refusesBranchWithoutExistingFranchise() {
        when(repository.findFranchise(999L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.createBranch(999L, "Branch"));
        verify(repository, never()).saveBranch(any());
    }

    @Test
    void createsProductInsideExistingBranch() {
        when(repository.findBranch(2L)).thenReturn(Optional.of(new Branch(2L, 1L, "Branch")));
        var expected = new Product(3L, 2L, "Product", 5);
        when(repository.saveProduct(new Product(null, 2L, "Product", 5))).thenReturn(expected);
        assertEquals(expected, service.createProduct(2L, "Product", 5));
    }

    @Test
    void detectsProductFromDifferentBranch() {
        when(repository.findBranch(2L)).thenReturn(Optional.of(new Branch(2L, 1L, "Branch")));
        when(repository.findProduct(3L)).thenReturn(Optional.of(new Product(3L, 4L, "Product", 5)));
        assertThrows(ResourceNotFoundException.class, () -> service.deleteProduct(2L, 3L));
        verify(repository, never()).deleteProduct(anyLong());
    }

    @Test
    void deletesProductFromCorrectBranch() {
        when(repository.findBranch(2L)).thenReturn(Optional.of(new Branch(2L, 1L, "Branch")));
        when(repository.findProduct(3L)).thenReturn(Optional.of(new Product(3L, 2L, "Product", 5)));
        service.deleteProduct(2L, 3L);
        verify(repository).deleteProduct(3L);
    }

    @Test
    void replacesStockPreservingOtherFields() {
        var before = new Product(3L, 2L, "Product", 5);
        var after = new Product(3L, 2L, "Product", 0);
        when(repository.findProduct(3L)).thenReturn(Optional.of(before));
        when(repository.saveProduct(after)).thenReturn(after);
        assertEquals(after, service.updateStock(3L, 0));
    }

    @Test
    void rejectsNegativeStockAtDomainLevel() {
        when(repository.findProduct(3L)).thenReturn(Optional.of(new Product(3L, 2L, "Product", 5)));
        assertThrows(IllegalArgumentException.class, () -> service.updateStock(3L, -1));
        verify(repository, never()).saveProduct(any());
    }

    @Test
    void renamesProductWithoutChangingStockOrBranch() {
        var before = new Product(3L, 2L, "Before", 5);
        var after = new Product(3L, 2L, "After", 5);
        when(repository.findProduct(3L)).thenReturn(Optional.of(before));
        when(repository.saveProduct(after)).thenReturn(after);
        assertEquals(after, service.renameProduct(3L, "After"));
    }

    @Test
    void listsAllFranchises() {
        var franchises = List.of(new Franchise(1L, "First"), new Franchise(2L, "Second"));
        when(repository.findAllFranchises()).thenReturn(franchises);
        assertEquals(franchises, service.findAllFranchises());
    }

    @Test
    void returnsEmptyFranchiseList() {
        when(repository.findAllFranchises()).thenReturn(List.of());
        assertTrue(service.findAllFranchises().isEmpty());
    }

    @Test
    void listsBranchesForExistingFranchise() {
        when(repository.findFranchise(1L)).thenReturn(Optional.of(new Franchise(1L, "Chain")));
        var branches = List.of(new Branch(2L, 1L, "Branch"));
        when(repository.findBranches(1L)).thenReturn(branches);
        assertEquals(branches, service.findBranches(1L));
    }

    @Test
    void rejectsListingBranchesForMissingFranchise() {
        when(repository.findFranchise(99L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.findBranches(99L));
        verify(repository, never()).findBranches(anyLong());
    }

    @Test
    void listsProductsForExistingBranch() {
        when(repository.findBranch(2L)).thenReturn(Optional.of(new Branch(2L, 1L, "Branch")));
        var products = List.of(new Product(3L, 2L, "Product", 4));
        when(repository.findProducts(2L)).thenReturn(products);
        assertEquals(products, service.findProducts(2L));
    }

    @Test
    void rejectsListingProductsForMissingBranch() {
        when(repository.findBranch(99L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.findProducts(99L));
        verify(repository, never()).findProducts(anyLong());
    }

    @Test
    void retrievesLeadersOnlyForExistingFranchise() {
        when(repository.findFranchise(1L)).thenReturn(Optional.of(new Franchise(1L, "Franchise")));
        var leaders = List.of(new StockLeader(2L, "Branch", 3L, "Product", 5));
        when(repository.findStockLeaders(1L)).thenReturn(leaders);
        assertEquals(leaders, service.findStockLeaders(1L));
    }

    @Test
    void rejectsBlankName() {
        assertThrows(IllegalArgumentException.class, () -> service.createFranchise("   "));
        verifyNoInteractions(repository);
    }
}
