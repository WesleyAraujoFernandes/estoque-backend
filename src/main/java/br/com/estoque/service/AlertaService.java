package br.com.estoque.service;

import br.com.estoque.domain.Alerta;
import br.com.estoque.domain.AlertaUsuario;
import br.com.estoque.domain.ImportanciaAlerta;
import br.com.estoque.domain.Produto;
import br.com.estoque.dto.AlertaDtos.AlertaResponse;
import br.com.estoque.dto.AlertaDtos.ConfiguracaoRequest;
import br.com.estoque.dto.AlertaDtos.Ordem;
import br.com.estoque.dto.AlertaDtos.Situacao;
import br.com.estoque.dto.PageResponse;
import br.com.estoque.exception.RecursoNaoEncontradoException;
import br.com.estoque.exception.RegraNegocioException;
import br.com.estoque.repository.AlertaRepository;
import br.com.estoque.repository.AlertaUsuarioRepository;
import br.com.estoque.repository.ProdutoRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Alertas de estoque: mantidos junto com o saldo, mostrados no login e administrados no módulo de alertas. */
@Service
@Transactional(readOnly = true)
public class AlertaService {

    private final AlertaRepository alertaRepository;
    private final AlertaUsuarioRepository marcacaoRepository;
    private final ProdutoRepository produtoRepository;
    private final ZoneId zona;

    public AlertaService(AlertaRepository alertaRepository, AlertaUsuarioRepository marcacaoRepository,
                         ProdutoRepository produtoRepository,
                         @Value("${app.zona:America/Sao_Paulo}") String zona) {
        this.alertaRepository = alertaRepository;
        this.marcacaoRepository = marcacaoRepository;
        this.produtoRepository = produtoRepository;
        this.zona = ZoneId.of(zona);
    }

    public record Filtro(String busca, ImportanciaAlerta importancia, Situacao situacao, Boolean ativo) {
    }

    // ---------- Manutenção automática ----------

    /**
     * Abre, atualiza ou encerra o alerta do produto. Chamar na mesma transação em que mudam o saldo, o estoque
     * mínimo ou o status do produto, com o produto travado (findByIdParaAtualizacao).
     */
    @Transactional
    public void sincronizar(Produto produto) {
        sincronizar(produto, alertaRepository.findByProdutoId(produto.getId()).orElse(null), OffsetDateTime.now());
    }

    /** Confere todos os produtos (na subida da API: produtos anteriores aos alertas ou alterados direto no banco). */
    @Transactional
    public void sincronizarTodos() {
        // Trava antes de ler os alertas: a API já atende requisições enquanto isto roda.
        List<Produto> produtos = produtoRepository.findAllParaAtualizacao();
        Map<Long, Alerta> porProduto = alertaRepository.findAll().stream()
                .collect(Collectors.toMap(a -> a.getProduto().getId(), Function.identity()));
        OffsetDateTime agora = OffsetDateTime.now();
        for (Produto p : produtos) {
            sincronizar(p, porProduto.get(p.getId()), agora);
        }
    }

    private void sincronizar(Produto produto, Alerta alerta, OffsetDateTime agora) {
        ImportanciaAlerta atual = produto.isAtivo()
                ? ImportanciaAlerta.de(produto.getQuantidade(), produto.getEstoqueMinimo())
                : null;
        if (alerta == null) {
            if (atual != null) {
                alertaRepository.save(new Alerta(produto, atual, agora));
            }
        } else if (alerta.atualizar(atual, agora)) {
            marcacaoRepository.limpar(alerta.getId());
        }
    }

    // ---------- Pop-up do login ----------

    /** O que mostrar no login: não descartados pelo usuário e já na hora, pela periodicidade. */
    public List<AlertaResponse> pendentes(Long usuarioId) {
        List<Alerta> alertas = alertaRepository.findNaoDescartados(usuarioId);
        Map<Long, AlertaUsuario> marcacoes = marcacoes(usuarioId, alertas);
        LocalDate hoje = LocalDate.now(zona);
        return alertas.stream()
                .filter(a -> a.getPeriodicidade().deveExibir(diaDaExibicao(marcacoes.get(a.getId())), hoje))
                .map(a -> AlertaResponse.from(a, null))
                .toList();
    }

    @Transactional
    public void registrarExibicao(Long usuarioId, Collection<Long> ids) {
        marcacaoRepository.registrarExibicao(usuarioId, ids);
    }

    /** Ids inexistentes ou já resolvidos são ignorados. */
    @Transactional
    public void descartar(Long usuarioId, Collection<Long> ids) {
        marcacaoRepository.descartar(usuarioId, ids);
    }

    // ---------- Módulo de alertas ----------

    public PageResponse<AlertaResponse> listar(Filtro f, Ordem ordem, Sort.Direction direcao, Pageable pagina,
                                               Long usuarioId) {
        Specification<Alerta> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (f.busca() != null && !f.busca().isBlank()) {
                String like = "%" + f.busca().trim().toLowerCase() + "%";
                ps.add(cb.or(
                        cb.like(cb.lower(root.get("produto").<String>get("nome")), like),
                        cb.like(cb.lower(root.get("produto").<String>get("sku")), like)));
            }
            if (f.importancia() != null) {
                ps.add(cb.equal(root.get("importancia"), f.importancia()));
            }
            if (f.situacao() != null) {
                ps.add(f.situacao() == Situacao.ABERTO
                        ? cb.isNull(root.get("encerradoEm"))
                        : cb.isNotNull(root.get("encerradoEm")));
            }
            if (f.ativo() != null) {
                ps.add(cb.equal(root.get("ativo"), f.ativo()));
            }
            return cb.and(ps.toArray(Predicate[]::new));
        };
        // Empate na importância: o mais recente primeiro. O id deixa a paginação estável.
        Sort sort = ordem == Ordem.DATA
                ? Sort.by(direcao, "criadoEm")
                : Sort.by(direcao, "importancia").and(Sort.by(Sort.Direction.DESC, "criadoEm"));
        var page = alertaRepository.findAll(spec, PageRequest.of(pagina.getPageNumber(), pagina.getPageSize(),
                sort.and(Sort.by(Sort.Direction.DESC, "id"))));
        Map<Long, AlertaUsuario> marcacoes = marcacoes(usuarioId, page.getContent());
        return PageResponse.of(page, a -> resposta(a, marcacoes.get(a.getId())));
    }

    /** Liga/desliga o alerta e define a periodicidade. Vale para todos os usuários. */
    @Transactional
    public AlertaResponse configurar(Long id, ConfiguracaoRequest req, Long usuarioId) {
        Alerta alerta = obter(id);
        alerta.configurar(req.ativo(), req.periodicidade());
        return resposta(alerta, marcacoes(usuarioId, List.of(alerta)).get(id));
    }

    /** Desfaz o descarte do próprio usuário: o alerta volta a aparecer no próximo login dele. */
    @Transactional
    public AlertaResponse restaurar(Long id, Long usuarioId) {
        Alerta alerta = obter(id);
        if (!alerta.isAberto()) {
            throw new RegraNegocioException("Este alerta já foi resolvido.");
        }
        marcacaoRepository.restaurar(id, usuarioId);
        return resposta(alerta, null);
    }

    // ---------- Apoio ----------

    private Alerta obter(Long id) {
        return alertaRepository.findWithProdutoById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Alerta", id));
    }

    private Map<Long, AlertaUsuario> marcacoes(Long usuarioId, List<Alerta> alertas) {
        if (alertas.isEmpty()) {
            return Map.of();
        }
        return marcacaoRepository.findByUsuarioIdAndAlertaIdIn(usuarioId, alertas.stream().map(Alerta::getId).toList())
                .stream()
                .collect(Collectors.toMap(AlertaUsuario::getAlertaId, Function.identity()));
    }

    private LocalDate diaDaExibicao(AlertaUsuario m) {
        return m == null || m.getExibidoEm() == null ? null : m.getExibidoEm().atZoneSameInstant(zona).toLocalDate();
    }

    private static AlertaResponse resposta(Alerta a, AlertaUsuario m) {
        // O descarte só tem sentido com o alerta aberto; se reabrir, volta a aparecer.
        return AlertaResponse.from(a, m == null || !a.isAberto() ? null : m.getDescartadoEm());
    }
}
