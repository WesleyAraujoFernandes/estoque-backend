package br.com.estoque.service;

import br.com.estoque.domain.Acao;
import br.com.estoque.domain.Modulo;
import br.com.estoque.domain.Perfil;
import br.com.estoque.domain.Permissao;
import br.com.estoque.dto.PerfilDtos.PerfilRequest;
import br.com.estoque.dto.PerfilDtos.PerfilResponse;
import br.com.estoque.exception.ConflitoException;
import br.com.estoque.exception.RecursoNaoEncontradoException;
import br.com.estoque.exception.RegraNegocioException;
import br.com.estoque.repository.PerfilRepository;
import br.com.estoque.repository.UsuarioRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class PerfilService {

    private final PerfilRepository repository;
    private final UsuarioRepository usuarioRepository;

    public PerfilService(PerfilRepository repository, UsuarioRepository usuarioRepository) {
        this.repository = repository;
        this.usuarioRepository = usuarioRepository;
    }

    public List<PerfilResponse> listar() {
        Map<Long, Long> usuarios = usuarioRepository.contarPorPerfil().stream()
                .collect(Collectors.toMap(l -> (Long) l[0], l -> (Long) l[1]));
        return repository.findAllByOrderByAdminDescNomeAsc().stream()
                .map(p -> PerfilResponse.from(p, usuarios.getOrDefault(p.getId(), 0L)))
                .toList();
    }

    public PerfilResponse buscar(Long id) {
        return resposta(obter(id));
    }

    @Transactional
    public PerfilResponse criar(PerfilRequest req) {
        String nome = req.nome().trim();
        if (repository.existsByNomeIgnoreCase(nome)) {
            throw nomeEmUso(nome);
        }
        Perfil perfil = new Perfil(nome, descricao(req), permissoes(req.permissoes()));
        return PerfilResponse.from(repository.save(perfil), 0);
    }

    /** Vale na próxima requisição de cada usuário do perfil. */
    @Transactional
    public PerfilResponse atualizar(Long id, PerfilRequest req) {
        Perfil perfil = obterEditavel(id);
        String nome = req.nome().trim();
        if (repository.existsByNomeIgnoreCaseAndIdNot(nome, id)) {
            throw nomeEmUso(nome);
        }
        perfil.atualizar(nome, descricao(req), permissoes(req.permissoes()));
        return resposta(perfil);
    }

    @Transactional
    public void excluir(Long id) {
        Perfil perfil = obterEditavel(id);
        long usuarios = usuarioRepository.countByPerfilId(id);
        if (usuarios > 0) {
            throw new ConflitoException("O perfil '" + perfil.getNome() + "' é usado por " + usuarios
                    + (usuarios == 1 ? " usuário" : " usuários") + ". Troque o perfil antes de excluir");
        }
        repository.delete(perfil);
    }

    Perfil obter(Long id) {
        return repository.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Perfil", id));
    }

    private Perfil obterEditavel(Long id) {
        Perfil perfil = obter(id);
        if (perfil.isAdmin()) {
            throw new RegraNegocioException("O perfil de administrador tem sempre acesso total e não pode ser alterado");
        }
        return perfil;
    }

    private PerfilResponse resposta(Perfil perfil) {
        return PerfilResponse.from(perfil, usuarioRepository.countByPerfilId(perfil.getId()));
    }

    private static Set<Permissao> permissoes(Map<Modulo, Set<Acao>> pedidas) {
        Set<Permissao> permissoes = new HashSet<>();
        pedidas.forEach((modulo, acoes) -> {
            if (acoes == null || acoes.isEmpty()) {
                return;
            }
            if (!modulo.getAcoes().containsAll(acoes)) {
                throw new RegraNegocioException("Há uma ação que não existe no módulo '" + modulo.getNome() + "'");
            }
            if (!acoes.contains(Acao.CONSULTAR)) {
                throw new RegraNegocioException(
                        "No módulo '" + modulo.getNome() + "', libere também a consulta");
            }
            acoes.forEach(a -> permissoes.add(new Permissao(modulo, a)));
        });
        return permissoes;
    }

    private static String descricao(PerfilRequest req) {
        return req.descricao() == null || req.descricao().isBlank() ? null : req.descricao().trim();
    }

    private static ConflitoException nomeEmUso(String nome) {
        return new ConflitoException("Já existe um perfil com o nome '" + nome + "'");
    }
}
