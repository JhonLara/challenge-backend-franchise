package com.franchise.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class InventoryApiTest {

    private static final String API = "/api/v1";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;

    @Test
    void supportsFullInventoryLifecycleAndAllRenameEndpoints() throws Exception {
        long franchise = createFranchise("Original");
        long branch = createBranch(franchise, "Armenia");
        long product = createProduct(branch, "Laptop", 20);

        patchJson("/franchises/" + franchise + "/name", Map.of("name", "Renamed"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Renamed"));
        patchJson("/branches/" + branch + "/name", Map.of("name", "Pereira"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Pereira"));
        patchJson("/products/" + product + "/name", Map.of("name", "Monitor"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Monitor"))
                .andExpect(jsonPath("$.stock").value(20));
        patchJson("/products/" + product + "/stock", Map.of("stock", 100))
                .andExpect(status().isOk()).andExpect(jsonPath("$.stock").value(100))
                .andExpect(jsonPath("$.name").value("Monitor"));

        mvc.perform(get(API + "/franchises/{id}/max-stock", franchise))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].productId").value(product))
                .andExpect(jsonPath("$[0].branchName").value("Pereira"))
                .andExpect(jsonPath("$[0].stock").value(100));

        mvc.perform(delete(API + "/branches/{branch}/products/{product}", branch, product))
                .andExpect(status().isNoContent());
        mvc.perform(get(API + "/franchises/{id}/max-stock", franchise))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void returnsOneLeaderPerBranchWithStableTieBreakAndCorrectFranchise() throws Exception {
        long franchise = createFranchise("Chain A");
        long a = createBranch(franchise, "A");
        long b = createBranch(franchise, "B");
        createBranch(franchise, "Empty");
        createProduct(a, "Low", 3);
        long leaderA = createProduct(a, "First", 10);
        createProduct(a, "Second", 10);
        long leaderB = createProduct(b, "Zero", 0);
        long otherFranchise = createFranchise("Chain B");
        createProduct(createBranch(otherFranchise, "Other"), "Not included", 3000);

        mvc.perform(get(API + "/franchises/{id}/max-stock", franchise))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].branchId").value(a))
                .andExpect(jsonPath("$[0].productId").value(leaderA))
                .andExpect(jsonPath("$[1].branchId").value(b))
                .andExpect(jsonPath("$[1].productId").value(leaderB));
    }

    @Test
    void returns404ForMissingOrUnrelatedResources() throws Exception {
        long f = createFranchise("Chain");
        long a = createBranch(f, "A");
        long b = createBranch(f, "B");
        long p = createProduct(a, "Item", 1);

        postJson("/franchises/999999/branches", Map.of("name", "Missing"))
                .andExpect(status().isNotFound());
        postJson("/branches/999999/products", Map.of("name", "Missing", "stock", 1))
                .andExpect(status().isNotFound());
        patchJson("/products/999999/stock", Map.of("stock", 1)).andExpect(status().isNotFound());
        mvc.perform(delete(API + "/branches/{branch}/products/{product}", b, p))
                .andExpect(status().isNotFound());
        mvc.perform(get(API + "/franchises/999999/max-stock")).andExpect(status().isNotFound());
        mvc.perform(get(API + "/franchises/{id}/max-stock", f))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].productId").value(p));
    }

    @Test
    void validatesNamesStockAndRequestParameters() throws Exception {
        long f = createFranchise("Chain");
        long b = createBranch(f, "Branch");
        long p = createProduct(b, "Product", 1);

        postJson("/franchises", Map.of("name", " ")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").exists());
        postJson("/franchises", Map.of("name", "x".repeat(121))).andExpect(status().isBadRequest());
        postJson("/branches/" + b + "/products", Map.of("name", "Product", "stock", -1))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.stock").exists());
        postJson("/branches/" + b + "/products", Map.of("name", "Product"))
                .andExpect(status().isBadRequest());
        patchJson("/products/" + p + "/stock", Map.of("stock", -1)).andExpect(status().isBadRequest());
        patchJson("/products/" + p + "/stock", Map.of("stock", 1.5)).andExpect(status().isBadRequest());
        mvc.perform(get(API + "/franchises/0/max-stock")).andExpect(status().isBadRequest());
        mvc.perform(post(API + "/franchises").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void listsFranchisesInIdOrder() throws Exception {
        long first = createFranchise("Listed first");
        long second = createFranchise("Listed second");

        var result = mvc.perform(get(API + "/franchises"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andReturn();
        var franchises = mapper.readTree(result.getResponse().getContentAsString());
        long previousId = 0;
        boolean foundFirst = false;
        boolean foundSecond = false;
        for (var franchise : franchises) {
            long id = franchise.get("id").asLong();
            assertTrue(id > previousId);
            previousId = id;
            if (id == first) {
                assertEquals("Listed first", franchise.get("name").asText());
                foundFirst = true;
            }
            if (id == second) {
                assertEquals("Listed second", franchise.get("name").asText());
                foundSecond = true;
            }
        }
        assertTrue(foundFirst && foundSecond);
    }

    @Test
    void listsOnlyBranchesAndProductsOfRequestedParentInIdOrder() throws Exception {
        long f = createFranchise("Listing chain");
        long a = createBranch(f, "Branch A");
        long b = createBranch(f, "Branch B");
        createBranch(createFranchise("Other chain"), "Other branch");
        long first = createProduct(a, "First product", 3);
        long second = createProduct(a, "Second product", 0);
        createProduct(b, "Other product", 8);

        mvc.perform(get(API + "/franchises/{id}/branches", f))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(a))
                .andExpect(jsonPath("$[0].franchiseId").value(f))
                .andExpect(jsonPath("$[0].name").value("Branch A"))
                .andExpect(jsonPath("$[1].id").value(b));

        mvc.perform(get(API + "/branches/{id}/products", a))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(first))
                .andExpect(jsonPath("$[0].branchId").value(a))
                .andExpect(jsonPath("$[0].name").value("First product"))
                .andExpect(jsonPath("$[0].stock").value(3))
                .andExpect(jsonPath("$[1].id").value(second))
                .andExpect(jsonPath("$[1].stock").value(0));
    }

    @Test
    void returnsEmptyListsForExistingParentsWithoutChildren() throws Exception {
        long f = createFranchise("Empty chain");
        mvc.perform(get(API + "/franchises/{id}/branches", f))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(0));
        long b = createBranch(f, "Empty branch");
        mvc.perform(get(API + "/branches/{id}/products", b))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void rejectsInvalidOrMissingParentIdsForListings() throws Exception {
        mvc.perform(get(API + "/franchises/999999/branches")).andExpect(status().isNotFound());
        mvc.perform(get(API + "/branches/999999/products")).andExpect(status().isNotFound());
        mvc.perform(get(API + "/franchises/0/branches")).andExpect(status().isBadRequest());
        mvc.perform(get(API + "/branches/-1/products")).andExpect(status().isBadRequest());
    }

    @Test
    void exposesOpenApiAndHealth() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("Franchise Management API"))
                .andExpect(jsonPath("$.paths['/api/v1/franchises'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/franchises/{id}/branches'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/branches/{id}/products'].get").exists());
        mvc.perform(get("/actuator/health")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    private long createFranchise(String name) throws Exception {
        return createdId(postJson("/franchises", Map.of("name", name)));
    }

    private long createBranch(long franchiseId, String name) throws Exception {
        return createdId(postJson("/franchises/" + franchiseId + "/branches", Map.of("name", name)));
    }

    private long createProduct(long branchId, String name, int stock) throws Exception {
        return createdId(postJson("/branches/" + branchId + "/products", Map.of("name", name, "stock", stock)));
    }

    private long createdId(ResultActions result) throws Exception {
        return mapper.readTree(result.andExpect(status().isCreated()).andReturn()
                .getResponse().getContentAsString()).get("id").asLong();
    }

    private ResultActions postJson(String path, Map<String, ?> body) throws Exception {
        return mvc.perform(post(API + path).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(body)));
    }

    private ResultActions patchJson(String path, Map<String, ?> body) throws Exception {
        return mvc.perform(patch(API + path).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(body)));
    }
}
