package br.com.estoque.security;

import br.com.estoque.domain.Usuario;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Gera os tokens JWT (HS256) entregues no login. A validação fica com o
 * JwtDecoder do SecurityConfig.
 */
@Service
public class JwtService {

    public static final String CLAIM_USUARIO_ID = "uid";
    public static final String CLAIM_NOME = "nome";
    public static final String CLAIM_PERFIS = "roles";

    private final JwtEncoder encoder;
    private final Duration validade;
    private final String emissor;

    public JwtService(JwtEncoder encoder,
            @Value("${app.jwt.expiracao-minutos}") long expiracaoMinutos,
            @Value("${app.jwt.emissor}") String emissor) {
        this.encoder = encoder;
        this.validade = Duration.ofMinutes(expiracaoMinutos);
        this.emissor = emissor;
    }

    public TokenGerado gerar(Usuario usuario) {
        Instant agora = Instant.now();
        Instant expiraEm = agora.plus(validade);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(emissor)
                .subject(usuario.getEmail())
                .issuedAt(agora)
                .expiresAt(expiraEm)
                .claim(CLAIM_USUARIO_ID, usuario.getId())
                .claim(CLAIM_NOME, usuario.getNome())
                .claim(CLAIM_PERFIS, List.of(usuario.getPerfil().name()))
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new TokenGerado(token, expiraEm);
    }

    public record TokenGerado(String token, Instant expiraEm) {
    }
}
