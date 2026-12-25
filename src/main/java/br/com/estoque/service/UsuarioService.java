package br.com.estoque.service;

import br.com.estoque.domain.Garcom;
import br.com.estoque.domain.Perfil;
import br.com.estoque.domain.Usuario;
import br.com.estoque.dto.UsuarioDtos.UsuarioAtualizacaoRequest;
import br.com.estoque.dto.UsuarioDtos.UsuarioCriacaoRequest;
import br.com.estoque.dto.UsuarioDtos.UsuarioLogadoResponse;
import br.com.estoque.dto.UsuarioDtos.UsuarioResponse;
import br.com.estoque.dto.UsuarioDtos.VerificacaoResponse;
import br.com.estoque.exception.ConflitoException;
import br.com.estoque.exception.RecursoNaoEncontradoException;
import br.com.estoque.exception.RegraNegocioException;
import br.com.estoque.repository.GarcomRepository;
import br.com.estoque.repository.PerfilRepository;
import br.com.estoque.repository.UsuarioRepository;
import br.com.estoque.security.KeycloakUsuarios;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

@Service
@Transactional(readOnly = true)
public class UsuarioService {

    private final UsuarioRepository repository;
    private final PerfilRepository perfilRepository;
    private final KeycloakUsuarios keycloak;
    private final GarcomRepository garcomRepository;

    public UsuarioService(UsuarioRepository repository, PerfilRepository perfilRepository,
                          KeycloakUsuarios keycloak, GarcomRepository garcomRepository) {
        this.repository = repository;
        this.perfilRepository = perfilRepository;
        this.keycloak = keycloak;
        this.garcomRepository = garcomRepository;
    }

    public List<UsuarioResponse> listar() {
        return repository.findAll(Sort.by("nome")).stream().map(UsuarioResponse::from).toList();
    }

    public UsuarioResponse buscar(Long id) {
        return UsuarioResponse.from(obter(id));
    }

    public UsuarioLogadoResponse logado(Long id) {
        return UsuarioLogadoResponse.from(obter(id));
    }

    @Transactional
    public void escolherModo(Long id, boolean escuro) {
        obter(id).escolherModo(escuro);
    }

    /** A senha é provisória: o Keycloak pede a troca no primeiro acesso. */
    @Transactional
    public UsuarioResponse criar(UsuarioCriacaoRequest req) {
        String email = normalizarEmail(req.email());
        if (repository.existsByEmailIgnoreCase(email)) {
            throw new ConflitoException("Já existe um usuário com o e-mail '" + email + "'");
        }
        Usuario usuario = new Usuario(req.nome().trim(), email, perfil(req.perfilId()));
        usuario.ligarGarcom(garcom(req.garcomId(), null));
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
     *                 nem tirar o próprio perfil de administrador.
     */
    @Transactional
    public UsuarioResponse atualizar(Long id, UsuarioAtualizacaoRequest req, Long idLogado) {
        Usuario usuario = obter(id);
        String email = normalizarEmail(req.email());
        if (repository.existsByEmailIgnoreCaseAndIdNot(email, id)) {
            throw new ConflitoException("Já existe um usuário com o e-mail '" + email + "'");
        }
        Perfil perfil = perfil(req.perfilId());
        Garcom garcom = garcom(req.garcomId(), id);
        boolean continuaAdminAtivo = req.ativo() && perfil.isAdmin();
        if (id.equals(idLogado) && !continuaAdminAtivo) {
            throw new RegraNegocioException(
                    "Você não pode inativar a si mesmo nem remover o próprio perfil de administrador");
        }
        if (usuario.isAdminAtivo() && !continuaAdminAtivo
                && repository.countByPerfilAdminTrueAndAtivoTrue() <= 1) {
            throw new RegraNegocioException("O sistema precisa de pelo menos um administrador ativo");
        }
        usuario.atualizar(req.nome().trim(), email, perfil, req.ativo());
        usuario.ligarGarcom(garcom);
        repository.saveAndFlush(usuario);
        // Se o Keycloak falhar, a alteração no banco é desfeita
        if (usuario.getKeycloakId() != null) {
            keycloak.atualizar(usuario.getKeycloakId(), usuario.getNome(), email, usuario.isAtivo());
        }
        return UsuarioResponse.from(usuario);
    }

    /** Usado pelo ADMIN: define uma senha provisória, que o usuário troca no próximo acesso. */
    public void redefinirSenha(Long id, String novaSenha) {
        keycloak.redefinirSenha(keycloakId(obter(id)), novaSenha);
    }

    /** Ativar e desativar é na página do Keycloak, que pede a senha de novo. */
    public VerificacaoResponse verificacao(Long id) {
        List<String> autenticadores = keycloak.autenticadores(keycloakId(obter(id)));
        return new VerificacaoResponse(!autenticadores.isEmpty(), autenticadores.stream().findFirst().orElse(null));
    }

    /** @return ids dos usuários com a verificação em duas etapas ativada */
    public List<Long> comVerificacao() {
        Set<String> ativados = keycloak.comVerificacao();
        return repository.findAll().stream()
                .filter(u -> u.getKeycloakId() != null && ativados.contains(u.getKeycloakId()))
                .map(Usuario::getId).toList();
    }

    /** Usado pelo ADMIN quando a pessoa perdeu ou trocou o celular. */
    public void removerVerificacao(Long id, Long idLogado) {
        if (id.equals(idLogado)) {
            // Por aqui não há nova confirmação da senha
            throw new RegraNegocioException("Para desativar a sua, use Verificação em duas etapas no menu do usuário");
        }
        keycloak.removerVerificacao(keycloakId(obter(id)));
    }

    private static String keycloakId(Usuario usuario) {
        if (usuario.getKeycloakId() == null) {
            throw new RegraNegocioException("Este usuário ainda não foi levado para o Keycloak. Tente de novo em 1 minuto");
        }
        return usuario.getKeycloakId();
    }

    Usuario obter(Long id) {
        return repository.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Usuário", id));
    }

    private Perfil perfil(Long id) {
        return perfilRepository.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Perfil", id));
    }

    /** @param usuarioId quem vai ficar com o garçom; null para um usuário novo */
    private Garcom garcom(Long id, Long usuarioId) {
        if (id == null) {
            return null;
        }
        Garcom garcom = garcomRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Garçom", id));
        repository.findByGarcomId(id).filter(u -> !u.getId().equals(usuarioId)).ifPresent(u -> {
            throw new ConflitoException("O garçom " + garcom.getNome() + " já usa o login de " + u.getNome());
        });
        return garcom;
    }

    private static String normalizarEmail(String email) {
        return email.trim().toLowerCase();
    }
}
