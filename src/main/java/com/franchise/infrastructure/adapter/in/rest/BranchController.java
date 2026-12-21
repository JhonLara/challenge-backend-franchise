package com.franchise.infrastructure.adapter.in.rest;

import com.franchise.application.service.InventoryService;
import com.franchise.domain.model.Branch;
import com.franchise.domain.model.Product;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/branches")
@Tag(name = "Branches")
public class BranchController {
    private final InventoryService service;

    public BranchController(InventoryService service) {
        this.service = service;
    }

    @GetMapping("/{id}/products")
    @Operation(summary = "List products belonging to a branch")
    public List<Product> findProducts(@PathVariable @Positive long id) {
        return service.findProducts(id);
    }

    @PostMapping("/{id}/products")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a product to a branch")
    public Product createProduct(@PathVariable @Positive long id, @Valid @RequestBody ProductRequest request) {
        return service.createProduct(id, request.name(), request.stock());
    }

    @DeleteMapping("/{id}/products/{productId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a product belonging to the specified branch")
    public void deleteProduct(@PathVariable @Positive long id, @PathVariable @Positive long productId) {
        service.deleteProduct(id, productId);
    }

    @PatchMapping("/{id}/name")
    @Operation(summary = "Rename a branch")
    public Branch rename(@PathVariable @Positive long id, @Valid @RequestBody NameRequest request) {
        return service.renameBranch(id, request.name());
    }
}
