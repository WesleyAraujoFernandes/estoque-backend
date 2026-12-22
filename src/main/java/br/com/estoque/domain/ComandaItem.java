package br.com.estoque.domain;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** Item lançado numa comanda. Cancelar não apaga: marca como cancelado (fica no histórico). */
@Entity
@Table(name = "comanda_item")
public class ComandaItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "comanda_id", nullable = false, updatable = false)
    private Comanda comanda;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "produto_id", nullable = false, updatable = false)
    private Produto produto;

    /** Aumenta quando o mesmo produto é lançado de novo (ver Comanda.lancarItem). */
    @Column(nullable = false)
    private int quantidade;

    /** Preço de venda no momento do lançamento. */
    @Column(name = "preco_unitario", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal precoUnitario;

    /** Custo do produto no fechamento, quando o estoque é baixado; null antes disso. */
    @Column(name = "custo_unitario", precision = 12, scale = 2)
    private BigDecimal custoUnitario;

    /** Observações de cada lançamento somado ficam juntas, separadas por "; ". */
    @Column(length = 200)
    private String observacao;

    @Column(name = "lancado_em", nullable = false, updatable = false)
    private OffsetDateTime lancadoEm;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lancado_por_id", updatable = false)
    private Usuario lancadoPor;

    @Column(nullable = false)
    private boolean cancelado;

    @Column(name = "cancelado_em")
    private OffsetDateTime canceladoEm;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cancelado_por_id")
    private Usuario canceladoPor;

    @OneToMany(mappedBy = "item", cascade = CascadeType.ALL)
    @OrderBy("id")
    private List<ComandaItemAlteracao> alteracoes = new ArrayList<>();

    protected ComandaItem() {
    }

    ComandaItem(Comanda comanda, Produto produto, int quantidade, BigDecimal precoUnitario,
                String observacao, Usuario lancadoPor) {
        this.comanda = comanda;
        this.produto = produto;
        this.quantidade = quantidade;
        this.precoUnitario = precoUnitario;
        this.observacao = observacao;
        this.lancadoPor = lancadoPor;
        this.lancadoEm = OffsetDateTime.now();
    }

    /** Cada produto ocupa uma só linha ativa na comanda. */
    boolean ehDoProduto(Produto produto) {
        return !cancelado && Objects.equals(this.produto.getId(), produto.getId());
    }

    /**
     * Novo lançamento do mesmo produto: soma a quantidade (mantendo o preço do primeiro lançamento)
     * e acrescenta a observação, se for nova.
     */
    void somarLancamento(int quantidade, String observacao, Usuario usuario) {
        alterarQuantidade(this.quantidade + quantidade, usuario);
        if (observacao != null && (this.observacao == null || !this.observacao.contains(observacao))) {
            String junta = this.observacao == null ? observacao : this.observacao + "; " + observacao;
            this.observacao = junta.length() > 200 ? junta.substring(0, 200) : junta;
        }
    }

    /** Muda a quantidade (botões + e −) e registra quem mudou. */
    void alterarQuantidade(int novaQuantidade, Usuario usuario) {
        if (novaQuantidade <= 0) {
            throw new IllegalArgumentException("Quantidade deve ser maior que zero");
        }
        alteracoes.add(new ComandaItemAlteracao(this, this.quantidade, novaQuantidade, usuario));
        this.quantidade = novaQuantidade;
    }

    void registrarCusto() {
        this.custoUnitario = produto.getPrecoCusto();
    }

    void cancelar(Usuario usuario) {
        this.cancelado = true;
        this.canceladoEm = OffsetDateTime.now();
        this.canceladoPor = usuario;
    }

    public BigDecimal getTotal() {
        return precoUnitario.multiply(BigDecimal.valueOf(quantidade));
    }

    public Long getId() { return id; }
    public Comanda getComanda() { return comanda; }
    public Produto getProduto() { return produto; }
    public int getQuantidade() { return quantidade; }
    public BigDecimal getPrecoUnitario() { return precoUnitario; }
    public BigDecimal getCustoUnitario() { return custoUnitario; }
    public String getObservacao() { return observacao; }
    public OffsetDateTime getLancadoEm() { return lancadoEm; }
    public Usuario getLancadoPor() { return lancadoPor; }
    public boolean isCancelado() { return cancelado; }
    public OffsetDateTime getCanceladoEm() { return canceladoEm; }
    public Usuario getCanceladoPor() { return canceladoPor; }
    public List<ComandaItemAlteracao> getAlteracoes() { return Collections.unmodifiableList(alteracoes); }
}
