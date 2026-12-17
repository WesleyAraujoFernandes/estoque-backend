package br.com.estoque.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** Lê o id do usuário logado a partir do token da requisição. */
public final class UsuarioLogado {

    private UsuarioLogado() {
    }

    public static Long id(Authentication authentication) {
        if (authentication instanceof JwtAuthenticationToken jwt
                && jwt.getToken().getClaim(JwtService.CLAIM_USUARIO_ID) instanceof Number n) {
            return n.longValue();
        }
        throw new IllegalStateException("Requisição sem usuário autenticado por JWT");
    }
}
