package br.com.estoque.config;

import br.com.estoque.security.KeycloakProperties;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.OAuthFlow;
import io.swagger.v3.oas.models.security.OAuthFlows;
import io.swagger.v3.oas.models.security.Scopes;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    private static final String KEYCLOAK = "keycloak";

    @Bean
    OpenAPI estoqueOpenApi(KeycloakProperties keycloak) {
        var fluxo = new OAuthFlow()
                .authorizationUrl(keycloak.emissor() + "/protocol/openid-connect/auth")
                .tokenUrl(keycloak.urlToken())
                .scopes(new Scopes().addString("openid", "Identificação do usuário"));
        return new OpenAPI()
                .info(new Info()
                        .title("API de Controle de Estoque")
                        .description("Categorias, fornecedores, produtos e movimentações de estoque. "
                                + "Use o botão Authorize para entrar pelo Keycloak.")
                        .version("v1"))
                // Botão "Authorize" do Swagger UI
                .components(new Components().addSecuritySchemes(KEYCLOAK, new SecurityScheme()
                        .type(SecurityScheme.Type.OAUTH2)
                        .flows(new OAuthFlows().authorizationCode(fluxo))))
                .addSecurityItem(new SecurityRequirement().addList(KEYCLOAK, "openid"));
    }
}
