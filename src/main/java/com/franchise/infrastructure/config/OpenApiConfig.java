package com.franchise.infrastructure.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {
    @Bean
    OpenAPI franchiseOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Franchise Management API")
                .version("1.0.0")
                .description("Manage franchises, branches, and product inventory."));
    }
}
