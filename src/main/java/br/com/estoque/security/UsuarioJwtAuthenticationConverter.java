package br.com.estoque.security;

import br.com.estoque.domain.Usuario;
import br.com.estoque.repository.UsuarioRepository;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * Transforma um JWT válido em usuário autenticado.
 * O perfil é lido do banco a cada requisição (consulta por coluna única), e não do token.
 * Assim, se um ADMIN inativar um usuário ou trocar o perfil dele, a mudança vale na hora,
 * sem esperar o token expirar.
 */
@Component
public class UsuarioJwtAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private final UsuarioRepository repository;

    public UsuarioJwtAuthenticationConverter(UsuarioRepository repository) {
        this.repository = repository;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        Usuario usuario = localizar(jwt)
                .orElseThrow(() -> new InvalidBearerTokenException("Token de quem não é usuário do sistema"));
        if (!usuario.isAtivo()) {
            throw new DisabledException("Usuário inativo");
        }
        var perfis = List.of(new SimpleGrantedAuthority("ROLE_" + usuario.getPerfil().name()));
        return new UsuarioAutenticado(jwt, perfis, usuario.getEmail(), usuario.getId());
    }

    /** Token do login antigo traz o id do usuário; o do Keycloak traz o id de lá em "sub". */
    private Optional<Usuario> localizar(Jwt jwt) {
        if (jwt.getClaim(JwtService.CLAIM_USUARIO_ID) instanceof Number id) {
            return repository.findById(id.longValue());
        }
        return repository.findByKeycloakId(jwt.getSubject());
    }
}
