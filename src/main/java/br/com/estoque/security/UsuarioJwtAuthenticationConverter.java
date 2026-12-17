package br.com.estoque.security;

import br.com.estoque.domain.Usuario;
import br.com.estoque.repository.UsuarioRepository;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Transforma um JWT válido em usuário autenticado.
 * O perfil é lido do banco a cada requisição (consulta pela chave primária), e não do token.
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
        Object uid = jwt.getClaim(JwtService.CLAIM_USUARIO_ID);
        if (!(uid instanceof Number numero)) {
            throw new InvalidBearerTokenException("Token sem identificação do usuário");
        }
        Usuario usuario = repository.findById(numero.longValue())
                .orElseThrow(() -> new InvalidBearerTokenException("Usuário do token não existe mais"));
        if (!usuario.isAtivo()) {
            throw new DisabledException("Usuário inativo");
        }
        var perfis = List.of(new SimpleGrantedAuthority("ROLE_" + usuario.getPerfil().name()));
        return new JwtAuthenticationToken(jwt, perfis, usuario.getEmail());
    }
}
