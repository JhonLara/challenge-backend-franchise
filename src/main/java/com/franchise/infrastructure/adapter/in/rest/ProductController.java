package com.franchise.infrastructure.adapter.in.rest;

import com.franchise.application.service.InventoryService;
import com.franchise.domain.model.Product;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/products")
@Tag(name = "Products")
public class ProductController {
    private final InventoryService service;

    public ProductController(InventoryService service) {
        this.service = service;
    }

    @PatchMapping("/{id}/stock")
    @Operation(summary = "Replace the absolute stock of a product")
    public Product updateStock(@PathVariable @Positive long id, @Valid @RequestBody StockRequest request) {
        return service.updateStock(id, request.stock());
    }

    @PatchMapping("/{id}/name")
    @Operation(summary = "Rename a product")
    public Product rename(@PathVariable @Positive long id, @Valid @RequestBody NameRequest request) {
        return service.renameProduct(id, request.name());
    }
}
