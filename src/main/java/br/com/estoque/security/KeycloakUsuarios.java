package br.com.estoque.security;

import br.com.estoque.exception.ConflitoException;
import br.com.estoque.exception.KeycloakIndisponivelException;
import br.com.estoque.exception.RegraNegocioException;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Usuários do Keycloak, administrados pelo sistema com a conta de serviço do cliente
 * "estoque-backend". O Keycloak guarda a senha e faz o login; nome, e-mail, perfil e situação
 * são do sistema, e daqui seguem para lá os que ele precisa.
 */
@Component
public class KeycloakUsuarios {

    private static final ParameterizedTypeReference<Map<String, Object>> OBJETO = new ParameterizedTypeReference<>() {
    };
    private static final ParameterizedTypeReference<List<Map<String, Object>>> LISTA = new ParameterizedTypeReference<>() {
    };

    /** Código do aplicativo autenticador (verificação em duas etapas). */
    private static final String TIPO_CODIGO = "otp";

    private final KeycloakProperties config;
    private final RestClient http;

    private String token;
    private Instant tokenExpiraEm = Instant.EPOCH;

    public KeycloakUsuarios(KeycloakProperties config) {
        this.config = config;
        var fabrica = new JdkClientHttpRequestFactory(
                // HTTP/1.1: a tentativa de mudar para HTTP/2 sem TLS pode travar no Keycloak
                HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
                        .connectTimeout(Duration.ofSeconds(5)).build());
        fabrica.setReadTimeout(Duration.ofSeconds(10));
        this.http = RestClient.builder().requestFactory(fabrica).build();
    }

    /**
     * Cria o usuário com senha provisória: o Keycloak pede a troca no primeiro acesso.
     *
     * @param senha null deixa o usuário sem senha, até um ADMIN definir uma
     * @return id do usuário no Keycloak
     */
    public String criar(String nome, String email, boolean ativo, String senha) {
        Map<String, Object> corpo = dados(nome, email, ativo);
        if (senha != null) {
            corpo.put("credentials", List.of(credencial(senha)));
        }
        return executar(() -> {
            var local = http.post().uri(config.urlUsuarios()).header(HttpHeaders.AUTHORIZATION, bearer())
                    .contentType(MediaType.APPLICATION_JSON).body(corpo)
                    .retrieve().toBodilessEntity().getHeaders().getLocation();
            String caminho = local.getPath();
            return caminho.substring(caminho.lastIndexOf('/') + 1);
        });
    }

    public Optional<String> buscarPorEmail(String email) {
        return executar(() -> http.get()
                .uri(config.urlUsuarios() + "?exact=true&email={email}", email)
                .header(HttpHeaders.AUTHORIZATION, bearer())
                .retrieve().body(LISTA))
                .stream().map(u -> (String) u.get("id")).findFirst();
    }

    /** Usuário inativo não entra nem renova a sessão. */
    public void atualizar(String id, String nome, String email, boolean ativo) {
        put("/" + id, dados(nome, email, ativo));
        if (!ativo) {
            encerrarSessoes(id);
        }
    }

    /** Define uma senha provisória, encerra as sessões abertas e retira o bloqueio por tentativas. */
    public void redefinirSenha(String id, String senha) {
        put("/" + id + "/reset-password", credencial(senha));
        encerrarSessoes(id);
        executar(() -> http.delete().uri(config.urlAdmin() + "/attack-detection/brute-force/users/" + id)
                .header(HttpHeaders.AUTHORIZATION, bearer()).retrieve().toBodilessEntity());
    }

    /** @return identificadores, no Keycloak, dos aplicativos autenticadores do usuário; vazio se não ativou */
    public List<String> autenticadores(String id) {
        return executar(() -> http.get().uri(config.urlUsuarios() + "/" + id + "/credentials")
                .header(HttpHeaders.AUTHORIZATION, bearer()).retrieve().body(LISTA))
                .stream().filter(c -> TIPO_CODIGO.equals(c.get("type"))).map(c -> (String) c.get("id")).toList();
    }

    /** @return ids, no Keycloak, dos usuários com a verificação em duas etapas ativada */
    public Set<String> comVerificacao() {
        return executar(() -> http.get().uri(config.urlUsuarios() + "?briefRepresentation=false&max=1000")
                .header(HttpHeaders.AUTHORIZATION, bearer()).retrieve().body(LISTA))
                .stream().filter(u -> Boolean.TRUE.equals(u.get("totp"))).map(u -> (String) u.get("id"))
                .collect(Collectors.toSet());
    }

    /** Celular perdido ou trocado: volta ao login só com senha e encerra as sessões abertas nele. */
    public void removerVerificacao(String id) {
        for (String autenticador : autenticadores(id)) {
            executar(() -> http.delete().uri(config.urlUsuarios() + "/" + id + "/credentials/" + autenticador)
                    .header(HttpHeaders.AUTHORIZATION, bearer()).retrieve().toBodilessEntity());
        }
        encerrarSessoes(id);
    }

    public void excluir(String id) {
        executar(() -> http.delete().uri(config.urlUsuarios() + "/" + id)
                .header(HttpHeaders.AUTHORIZATION, bearer()).retrieve().toBodilessEntity());
    }

    private void encerrarSessoes(String id) {
        executar(() -> http.post().uri(config.urlUsuarios() + "/" + id + "/logout")
                .header(HttpHeaders.AUTHORIZATION, bearer()).retrieve().toBodilessEntity());
    }

    private void put(String caminho, Map<String, Object> corpo) {
        executar(() -> http.put().uri(config.urlUsuarios() + caminho).header(HttpHeaders.AUTHORIZATION, bearer())
                .contentType(MediaType.APPLICATION_JSON).body(corpo).retrieve().toBodilessEntity());
    }

    private static Map<String, Object> dados(String nome, String email, boolean ativo) {
        Map<String, Object> corpo = new HashMap<>();
        corpo.put("username", email);
        corpo.put("email", email);
        corpo.put("emailVerified", true);
        corpo.put("firstName", nome);
        corpo.put("enabled", ativo);
        return corpo;
    }

    private static Map<String, Object> credencial(String senha) {
        return Map.of("type", "password", "value", senha, "temporary", true);
    }

    private synchronized String bearer() {
        if (Instant.now().isAfter(tokenExpiraEm)) {
            var form = new LinkedMultiValueMap<String, String>();
            form.add("grant_type", "client_credentials");
            form.add("client_id", config.clientId());
            form.add("client_secret", config.clientSecret());
            Map<String, Object> resposta;
            try {
                resposta = http.post().uri(config.urlToken()).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .body(form).retrieve().body(OBJETO);
            } catch (HttpClientErrorException ex) {
                throw new KeycloakIndisponivelException(
                        "O Keycloak recusou a chave do backend. Execute keycloak/configurar.js", ex);
            }
            token = (String) resposta.get("access_token");
            // Renova um pouco antes de vencer
            tokenExpiraEm = Instant.now().plusSeconds(((Number) resposta.get("expires_in")).longValue() - 15);
        }
        return "Bearer " + token;
    }

    private static <T> T executar(Supplier<T> chamada) {
        try {
            return chamada.get();
        } catch (HttpClientErrorException.Conflict ex) {
            throw new ConflitoException("Já existe um usuário com este e-mail no Keycloak");
        } catch (HttpClientErrorException.BadRequest ex) {
            throw new RegraNegocioException("O Keycloak recusou os dados. Confira o nome, o e-mail e a senha: "
                    + "ela deve ter de 8 a 72 caracteres e ser diferente do e-mail");
        } catch (RestClientException ex) {
            throw new KeycloakIndisponivelException("Falha ao falar com o Keycloak: " + ex.getMessage(), ex);
        }
    }
}
