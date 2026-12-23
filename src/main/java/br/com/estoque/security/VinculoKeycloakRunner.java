package br.com.estoque.security;

import br.com.estoque.domain.Usuario;
import br.com.estoque.exception.KeycloakIndisponivelException;
import br.com.estoque.repository.UsuarioRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * Ao subir, leva para o Keycloak os usuários que ainda não estão lá. O administrador inicial
 * recebe app.admin.senha como senha provisória; os demais ficam sem senha até um ADMIN definir
 * uma na tela de usuários (o hash antigo não pode ser convertido).
 * Sem o Keycloak no ar, a API sobe assim mesmo e tenta de novo a cada minuto.
 */
@Component
@Order(100)
public class VinculoKeycloakRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(VinculoKeycloakRunner.class);

    private final UsuarioRepository repository;
    private final KeycloakUsuarios keycloak;
    private final String emailAdmin;
    private final String senhaAdmin;

    public VinculoKeycloakRunner(UsuarioRepository repository, KeycloakUsuarios keycloak,
            @Value("${app.admin.email}") String emailAdmin,
            @Value("${app.admin.senha}") String senhaAdmin) {
        this.repository = repository;
        this.keycloak = keycloak;
        this.emailAdmin = emailAdmin.trim();
        this.senhaAdmin = senhaAdmin;
    }

    @Override
    public void run(ApplicationArguments args) {
        vincularPendentes();
    }

    /** Depois que todos têm vínculo, é só uma consulta que não devolve nada. */
    @Scheduled(initialDelay = 1, fixedDelay = 1, timeUnit = TimeUnit.MINUTES)
    void vincularPendentes() {
        for (Usuario usuario : repository.findByKeycloakIdIsNull()) {
            try {
                usuario.vincularKeycloak(keycloak.buscarPorEmail(usuario.getEmail()).orElseGet(() -> criar(usuario)));
                repository.save(usuario);
                log.info("Usuário {} vinculado ao Keycloak", usuario.getId());
            } catch (KeycloakIndisponivelException ex) {
                log.warn("Usuários ainda não levados para o Keycloak: {}", ex.getMessage());
                return;
            } catch (RuntimeException ex) {
                log.warn("Usuário {} não vinculado ao Keycloak: {}", usuario.getId(), ex.getMessage());
            }
        }
    }

    private String criar(Usuario usuario) {
        String senha = usuario.getEmail().equalsIgnoreCase(emailAdmin) ? senhaAdmin : null;
        return keycloak.criar(usuario.getNome(), usuario.getEmail(), usuario.isAtivo(), senha);
    }
}
