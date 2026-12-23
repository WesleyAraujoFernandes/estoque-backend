package br.com.estoque.security;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.Collection;

/** Token válido já associado ao usuário do sistema. */
public class UsuarioAutenticado extends JwtAuthenticationToken {

    private final Long usuarioId;

    public UsuarioAutenticado(Jwt jwt, Collection<? extends GrantedAuthority> acessos, String email, Long usuarioId) {
        super(jwt, acessos, email);
        this.usuarioId = usuarioId;
    }

    public Long getUsuarioId() {
        return usuarioId;
    }
}
