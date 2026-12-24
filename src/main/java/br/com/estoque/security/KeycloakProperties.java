package br.com.estoque.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.stream.Stream;

/**
 * Onde está o Keycloak e como o backend se identifica nele (ver keycloak/configurar.js).
 *
 * @param url        endereço usado por esta API e pelos navegadores deste computador
 * @param urlPublica endereço usado pelos outros aparelhos da rede (ver rede/); vazio se não houver
 * @param audiencia  destinatário (aud) exigido nos tokens
 */
@ConfigurationProperties("app.keycloak")
public record KeycloakProperties(String url, String urlPublica, String realm, String audiencia, String clientId, String clientSecret) {

    /** Emissores (iss) aceitos: o Keycloak usa no token o endereço em que a pessoa entrou. */
    public List<String> emissores() {
        return Stream.of(url, urlPublica).filter(StringUtils::hasText).map(u -> u + "/realms/" + realm).toList();
    }

    /** Endereço do realm para as chamadas desta API. */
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
