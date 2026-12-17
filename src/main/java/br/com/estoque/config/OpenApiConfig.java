package br.com.estoque.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    public static final String BEARER = "bearerAuth";

    @Bean
    OpenAPI estoqueOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("API de Controle de Estoque")
                        .description("Categorias, fornecedores, produtos e movimentações de estoque. "
                                + "Faça login em POST /api/auth/login e use o botão Authorize com o token.")
                        .version("v1"))
                // Botão "Authorize" do Swagger UI
                .components(new Components().addSecuritySchemes(BEARER, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER));
    }
}
