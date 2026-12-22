package br.com.estoque.service;

import br.com.estoque.domain.Categoria;
import br.com.estoque.domain.Fornecedor;
import br.com.estoque.domain.Produto;
import br.com.estoque.domain.TipoMovimentacao;
import br.com.estoque.dto.DashboardResumo;
import br.com.estoque.dto.PageResponse;
import br.com.estoque.dto.ProdutoDtos.ProdutoRequest;
import br.com.estoque.dto.ProdutoDtos.ProdutoResponse;
import br.com.estoque.exception.ConflitoException;
import br.com.estoque.exception.RecursoNaoEncontradoException;
import br.com.estoque.exception.RegraNegocioException;
import br.com.estoque.repository.ProdutoRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class ProdutoService {

    private final ProdutoRepository produtoRepository;
    private final CategoriaService categoriaService;
    private final FornecedorService fornecedorService;
    private final MovimentacaoService movimentacaoService;
    private final AlertaService alertaService;

    public ProdutoService(ProdutoRepository produtoRepository, CategoriaService categoriaService,
            FornecedorService fornecedorService, MovimentacaoService movimentacaoService,
            AlertaService alertaService) {
        this.produtoRepository = produtoRepository;
        this.categoriaService = categoriaService;
        this.fornecedorService = fornecedorService;
        this.movimentacaoService = movimentacaoService;
        this.alertaService = alertaService;
    }

    public record Filtro(String busca, Long categoriaId, Long fornecedorId, Boolean ativo, Boolean abaixoDoMinimo) {
    }

    public PageResponse<ProdutoResponse> listar(Filtro f, Pageable pageable) {
        Specification<Produto> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (f.busca() != null && !f.busca().isBlank()) {
                String like = "%" + f.busca().trim().toLowerCase() + "%";
                ps.add(cb.or(
                        cb.like(cb.lower(root.<String>get("nome")), like),
                        cb.like(cb.lower(root.<String>get("sku")), like)));
            }
            if (f.categoriaId() != null) {
                ps.add(cb.equal(root.get("categoria").get("id"), f.categoriaId()));
            }
            if (f.fornecedorId() != null) {
                ps.add(cb.equal(root.get("fornecedor").get("id"), f.fornecedorId()));
            }
            if (f.ativo() != null) {
                ps.add(cb.equal(root.get("ativo"), f.ativo()));
            }
            if (Boolean.TRUE.equals(f.abaixoDoMinimo())) {
                ps.add(cb.le(root.<Integer>get("quantidade"), root.<Integer>get("estoqueMinimo")));
            }
            return cb.and(ps.toArray(Predicate[]::new));
        };
        return PageResponse.of(produtoRepository.findAll(spec, pageable), ProdutoResponse::from);
    }

    public ProdutoResponse buscar(Long id) {
        return produtoRepository.findWithRelacionamentosById(id)
                .map(ProdutoResponse::from)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Produto", id));
    }

    @Transactional
    public ProdutoResponse criar(ProdutoRequest req) {
        String sku = normalizarSku(req.sku());
        if (produtoRepository.existsBySkuIgnoreCase(sku)) {
            throw new ConflitoException("Já existe um produto com o SKU " + sku);
        }
        Produto produto = new Produto(sku, req.nome().trim());
        aplicarDados(produto, sku, req);
        produto = produtoRepository.save(produto);

        if (req.estoqueInicial() != null && req.estoqueInicial() > 0) {
            movimentacaoService.registrar(produto, TipoMovimentacao.ENTRADA, req.estoqueInicial(),
                    null, null, "Estoque inicial");
        } else {
            alertaService.sincronizar(produto); // sem saldo inicial, já nasce sem estoque
        }
        produtoRepository.flush(); // garante versão/datas atualizadas na resposta
        return ProdutoResponse.from(produto);
    }

    /** Atualiza o cadastro. O saldo NÃO é alterado aqui — use movimentações. */
    @Transactional
    public ProdutoResponse atualizar(Long id, ProdutoRequest req) {
        Produto produto = obterParaAtualizar(id);
        String sku = normalizarSku(req.sku());
        if (produtoRepository.existsBySkuIgnoreCaseAndIdNot(sku, id)) {
            throw new ConflitoException("Já existe um produto com o SKU " + sku);
        }
        aplicarDados(produto, sku, req);
        alertaService.sincronizar(produto); // o estoque mínimo pode ter mudado
        produtoRepository.flush();
        return ProdutoResponse.from(produto);
    }

    @Transactional
    public ProdutoResponse alterarStatus(Long id, boolean ativo) {
        Produto produto = obterParaAtualizar(id);
        if (ativo) {
            produto.ativar();
        } else {
            produto.inativar();
        }
        alertaService.sincronizar(produto);
        produtoRepository.flush();
        return ProdutoResponse.from(produto);
    }

    public DashboardResumo resumo() {
        return new DashboardResumo(
                produtoRepository.contarAtivos(),
                produtoRepository.contarAbaixoDoMinimo(),
                produtoRepository.contarSemEstoque(),
                produtoRepository.valorTotalEmEstoque(),
                movimentacaoService.contarHoje());
    }

    private void aplicarDados(Produto produto, String sku, ProdutoRequest req) {
        Categoria categoria = categoriaService.obter(req.categoriaId());
        Fornecedor fornecedor = null;
        if (req.fornecedorId() != null) {
            fornecedor = fornecedorService.obter(req.fornecedorId());
            boolean trocouFornecedor = produto.getFornecedor() == null
                    || !produto.getFornecedor().getId().equals(fornecedor.getId());
            if (!fornecedor.isAtivo() && trocouFornecedor) {
                throw new RegraNegocioException("Fornecedor inativo não pode ser vinculado ao produto");
            }
        }
        produto.atualizarDados(sku, req.nome().trim(), req.descricao(), req.unidade(),
                req.precoCusto(), req.precoVenda(), req.estoqueMinimo(), categoria, fornecedor);
        produto.definirEstoqueIdeal(req.estoqueIdeal());
    }

    /**
     * Do mais crítico para o menos: zerados primeiro, depois pela proporção saldo/mínimo, depois pelo nome.
     */
    public static final Comparator<Produto> ORDEM_REPOSICAO = Comparator.comparing((Produto p) -> p.getQuantidade() > 0)
            .thenComparingDouble(p -> p.getEstoqueMinimo() == 0 ? 1.0 : (double) p.getQuantidade() / p.getEstoqueMinimo())
            .thenComparing(Produto::getNome, String.CASE_INSENSITIVE_ORDER);

    /** Produtos ativos que precisam de reposição (saldo no mínimo ou abaixo), do mais crítico para o menos. */
    public List<ProdutoResponse> reposicao() {
        return produtoRepository.findParaReposicao().stream()
                .sorted(ORDEM_REPOSICAO)
                .map(ProdutoResponse::from)
                .toList();
    }

    /** Trava o produto, como as movimentações: o alerta é acertado pelo saldo atual, sem disputar com uma venda. */
    private Produto obterParaAtualizar(Long id) {
        return produtoRepository.findByIdParaAtualizacao(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Produto", id));
    }

    private static String normalizarSku(String sku) {
        return sku.trim().toUpperCase();
    }
}
