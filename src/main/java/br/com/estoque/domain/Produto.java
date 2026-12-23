package br.com.estoque.domain;

import br.com.estoque.exception.RegraNegocioException;
import jakarta.persistence.*;
import org.hibernate.annotations.BatchSize;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Entity
@Table(name = "produto")
public class Produto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50, unique = true)
    private String sku;

    @Column(nullable = false, length = 150)
    private String nome;

    @Column(length = 1000)
    private String descricao;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private UnidadeMedida unidade;

    @Column(name = "preco_custo", nullable = false, precision = 12, scale = 2)
    private BigDecimal precoCusto = BigDecimal.ZERO;

    @Column(name = "preco_venda", nullable = false, precision = 12, scale = 2)
    private BigDecimal precoVenda = BigDecimal.ZERO;

    /** Saldo atual. Só é alterado por movimentações. */
    @Column(nullable = false)
    private int quantidade = 0;

    @Column(name = "estoque_minimo", nullable = false)
    private int estoqueMinimo = 0;

    /** Até quanto repor quando chegar no mínimo. Opcional; se informado, maior que o mínimo. */
    @Column(name = "estoque_ideal")
    private Integer estoqueIdeal;

    @Column(nullable = false)
    private boolean ativo = true;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "categoria_id", nullable = false)
    private Categoria categoria;

    @OneToMany(mappedBy = "produto", cascade = CascadeType.ALL, orphanRemoval = true)
    @BatchSize(size = 100)
    private List<ProdutoFornecedor> fornecedores = new ArrayList<>();

    @Version
    @Column(nullable = false)
    private Long versao;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private OffsetDateTime criadoEm;

    @Column(name = "atualizado_em", nullable = false)
    private OffsetDateTime atualizadoEm;

    protected Produto() {
    }

    public Produto(String sku, String nome) {
        this.sku = sku;
        this.nome = nome;
    }

    @PrePersist
    void prePersist() {
        criadoEm = OffsetDateTime.now();
        atualizadoEm = criadoEm;
    }

    @PreUpdate
    void preUpdate() {
        atualizadoEm = OffsetDateTime.now();
    }

    public void atualizarDados(String sku, String nome, String descricao, UnidadeMedida unidade,
                               BigDecimal precoCusto, BigDecimal precoVenda, int estoqueMinimo,
                               Categoria categoria) {
        this.sku = sku;
        this.nome = nome;
        this.descricao = descricao;
        this.unidade = unidade;
        this.precoCusto = precoCusto;
        this.precoVenda = precoVenda;
        this.estoqueMinimo = estoqueMinimo;
        this.categoria = categoria;
    }

    /** Quanto um fornecedor cobra: preço da embalagem (null se ainda não se sabe) e unidades nela. */
    public record Oferta(Fornecedor fornecedor, BigDecimal precoEmbalagem, int unidadesPorEmbalagem) {

        public boolean mesmoPreco(Oferta outra) {
            return outra != null && unidadesPorEmbalagem == outra.unidadesPorEmbalagem
                    && (precoEmbalagem == null ? outra.precoEmbalagem == null
                    : outra.precoEmbalagem != null && precoEmbalagem.compareTo(outra.precoEmbalagem) == 0);
        }
    }

    /** Troca a lista de fornecedores pela informada, mantendo a data do preço dos que não mudaram. */
    public void definirFornecedores(List<Oferta> ofertas) {
        Set<Long> ids = new HashSet<>();
        for (Oferta o : ofertas) {
            if (!ids.add(o.fornecedor().getId())) {
                throw new RegraNegocioException("O fornecedor " + o.fornecedor().getNome() + " aparece mais de uma vez");
            }
            if (!o.fornecedor().isAtivo() && doFornecedor(o.fornecedor().getId()) == null) {
                throw new RegraNegocioException("Fornecedor inativo não pode ser vinculado ao produto");
            }
        }
        fornecedores.removeIf(pf -> !ids.contains(pf.getFornecedor().getId()));
        for (Oferta o : ofertas) {
            ProdutoFornecedor pf = doFornecedor(o.fornecedor().getId());
            if (pf == null) {
                pf = new ProdutoFornecedor(this, o.fornecedor());
                fornecedores.add(pf);
            }
            pf.definirPreco(o.precoEmbalagem(), o.unidadesPorEmbalagem());
        }
    }

    /** O preço pago passa a ser o do cadastro desse fornecedor, que entra na lista se ainda não estava. */
    public void atualizarPrecoDoFornecedor(Oferta compra) {
        if (!compra.fornecedor().isAtivo()) {
            throw new RegraNegocioException("Fornecedor inativo não pode ser usado em compras");
        }
        ProdutoFornecedor pf = doFornecedor(compra.fornecedor().getId());
        if (pf == null) {
            pf = new ProdutoFornecedor(this, compra.fornecedor());
            fornecedores.add(pf);
        }
        pf.definirPreco(compra.precoEmbalagem(), compra.unidadesPorEmbalagem());
    }

    /** Preço do fornecedor no cadastro; null se ele não é deste produto. */
    public Oferta getOferta(Long fornecedorId) {
        ProdutoFornecedor pf = doFornecedor(fornecedorId);
        return pf == null ? null : new Oferta(pf.getFornecedor(), pf.getPrecoEmbalagem(), pf.getUnidadesPorEmbalagem());
    }

    /** Desfaz o que uma compra mudou: volta ao preço anterior ou, se não havia, tira o fornecedor da lista. */
    public void restaurarPrecoDoFornecedor(Long fornecedorId, Oferta anterior) {
        ProdutoFornecedor pf = doFornecedor(fornecedorId);
        if (anterior == null) {
            fornecedores.remove(pf);
        } else {
            pf.definirPreco(anterior.precoEmbalagem(), anterior.unidadesPorEmbalagem());
        }
    }

    private ProdutoFornecedor doFornecedor(Long fornecedorId) {
        return fornecedores.stream().filter(pf -> pf.getFornecedor().getId().equals(fornecedorId))
                .findFirst().orElse(null);
    }

    /** Do mais barato por unidade para o mais caro; os sem preço e os inativos vão para o fim, por nome. */
    public List<ProdutoFornecedor> getFornecedoresPorPreco() {
        return fornecedores.stream()
                .sorted(Comparator.comparing((ProdutoFornecedor pf) -> !pf.isComparavel())
                        .thenComparing(pf -> pf.isComparavel() ? pf.getPrecoUnitario() : BigDecimal.ZERO)
                        .thenComparing(pf -> pf.getFornecedor().getNome(), String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    /**
     * Aplica uma movimentação ao saldo e devolve o novo saldo.
     */
    public int aplicarMovimentacao(TipoMovimentacao tipo, int qtd) {
        if (!ativo) {
            throw new RegraNegocioException("Produto inativo não pode ser movimentado");
        }
        int novoSaldo = switch (tipo) {
            case ENTRADA -> {
                if (qtd <= 0) throw new RegraNegocioException("Quantidade de entrada deve ser maior que zero");
                yield quantidade + qtd;
            }
            case SAIDA -> {
                if (qtd <= 0) throw new RegraNegocioException("Quantidade de saída deve ser maior que zero");
                if (qtd > quantidade) {
                    throw new RegraNegocioException(
                            "Estoque insuficiente para " + sku + ": saldo " + quantidade + ", solicitado " + qtd);
                }
                yield quantidade - qtd;
            }
            case AJUSTE -> {
                if (qtd < 0) throw new RegraNegocioException("Quantidade ajustada não pode ser negativa");
                yield qtd;
            }
        };
        this.quantidade = novoSaldo;
        return novoSaldo;
    }

    /** Precisa de reposição: saldo no mínimo ou abaixo. */
    public boolean isAbaixoDoMinimo() {
        return quantidade <= estoqueMinimo;
    }

    /** Chamar depois de atualizarDados (compara com o mínimo já atualizado). */
    public void definirEstoqueIdeal(Integer estoqueIdeal) {
        if (estoqueIdeal != null && estoqueIdeal <= estoqueMinimo) {
            throw new RegraNegocioException("O estoque ideal deve ser maior que o estoque mínimo ("
                    + estoqueMinimo + ")");
        }
        this.estoqueIdeal = estoqueIdeal;
    }

    /**
     * Quanto comprar para voltar ao estoque ideal. Só quando precisa de reposição e há estoque ideal;
     * saldo negativo não acontece (movimentações não deixam), mas conta como zero.
     */
    public Integer getSugestaoReposicao() {
        if (!isAbaixoDoMinimo() || estoqueIdeal == null) {
            return null;
        }
        return estoqueIdeal - Math.max(quantidade, 0);
    }

    public Integer getEstoqueIdeal() { return estoqueIdeal; }

    public void atualizarCusto(BigDecimal custo) { this.precoCusto = custo; }
    public void inativar() { this.ativo = false; }
    public void ativar() { this.ativo = true; }

    public Long getId() { return id; }
    public String getSku() { return sku; }
    public String getNome() { return nome; }
    public String getDescricao() { return descricao; }
    public UnidadeMedida getUnidade() { return unidade; }
    public BigDecimal getPrecoCusto() { return precoCusto; }
    public BigDecimal getPrecoVenda() { return precoVenda; }
    public int getQuantidade() { return quantidade; }
    public int getEstoqueMinimo() { return estoqueMinimo; }
    public boolean isAtivo() { return ativo; }
    public Categoria getCategoria() { return categoria; }
    public Long getVersao() { return versao; }
    public OffsetDateTime getCriadoEm() { return criadoEm; }
    public OffsetDateTime getAtualizadoEm() { return atualizadoEm; }
}
