package br.com.estoque.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Onde está o Keycloak e como o backend se identifica nele (ver keycloak/configurar.js).
 *
 * @param audiencia destinatário (aud) exigido nos tokens
 */
@ConfigurationProperties("app.keycloak")
public record KeycloakProperties(String url, String realm, String audiencia, String clientId, String clientSecret) {

    /** Emissor (iss) dos tokens do realm. */
    public String emissor() {
        return url + "/realms/" + realm;
    }

    public String urlToken() {
        return emissor() + "/protocol/openid-connect/token";
    }

    public String urlChaves() {
        return emissor() + "/protocol/openid-connect/certs";
    }

    public String urlUsuarios() {
        return urlAdmin() + "/users";
    }

    public String urlAdmin() {
        return url + "/admin/realms/" + realm;
    }
}
