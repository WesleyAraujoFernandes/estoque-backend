package br.com.estoque.service;

import br.com.estoque.domain.Movimentacao;
import br.com.estoque.domain.Produto;
import br.com.estoque.domain.TipoMovimentacao;
import br.com.estoque.dto.MovimentacaoDtos.CancelamentoCompraResponse;
import br.com.estoque.dto.MovimentacaoDtos.CompraRequest;
import br.com.estoque.dto.MovimentacaoDtos.MovimentacaoAgrupadaResponse;
import br.com.estoque.dto.MovimentacaoDtos.MovimentacaoRequest;
import br.com.estoque.dto.MovimentacaoDtos.MovimentacaoResponse;
import br.com.estoque.dto.PageResponse;
import br.com.estoque.exception.RecursoNaoEncontradoException;
import br.com.estoque.exception.RegraNegocioException;
import br.com.estoque.repository.MovimentacaoRepository;
import br.com.estoque.repository.ProdutoRepository;
import br.com.estoque.repository.UsuarioRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class MovimentacaoService {

    private final MovimentacaoRepository movimentacaoRepository;
    private final ProdutoRepository produtoRepository;
    private final AlertaService alertaService;
    private final FornecedorService fornecedorService;
    private final UsuarioRepository usuarioRepository;
    private final ZoneId zona;

    public MovimentacaoService(MovimentacaoRepository movimentacaoRepository,
            ProdutoRepository produtoRepository,
            AlertaService alertaService,
            FornecedorService fornecedorService,
            UsuarioRepository usuarioRepository,
            @Value("${app.zona:America/Sao_Paulo}") String zona) {
        this.movimentacaoRepository = movimentacaoRepository;
        this.produtoRepository = produtoRepository;
        this.alertaService = alertaService;
        this.fornecedorService = fornecedorService;
        this.usuarioRepository = usuarioRepository;
        this.zona = ZoneId.of(zona);
    }

    /**
     * Registra uma movimentação travando o produto para evitar condição de corrida
     * no saldo.
     */
    @Transactional
    public MovimentacaoResponse movimentar(MovimentacaoRequest req) {
        Produto produto = produtoRepository.findByIdParaAtualizacao(req.produtoId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Produto", req.produtoId()));

        if (req.tipo() == TipoMovimentacao.AJUSTE && (req.observacao() == null || req.observacao().isBlank())) {
            throw new RegraNegocioException("Informe o motivo do ajuste no campo observação");
        }
        if (req.custoUnitario() != null && req.tipo() != TipoMovimentacao.ENTRADA) {
            throw new RegraNegocioException("Custo unitário só pode ser informado em entradas");
        }

        Produto.Oferta compra = validarCompra(req);
        Produto.Oferta anterior = null;
        BigDecimal custo = req.custoUnitario();
        if (compra != null) {
            anterior = produto.getOferta(compra.fornecedor().getId());
            produto.atualizarPrecoDoFornecedor(compra);
            custo = compra.precoEmbalagem().divide(BigDecimal.valueOf(compra.unidadesPorEmbalagem()), 2,
                    RoundingMode.HALF_UP);
        }
        Movimentacao mov = registrar(produto, req.tipo(), req.quantidade(), custo,
                req.documento(), req.observacao(), compra, anterior);
        return MovimentacaoResponse.from(mov);
    }

    /**
     * Cancela uma compra: marca a entrada, tira os itens do estoque com uma saída de estorno e desfaz o
     * custo e o preço do fornecedor, se ainda forem os desta compra.
     */
    @Transactional
    public CancelamentoCompraResponse cancelarCompra(Long id, String motivo, Long usuarioId) {
        // Trava o produto antes de ler a compra: dois cancelamentos simultâneos não passam os dois
        Produto produto = movimentacaoRepository.buscarProdutoId(id)
                .flatMap(produtoRepository::findByIdParaAtualizacao)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Movimentação", id));
        Movimentacao compra = movimentacaoRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Movimentação", id));

        compra.cancelarCompra(motivo, usuarioRepository.getReferenceById(usuarioId));
        if (compra.getQuantidade() > produto.getQuantidade()) {
            throw new RegraNegocioException("Não dá para retirar " + compra.getQuantidade() + " do estoque: o saldo é "
                    + produto.getQuantidade() + ". Se a compra foi lançada errada, registre antes a compra certa");
        }

        List<Movimentacao> entradas = movimentacaoRepository
                .findByProdutoIdAndCustoUnitarioIsNotNullOrderByIdDesc(produto.getId());
        boolean conferir = false;

        BigDecimal custoRestaurado = null;
        if (igual(produto.getPrecoCusto(), compra.getCustoUnitario()) && ultimaValida(compra, entradas)) {
            Movimentacao origem = primeiraCancelada(compra, entradas,
                    (nova, velha) -> igual(nova.getCustoAnterior(), velha.getCustoUnitario()));
            if (origem.getCustoAnterior() == null) {
                conferir = true;
            } else if (!igual(origem.getCustoAnterior(), produto.getPrecoCusto())) {
                custoRestaurado = origem.getCustoAnterior();
                produto.atualizarCusto(custoRestaurado);
            }
        }

        boolean precoRestaurado = false;
        Long fornecedorId = compra.getFornecedor().getId();
        List<Movimentacao> doFornecedor = entradas.stream()
                .filter(m -> m.getFornecedor() != null && m.getFornecedor().getId().equals(fornecedorId)).toList();
        if (compra.getOferta().mesmoPreco(produto.getOferta(fornecedorId)) && ultimaValida(compra, doFornecedor)) {
            Movimentacao origem = primeiraCancelada(compra, doFornecedor,
                    (nova, velha) -> velha.getOferta().mesmoPreco(nova.getOfertaAnterior()));
            if (origem.getCustoAnterior() == null) {
                conferir = true;
            } else if (!compra.getOferta().mesmoPreco(origem.getOfertaAnterior())) {
                produto.restaurarPrecoDoFornecedor(fornecedorId, origem.getOfertaAnterior());
                precoRestaurado = true;
            }
        }

        String observacao = "Cancelamento da compra nº " + id + ": " + motivo.trim();
        Movimentacao estorno = registrar(produto, TipoMovimentacao.SAIDA, compra.getQuantidade(), null,
                "Estorno compra nº " + id, observacao.substring(0, Math.min(observacao.length(), 500)));
        return new CancelamentoCompraResponse(MovimentacaoResponse.from(compra), estorno.getSaldoAnterior(),
                estorno.getSaldoPosterior(), custoRestaurado, precoRestaurado, conferir);
    }

    /** Nenhuma entrada posterior, ainda válida, definiu o valor depois desta compra. */
    private static boolean ultimaValida(Movimentacao compra, List<Movimentacao> entradas) {
        return entradas.stream().noneMatch(m -> m.getId() > compra.getId() && !m.isCancelada());
    }

    /**
     * De onde tirar o valor a restaurar. Se o que havia antes desta compra veio de outra já cancelada,
     * volta até a primeira da sequência, para não restaurar o valor de uma compra cancelada.
     */
    private static Movimentacao primeiraCancelada(Movimentacao compra, List<Movimentacao> entradas,
            BiPredicate<Movimentacao, Movimentacao> veioDe) {
        Movimentacao origem = compra;
        for (Movimentacao m : entradas) {
            if (m.getId() >= compra.getId()) {
                continue;
            }
            // Sem valor anterior (antes da V20) não há como voltar mais: vale o que estava no cadastro
            if (!m.isCancelada() || m.getCustoAnterior() == null || !veioDe.test(origem, m)) {
                break;
            }
            origem = m;
        }
        return origem;
    }

    private static boolean igual(BigDecimal a, BigDecimal b) {
        return a != null && b != null && a.compareTo(b) == 0;
    }

    private Produto.Oferta validarCompra(MovimentacaoRequest req) {
        CompraRequest c = req.compra();
        if (c == null) {
            return null;
        }
        if (req.tipo() != TipoMovimentacao.ENTRADA) {
            throw new RegraNegocioException("Fornecedor só pode ser informado em entradas");
        }
        if (req.custoUnitario() != null) {
            throw new RegraNegocioException("Na compra, o custo unitário é calculado pelo preço da embalagem");
        }
        if (req.quantidade() % c.unidadesPorEmbalagem() != 0) {
            throw new RegraNegocioException("A quantidade deve fechar embalagens inteiras de "
                    + c.unidadesPorEmbalagem() + " unidades");
        }
        return new Produto.Oferta(fornecedorService.obter(c.fornecedorId()), c.precoEmbalagem(),
                c.unidadesPorEmbalagem());
    }

    /**
     * Aplica a movimentação a um produto já carregado na transação atual.
     * Usado também pelo cadastro de produto (estoque inicial).
     */
    @Transactional
    Movimentacao registrar(Produto produto, TipoMovimentacao tipo, int quantidade, BigDecimal custoUnitario,
            String documento, String observacao) {
        return registrar(produto, tipo, quantidade, custoUnitario, documento, observacao, null, null);
    }

    private Movimentacao registrar(Produto produto, TipoMovimentacao tipo, int quantidade, BigDecimal custoUnitario,
            String documento, String observacao, Produto.Oferta compra, Produto.Oferta ofertaAnterior) {
        int saldoAnterior = produto.getQuantidade();
        int saldoPosterior = produto.aplicarMovimentacao(tipo, quantidade);
        BigDecimal custoAnterior = produto.getPrecoCusto();
        if (custoUnitario != null) {
            produto.atualizarCusto(custoUnitario);
        }
        Movimentacao mov = new Movimentacao(produto, tipo, quantidade, saldoAnterior, saldoPosterior,
                custoUnitario, documento, observacao);
        if (custoUnitario != null) {
            mov.guardarCustoAnterior(custoAnterior);
        }
        if (compra != null) {
            mov.registrarCompra(compra, ofertaAnterior);
        }
        mov = movimentacaoRepository.save(mov);
        alertaService.sincronizar(produto);
        return mov;
    }

    public PageResponse<MovimentacaoResponse> listar(Long produtoId, TipoMovimentacao tipo,
            LocalDate dataInicio, LocalDate dataFim, Pageable pageable) {
        validarPeriodo(dataInicio, dataFim);
        Specification<Movimentacao> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (produtoId != null) {
                ps.add(cb.equal(root.get("produto").get("id"), produtoId));
            }
            if (tipo != null) {
                ps.add(cb.equal(root.get("tipo"), tipo));
            }
            if (dataInicio != null) {
                ps.add(cb.greaterThanOrEqualTo(root.<OffsetDateTime>get("dataMovimentacao"), inicioDoDia(dataInicio)));
            }
            if (dataFim != null) {
                ps.add(cb.lessThan(root.<OffsetDateTime>get("dataMovimentacao"), inicioDoDia(dataFim.plusDays(1))));
            }
            return cb.and(ps.toArray(Predicate[]::new));
        };
        return PageResponse.of(movimentacaoRepository.findAll(spec, pageable), MovimentacaoResponse::from);
    }

    /** Uma linha por dia, produto e tipo. A ordem é fixa: a ordenação pedida na página é ignorada. */
    public PageResponse<MovimentacaoAgrupadaResponse> listarAgrupadas(Long produtoId, TipoMovimentacao tipo,
            LocalDate dataInicio, LocalDate dataFim, Pageable pageable) {
        validarPeriodo(dataInicio, dataFim);
        var grupos = movimentacaoRepository.agrupar(produtoId, tipo == null ? null : tipo.name(),
                inicioDoDia(dataInicio == null ? LocalDate.of(1900, 1, 1) : dataInicio),
                inicioDoDia(dataFim == null ? LocalDate.of(9999, 1, 1) : dataFim.plusDays(1)),
                zona.getId(), PageRequest.of(pageable.getPageNumber(), pageable.getPageSize()));
        List<Long> sozinhas = grupos.stream().filter(g -> g.getMovimentacoes() == 1)
                .map(MovimentacaoRepository.Grupo::getUltimoId).toList();
        Map<Long, MovimentacaoResponse> unicas = movimentacaoRepository.findByIdIn(sozinhas).stream()
                .map(MovimentacaoResponse::from)
                .collect(Collectors.toMap(MovimentacaoResponse::id, m -> m));
        return PageResponse.of(grupos, g -> new MovimentacaoAgrupadaResponse(g.getDia(), g.getProdutoId(),
                g.getProdutoSku(), g.getProdutoNome(), TipoMovimentacao.valueOf(g.getTipo()), g.getMovimentacoes(),
                g.getVariacao(), g.getPrimeira(), g.getUltima(),
                g.getMovimentacoes() == 1 ? unicas.get(g.getUltimoId()) : null));
    }

    private static void validarPeriodo(LocalDate dataInicio, LocalDate dataFim) {
        if (dataInicio != null && dataFim != null && dataFim.isBefore(dataInicio)) {
            throw new RegraNegocioException("Data final não pode ser anterior à data inicial");
        }
    }

    public MovimentacaoResponse buscar(Long id) {
        return movimentacaoRepository.findById(id)
                .map(MovimentacaoResponse::from)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Movimentação", id));
    }

    public long contarHoje() {
        return movimentacaoRepository.countByDataMovimentacaoGreaterThanEqual(inicioDoDia(LocalDate.now(zona)));
    }

    private OffsetDateTime inicioDoDia(LocalDate data) {
        return data.atStartOfDay(zona).toOffsetDateTime();
    }
}
