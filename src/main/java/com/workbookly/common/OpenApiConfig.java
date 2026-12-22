package com.workbookly.common;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI workbooklyOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Workbookly API")
                        .version("0.1.0"))
                .addServersItem(new Server().url("/"));
    }
}
