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

    public UsuarioService(UsuarioRepository repository, PasswordEncoder passwordEncoder) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
    }

    public List<UsuarioResponse> listar() {
        return repository.findAll(Sort.by("nome")).stream().map(UsuarioResponse::from).toList();
    }

    public UsuarioResponse buscar(Long id) {
        return UsuarioResponse.from(obter(id));
    }

    @Transactional
    public UsuarioResponse criar(UsuarioCriacaoRequest req) {
        String email = normalizarEmail(req.email());
        if (repository.existsByEmailIgnoreCase(email)) {
            throw new ConflitoException("Já existe um usuário com o e-mail '" + email + "'");
        }
        Usuario usuario = new Usuario(req.nome().trim(), email, passwordEncoder.encode(req.senha()), req.perfil());
        return UsuarioResponse.from(repository.save(usuario));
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
        return UsuarioResponse.from(usuario);
    }

    /** Usado pelo ADMIN para definir uma nova senha para outro usuário. */
    @Transactional
    public void redefinirSenha(Long id, String novaSenha) {
        obter(id).alterarSenha(passwordEncoder.encode(novaSenha));
    }

    /** Usado pelo próprio usuário: exige a senha atual. */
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
