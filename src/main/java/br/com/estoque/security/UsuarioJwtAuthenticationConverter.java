package br.com.estoque.security;

import br.com.estoque.domain.Usuario;
import br.com.estoque.repository.UsuarioRepository;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Transforma um JWT válido em usuário autenticado.
 * O perfil e as permissões são lidos do banco a cada requisição (uma consulta), e não do token.
 * Assim, se um ADMIN inativar um usuário, trocar ou alterar o perfil dele, a mudança vale na hora,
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
        List<GrantedAuthority> acessos = new ArrayList<>();
        usuario.getPerfil().getPermissoes().forEach(p -> acessos.add(new SimpleGrantedAuthority(p.codigo())));
        if (usuario.getPerfil().isAdmin()) {
            acessos.add(new SimpleGrantedAuthority("ROLE_ADMIN"));
        }
        return new UsuarioAutenticado(jwt, acessos, usuario.getEmail(), usuario.getId());
    }

    /** O Keycloak identifica o usuário em "sub". */
    private Optional<Usuario> localizar(Jwt jwt) {
        // Sem "sub", a busca por nulo acharia quem ainda não tem vínculo
        return Optional.ofNullable(jwt.getSubject()).flatMap(repository::findByKeycloakId);
    }
}
