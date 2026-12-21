package com.franchise.infrastructure.adapter.in.rest;

import com.franchise.application.service.InventoryService;
import com.franchise.domain.model.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/franchises")
@Tag(name = "Franchises")
public class FranchiseController {
    private final InventoryService service;

    public FranchiseController(InventoryService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "List all franchises")
    public List<Franchise> findAll() {
        return service.findAllFranchises();
    }

    @GetMapping("/{id}/branches")
    @Operation(summary = "List branches belonging to a franchise")
    public List<Branch> findBranches(@PathVariable @Positive long id) {
        return service.findBranches(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a franchise")
    public Franchise create(@Valid @RequestBody NameRequest request) {
        return service.createFranchise(request.name());
    }

    @PostMapping("/{id}/branches")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a branch to a franchise")
    public Branch createBranch(@PathVariable @Positive long id, @Valid @RequestBody NameRequest request) {
        return service.createBranch(id, request.name());
    }

    @GetMapping("/{id}/max-stock")
    @Operation(summary = "Get the highest-stock product per branch (ties resolved by lowest product ID)")
    public List<StockLeader> maxStock(@PathVariable @Positive long id) {
        return service.findStockLeaders(id);
    }

    @PatchMapping("/{id}/name")
    @Operation(summary = "Rename a franchise")
    public Franchise rename(@PathVariable @Positive long id, @Valid @RequestBody NameRequest request) {
        return service.renameFranchise(id, request.name());
    }
}
