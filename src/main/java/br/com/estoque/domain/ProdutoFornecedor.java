package br.com.estoque.domain;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;

/** Fornecedor que vende um produto: preço da embalagem dele e quantas unidades vêm nela. */
@Entity
@Table(name = "produto_fornecedor")
public class ProdutoFornecedor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "produto_id", nullable = false, updatable = false)
    private Produto produto;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fornecedor_id", nullable = false, updatable = false)
    private Fornecedor fornecedor;

    /** Null: ainda sem preço, fica fora da comparação. */
    @Column(name = "preco_embalagem", precision = 12, scale = 2)
    private BigDecimal precoEmbalagem;

    @Column(name = "unidades_por_embalagem", nullable = false)
    private int unidadesPorEmbalagem;

    @Column(name = "preco_atualizado_em")
    private OffsetDateTime precoAtualizadoEm;

    protected ProdutoFornecedor() {
    }

    ProdutoFornecedor(Produto produto, Fornecedor fornecedor) {
        this.produto = produto;
        this.fornecedor = fornecedor;
    }

    void definirPreco(BigDecimal precoEmbalagem, int unidadesPorEmbalagem) {
        boolean mesmoPreco = precoEmbalagem == null ? this.precoEmbalagem == null
                : this.precoEmbalagem != null && precoEmbalagem.compareTo(this.precoEmbalagem) == 0;
        if (!mesmoPreco || (precoEmbalagem != null && unidadesPorEmbalagem != this.unidadesPorEmbalagem)) {
            this.precoAtualizadoEm = precoEmbalagem == null ? null : OffsetDateTime.now();
        }
        this.precoEmbalagem = precoEmbalagem;
        this.unidadesPorEmbalagem = unidadesPorEmbalagem;
    }

    /** Preço de uma unidade, com 4 casas: packs de tamanhos diferentes diferem em frações de centavo. */
    public BigDecimal getPrecoUnitario() {
        return precoEmbalagem == null ? null
                : precoEmbalagem.divide(BigDecimal.valueOf(unidadesPorEmbalagem), 4, RoundingMode.HALF_UP);
    }

    /** Dá para comprar dele e comparar: ativo e com preço. */
    public boolean isComparavel() {
        return fornecedor.isAtivo() && precoEmbalagem != null;
    }

    public Long getId() { return id; }
    public Produto getProduto() { return produto; }
    public Fornecedor getFornecedor() { return fornecedor; }
    public BigDecimal getPrecoEmbalagem() { return precoEmbalagem; }
    public int getUnidadesPorEmbalagem() { return unidadesPorEmbalagem; }
    public OffsetDateTime getPrecoAtualizadoEm() { return precoAtualizadoEm; }
}
