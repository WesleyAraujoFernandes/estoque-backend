package br.com.estoque.security;

import br.com.estoque.domain.Perfil;
import br.com.estoque.domain.Usuario;
import br.com.estoque.repository.UsuarioRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Na primeira subida (tabela de usuários vazia) cria um ADMIN com os dados de
 * app.admin.*,
 * para que seja possível fazer o primeiro login e cadastrar os demais usuários.
 */
@Component
@Order(10) // antes do VinculoKeycloakRunner
public class AdminInicialRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminInicialRunner.class);

    private final UsuarioRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final String nome;
    private final String email;
    private final String senha;

    public AdminInicialRunner(UsuarioRepository repository, PasswordEncoder passwordEncoder,
            @Value("${app.admin.nome}") String nome,
            @Value("${app.admin.email}") String email,
            @Value("${app.admin.senha}") String senha) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.nome = nome;
        this.email = email;
        this.senha = senha;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (repository.count() > 0) {
            return;
        }
        repository.save(new Usuario(nome, email.trim().toLowerCase(), passwordEncoder.encode(senha), Perfil.ADMIN));
        log.warn("Nenhum usuário encontrado: criado o administrador '{}'. Troque a senha após o primeiro login.",
                email);
    }
}
