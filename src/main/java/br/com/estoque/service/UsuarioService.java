package br.com.estoque.service;

import br.com.estoque.domain.Perfil;
import br.com.estoque.domain.Usuario;
import br.com.estoque.dto.UsuarioDtos.UsuarioAtualizacaoRequest;
import br.com.estoque.dto.UsuarioDtos.UsuarioCriacaoRequest;
import br.com.estoque.dto.UsuarioDtos.UsuarioResponse;
import br.com.estoque.exception.ConflitoException;
import br.com.estoque.exception.RecursoNaoEncontradoException;
import br.com.estoque.exception.RegraNegocioException;
import br.com.estoque.repository.UsuarioRepository;
import br.com.estoque.security.KeycloakUsuarios;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class UsuarioService {

    private final UsuarioRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final KeycloakUsuarios keycloak;

    public UsuarioService(UsuarioRepository repository, PasswordEncoder passwordEncoder,
            KeycloakUsuarios keycloak) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.keycloak = keycloak;
    }

    public List<UsuarioResponse> listar() {
        return repository.findAll(Sort.by("nome")).stream().map(UsuarioResponse::from).toList();
    }

    public UsuarioResponse buscar(Long id) {
        return UsuarioResponse.from(obter(id));
    }

    /** A senha é provisória: o Keycloak pede a troca no primeiro acesso. */
    @Transactional
    public UsuarioResponse criar(UsuarioCriacaoRequest req) {
        String email = normalizarEmail(req.email());
        if (repository.existsByEmailIgnoreCase(email)) {
            throw new ConflitoException("Já existe um usuário com o e-mail '" + email + "'");
        }
        Usuario usuario = new Usuario(req.nome().trim(), email, passwordEncoder.encode(req.senha()), req.perfil());
        // Grava antes, para um erro do banco aparecer sem ter criado nada no Keycloak
        repository.saveAndFlush(usuario);
        String keycloakId = keycloak.criar(usuario.getNome(), email, true, req.senha());
        try {
            usuario.vincularKeycloak(keycloakId);
            repository.saveAndFlush(usuario);
        } catch (RuntimeException ex) {
            keycloak.excluir(keycloakId);
            throw ex;
        }
        return UsuarioResponse.from(usuario);
    }

    /**
     * @param idLogado quem está fazendo a alteração: ninguém pode inativar a si mesmo
     *                 nem tirar o próprio perfil de ADMIN.
     */
    @Transactional
    public UsuarioResponse atualizar(Long id, UsuarioAtualizacaoRequest req, Long idLogado) {
        Usuario usuario = obter(id);
        String email = normalizarEmail(req.email());
        if (repository.existsByEmailIgnoreCaseAndIdNot(email, id)) {
            throw new ConflitoException("Já existe um usuário com o e-mail '" + email + "'");
        }
        boolean continuaAdminAtivo = req.ativo() && req.perfil() == Perfil.ADMIN;
        if (id.equals(idLogado) && !continuaAdminAtivo) {
            throw new RegraNegocioException("Você não pode inativar a si mesmo nem remover o próprio perfil de ADMIN");
        }
        if (usuario.isAdminAtivo() && !continuaAdminAtivo
                && repository.countByPerfilAndAtivoTrue(Perfil.ADMIN) <= 1) {
            throw new RegraNegocioException("O sistema precisa de pelo menos um ADMIN ativo");
        }
        usuario.atualizar(req.nome().trim(), email, req.perfil(), req.ativo());
        repository.saveAndFlush(usuario);
        // Se o Keycloak falhar, a alteração no banco é desfeita
        if (usuario.getKeycloakId() != null) {
            keycloak.atualizar(usuario.getKeycloakId(), usuario.getNome(), email, usuario.isAtivo());
        }
        return UsuarioResponse.from(usuario);
    }

    /** Usado pelo ADMIN: define uma senha provisória, que o usuário troca no próximo acesso. */
    @Transactional
    public void redefinirSenha(Long id, String novaSenha) {
        Usuario usuario = obter(id);
        usuario.alterarSenha(passwordEncoder.encode(novaSenha));
        if (usuario.getKeycloakId() != null) {
            keycloak.redefinirSenha(usuario.getKeycloakId(), novaSenha);
        }
    }

    /** Senha do login antigo. No Keycloak, o próprio usuário troca a senha por lá. */
    @Transactional
    public void alterarMinhaSenha(Long idLogado, String senhaAtual, String novaSenha) {
        Usuario usuario = obter(idLogado);
        if (!passwordEncoder.matches(senhaAtual, usuario.getSenha())) {
            throw new RegraNegocioException("Senha atual incorreta");
        }
        usuario.alterarSenha(passwordEncoder.encode(novaSenha));
    }

    Usuario obter(Long id) {
        return repository.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Usuário", id));
    }

    private static String normalizarEmail(String email) {
        return email.trim().toLowerCase();
    }
}
