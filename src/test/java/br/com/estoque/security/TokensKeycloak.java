package br.com.estoque.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

/** Faz o papel do Keycloak nos testes: publica as chaves do realm e assina tokens com RS256. */
class TokensKeycloak {

    private final RSAKey chave = novaChave();
    private final HttpServer servidor;

    TokensKeycloak() {
        try {
            servidor = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        byte[] chaves = new JWKSet(chave.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
        servidor.createContext("/realms/teste/protocol/openid-connect/certs", troca -> {
            troca.getResponseHeaders().add("Content-Type", "application/json");
            troca.sendResponseHeaders(200, chaves.length);
            troca.getResponseBody().write(chaves);
            troca.close();
        });
        servidor.start();
    }

    String url() {
        return "http://localhost:" + servidor.getAddress().getPort();
    }

    void parar() {
        servidor.stop(0);
    }

    String token(String sub) {
        return token(sub, "estoque-api", url() + "/realms/teste", Instant.now().plusSeconds(300), chave);
    }

    String token(String sub, String audiencia, String emissor, Instant expiraEm) {
        return token(sub, audiencia, emissor, expiraEm, chave);
    }

    /** Mesmo identificador de chave, mas assinado por quem não tem a chave do realm. */
    String tokenForjado(String sub) {
        return token(sub, "estoque-api", url() + "/realms/teste", Instant.now().plusSeconds(300), novaChave());
    }

    private static String token(String sub, String audiencia, String emissor, Instant expiraEm, RSAKey chave) {
        try {
            var jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("k1").build(),
                    new JWTClaimsSet.Builder().subject(sub).audience(audiencia).issuer(emissor)
                            .issueTime(Date.from(expiraEm.minusSeconds(300)))
                            .expirationTime(Date.from(expiraEm)).build());
            jwt.sign(new RSASSASigner(chave));
            return jwt.serialize();
        } catch (JOSEException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static RSAKey novaChave() {
        try {
            return new RSAKeyGenerator(2048).keyID("k1").generate();
        } catch (JOSEException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
