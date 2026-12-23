package br.com.estoque.security;

import br.com.estoque.domain.Usuario;
import br.com.estoque.repository.PerfilRepository;
import br.com.estoque.repository.UsuarioRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Na primeira subida (tabela de usuários vazia) cria um ADMIN com os dados de
 * app.admin.*
 * (a senha provisória é dada pelo VinculoKeycloakRunner), para que seja possível fazer o primeiro login e cadastrar os demais usuários.
 */
@Component
@Order(10) // antes do VinculoKeycloakRunner
public class AdminInicialRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminInicialRunner.class);

    private final UsuarioRepository repository;
    private final PerfilRepository perfilRepository;
    private final String nome;
    private final String email;

    public AdminInicialRunner(UsuarioRepository repository,
            PerfilRepository perfilRepository,
            @Value("${app.admin.nome}") String nome,
            @Value("${app.admin.email}") String email) {
        this.repository = repository;
        this.perfilRepository = perfilRepository;
        this.nome = nome;
        this.email = email;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (repository.count() > 0) {
            return;
        }
        repository.save(new Usuario(nome, email.trim().toLowerCase(),
                perfilRepository.findByAdminTrue().orElseThrow()));
        log.warn("Nenhum usuário encontrado: criado o administrador '{}'. No primeiro acesso, o Keycloak pede a troca da senha.",
                email);
    }
}
