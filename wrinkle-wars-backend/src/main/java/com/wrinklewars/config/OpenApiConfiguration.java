package com.wrinklewars.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Provides metadata for the generated OpenAPI specification.
 */
@Configuration
public class OpenApiConfiguration {
    @Bean
    OpenAPI wrinkleWarsApi() {
        return new OpenAPI().info(new Info().title("Wrinkle Wars API").version("8.4.0")
            .description("Local game API. For private endpoints use the HTTP session cookie. "
                + "Before a POST, PUT, PATCH or DELETE, obtain the token from GET /api/auth/csrf and send it as X-CSRF-TOKEN. "
                + "Player registration does not require policy acknowledgement fields. "
                + "Trades use a complete one-for-one proposal; only the recipient accepts or rejects. "
                + "Machine timestamps use ISO-8601 UTC. Error responses use application/problem+json with localized detail. "
                + "Backoffice endpoints require a staff role. Audit dates are ISO-8601 instants; from is inclusive, to is exclusive."));
    }
}
