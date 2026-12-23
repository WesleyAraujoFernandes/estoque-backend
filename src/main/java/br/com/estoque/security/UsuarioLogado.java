package br.com.estoque.security;

import org.springframework.security.core.Authentication;

/** Lê o id do usuário logado, identificado a partir do token da requisição. */
public final class UsuarioLogado {

    private UsuarioLogado() {
    }

    public static Long id(Authentication authentication) {
        if (authentication instanceof UsuarioAutenticado usuario) {
            return usuario.getUsuarioId();
        }
        throw new IllegalStateException("Requisição sem usuário autenticado por JWT");
    }
}
