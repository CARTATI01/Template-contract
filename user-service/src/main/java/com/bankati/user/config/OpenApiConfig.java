package com.bankati.user.config;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springdoc.core.customizers.OpenApiCustomizer;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;

/**
 * Documentation OpenAPI : http://localhost:8081/swagger-ui.html
 */
@Configuration
@OpenAPIDefinition(
        info = @Info(title = "Bankati - User Service", version = "0.1.0",
                description = "Gestion des utilisateurs de la banque : clients, agents, administrateurs"))
@SecurityScheme(name = "BearerAuth", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
public class OpenApiConfig {

    @Bean
    OpenApiCustomizer gatewayServerUrlCustomizer(@Value("${bankati.web.api-url}") String apiUrl) {
        return openApi -> openApi.setServers(List.of(new Server().url(apiUrl)));
    }
}
