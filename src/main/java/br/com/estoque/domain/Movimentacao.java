package br.com.estoque.domain;

import br.com.estoque.exception.RegraNegocioException;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Registro de cada alteração no saldo de um produto. Não muda depois de gravado; a compra só pode ser
 * marcada como cancelada (o saldo é acertado por outra movimentação).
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

    /** Custo do produto antes desta entrada. Null se ela não informou custo ou é anterior à V20. */
    @Column(name = "custo_anterior", precision = 12, scale = 2, updatable = false)
    private BigDecimal custoAnterior;

    /** Preço do fornecedor no cadastro antes desta compra. Unidades null: ele ainda não era do produto. */
    @Column(name = "preco_embalagem_anterior", precision = 12, scale = 2, updatable = false)
    private BigDecimal precoEmbalagemAnterior;

    @Column(name = "unidades_anterior", updatable = false)
    private Integer unidadesAnterior;

    @Column(name = "cancelada_em")
    private OffsetDateTime canceladaEm;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cancelada_por_id")
    private Usuario canceladaPor;

    @Column(name = "motivo_cancelamento", length = 500)
    private String motivoCancelamento;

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

    /** Chamar antes de gravar. */
    public void guardarCustoAnterior(BigDecimal custoAnterior) {
        this.custoAnterior = custoAnterior;
    }

    /** Chamar antes de gravar. A oferta anterior é a do cadastro; null se o fornecedor não era do produto. */
    public void registrarCompra(Produto.Oferta compra, Produto.Oferta anterior) {
        if (anterior != null) {
            this.precoEmbalagemAnterior = anterior.precoEmbalagem();
            this.unidadesAnterior = anterior.unidadesPorEmbalagem();
        }
        this.fornecedor = compra.fornecedor();
        this.precoEmbalagem = compra.precoEmbalagem();
        this.unidadesPorEmbalagem = compra.unidadesPorEmbalagem();
    }

    public void cancelarCompra(String motivo, Usuario usuario) {
        if (fornecedor == null) {
            throw new RegraNegocioException("Só compras podem ser canceladas. Para corrigir o saldo, registre um ajuste");
        }
        if (isCancelada()) {
            throw new RegraNegocioException("Esta compra já foi cancelada");
        }
        this.motivoCancelamento = motivo.trim();
        this.canceladaPor = usuario;
        this.canceladaEm = OffsetDateTime.now();
    }

    public boolean isCancelada() {
        return canceladaEm != null;
    }

    /** Oferta gravada nesta compra. */
    public Produto.Oferta getOferta() {
        return new Produto.Oferta(fornecedor, precoEmbalagem, unidadesPorEmbalagem);
    }

    /** Oferta do cadastro antes desta compra; null se o fornecedor ainda não era do produto. */
    public Produto.Oferta getOfertaAnterior() {
        return unidadesAnterior == null ? null : new Produto.Oferta(fornecedor, precoEmbalagemAnterior, unidadesAnterior);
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
    public BigDecimal getCustoAnterior() { return custoAnterior; }
    public OffsetDateTime getCanceladaEm() { return canceladaEm; }
    public Usuario getCanceladaPor() { return canceladaPor; }
    public String getMotivoCancelamento() { return motivoCancelamento; }
    public String getDocumento() { return documento; }
    public String getObservacao() { return observacao; }
    public OffsetDateTime getDataMovimentacao() { return dataMovimentacao; }
}
