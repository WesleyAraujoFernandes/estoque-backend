package br.com.estoque.service;

import br.com.estoque.domain.Movimentacao;
import br.com.estoque.domain.Produto;
import br.com.estoque.domain.TipoMovimentacao;
import br.com.estoque.dto.MovimentacaoDtos.CompraRequest;
import br.com.estoque.dto.MovimentacaoDtos.MovimentacaoAgrupadaResponse;
import br.com.estoque.dto.MovimentacaoDtos.MovimentacaoRequest;
import br.com.estoque.dto.MovimentacaoDtos.MovimentacaoResponse;
import br.com.estoque.dto.PageResponse;
import br.com.estoque.exception.RecursoNaoEncontradoException;
import br.com.estoque.exception.RegraNegocioException;
import br.com.estoque.repository.MovimentacaoRepository;
import br.com.estoque.repository.ProdutoRepository;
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
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class MovimentacaoService {

    private final MovimentacaoRepository movimentacaoRepository;
    private final ProdutoRepository produtoRepository;
    private final AlertaService alertaService;
    private final FornecedorService fornecedorService;
    private final ZoneId zona;

    public MovimentacaoService(MovimentacaoRepository movimentacaoRepository,
            ProdutoRepository produtoRepository,
            AlertaService alertaService,
            FornecedorService fornecedorService,
            @Value("${app.zona:America/Sao_Paulo}") String zona) {
        this.movimentacaoRepository = movimentacaoRepository;
        this.produtoRepository = produtoRepository;
        this.alertaService = alertaService;
        this.fornecedorService = fornecedorService;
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
        BigDecimal custo = req.custoUnitario();
        if (compra != null) {
            produto.atualizarPrecoDoFornecedor(compra);
            custo = compra.precoEmbalagem().divide(BigDecimal.valueOf(compra.unidadesPorEmbalagem()), 2,
                    RoundingMode.HALF_UP);
        }
        Movimentacao mov = registrar(produto, req.tipo(), req.quantidade(), custo,
                req.documento(), req.observacao(), compra);
        return MovimentacaoResponse.from(mov);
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
        return registrar(produto, tipo, quantidade, custoUnitario, documento, observacao, null);
    }

    private Movimentacao registrar(Produto produto, TipoMovimentacao tipo, int quantidade, BigDecimal custoUnitario,
            String documento, String observacao, Produto.Oferta compra) {
        int saldoAnterior = produto.getQuantidade();
        int saldoPosterior = produto.aplicarMovimentacao(tipo, quantidade);
        if (custoUnitario != null) {
            produto.atualizarCusto(custoUnitario);
        }
        Movimentacao mov = new Movimentacao(produto, tipo, quantidade, saldoAnterior, saldoPosterior,
                custoUnitario, documento, observacao);
        if (compra != null) {
            mov.registrarCompra(compra);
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
