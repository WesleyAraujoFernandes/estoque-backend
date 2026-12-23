package br.com.estoque.domain;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Registro imutável de cada alteração no saldo de um produto.
 */
@Entity
@Table(name = "movimentacao")
public class Movimentacao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "produto_id", nullable = false, updatable = false)
    private Produto produto;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private TipoMovimentacao tipo;

    @Column(nullable = false, updatable = false)
    private int quantidade;

    @Column(name = "saldo_anterior", nullable = false, updatable = false)
    private int saldoAnterior;

    @Column(name = "saldo_posterior", nullable = false, updatable = false)
    private int saldoPosterior;

    @Column(name = "custo_unitario", precision = 12, scale = 2, updatable = false)
    private BigDecimal custoUnitario;

    /** Custo do produto na hora da movimentação (custoUnitario é só o informado na entrada). */
    @Column(name = "custo_produto", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal custoProduto;

    /** Compra: de quem, preço pago na embalagem e unidades nela. Null quando a entrada não é compra. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fornecedor_id", updatable = false)
    private Fornecedor fornecedor;

    @Column(name = "preco_embalagem", precision = 12, scale = 2, updatable = false)
    private BigDecimal precoEmbalagem;

    @Column(name = "unidades_por_embalagem", updatable = false)
    private Integer unidadesPorEmbalagem;

    @Column(length = 60, updatable = false)
    private String documento;

    @Column(length = 500, updatable = false)
    private String observacao;

    @Column(name = "data_movimentacao", nullable = false, updatable = false)
    private OffsetDateTime dataMovimentacao;

    protected Movimentacao() {
    }

    public Movimentacao(Produto produto, TipoMovimentacao tipo, int quantidade, int saldoAnterior,
                        int saldoPosterior, BigDecimal custoUnitario, String documento, String observacao) {
        this.produto = produto;
        this.tipo = tipo;
        this.quantidade = quantidade;
        this.saldoAnterior = saldoAnterior;
        this.saldoPosterior = saldoPosterior;
        this.custoUnitario = custoUnitario;
        this.custoProduto = produto.getPrecoCusto();
        this.documento = documento;
        this.observacao = observacao;
    }

    /** Chamar antes de gravar: depois, a movimentação não muda. */
    public void registrarCompra(Produto.Oferta compra) {
        this.fornecedor = compra.fornecedor();
        this.precoEmbalagem = compra.precoEmbalagem();
        this.unidadesPorEmbalagem = compra.unidadesPorEmbalagem();
    }

    @PrePersist
    void prePersist() {
        if (dataMovimentacao == null) {
            dataMovimentacao = OffsetDateTime.now();
        }
    }

    public Long getId() { return id; }
    public Produto getProduto() { return produto; }
    public TipoMovimentacao getTipo() { return tipo; }
    public int getQuantidade() { return quantidade; }
    public int getSaldoAnterior() { return saldoAnterior; }
    public int getSaldoPosterior() { return saldoPosterior; }
    public BigDecimal getCustoUnitario() { return custoUnitario; }
    public BigDecimal getCustoProduto() { return custoProduto; }
    public Fornecedor getFornecedor() { return fornecedor; }
    public BigDecimal getPrecoEmbalagem() { return precoEmbalagem; }
    public Integer getUnidadesPorEmbalagem() { return unidadesPorEmbalagem; }
    public String getDocumento() { return documento; }
    public String getObservacao() { return observacao; }
    public OffsetDateTime getDataMovimentacao() { return dataMovimentacao; }
}
