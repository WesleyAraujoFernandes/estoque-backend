package br.com.estoque.domain;

import br.com.estoque.exception.RegraNegocioException;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.*;

/**
 * Comanda de atendimento (balcão ou mesa). Os itens ficam só na comanda enquanto ela está aberta;
 * o estoque é baixado no fechamento.
 */
@Entity
@Table(name = "comanda")
public class Comanda {

    /** Taxa de serviço opcional: 10% sobre o subtotal dos itens. */
    public static final BigDecimal PERCENTUAL_TAXA_SERVICO = new BigDecimal("0.10");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private int numero;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10, updatable = false)
    private TipoComanda tipo = TipoComanda.MESA;

    @Column(length = 20)
    private String mesa;

    @Column(length = 100)
    private String cliente;

    @Column(length = 500)
    private String observacao;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatusComanda status = StatusComanda.ABERTA;

    @Column(precision = 12, scale = 2)
    private BigDecimal subtotal;

    @Column(name = "taxa_servico", precision = 12, scale = 2)
    private BigDecimal taxaServico;

    @Column(precision = 12, scale = 2)
    private BigDecimal desconto;

    @Column(precision = 12, scale = 2)
    private BigDecimal total;

    @Column(precision = 12, scale = 2)
    private BigDecimal troco;

    private Integer pessoas;

    @Column(name = "motivo_cancelamento", length = 500)
    private String motivoCancelamento;

    @Column(name = "aberta_em", nullable = false, updatable = false)
    private OffsetDateTime abertaEm;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "aberta_por_id", updatable = false)
    private Usuario abertaPor;

    /** Abertura, pedido ou visita do garçom, o que for mais recente. */
    @Column(name = "ultimo_atendimento_em", nullable = false)
    private OffsetDateTime ultimoAtendimentoEm;

    @Column(name = "encerrada_em")
    private OffsetDateTime encerradaEm;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "encerrada_por_id")
    private Usuario encerradaPor;

    @Column(name = "cancelada_em")
    private OffsetDateTime canceladaEm;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cancelada_por_id")
    private Usuario canceladaPor;

    /** Quem atende a mesa. Null em venda de balcão e em comandas anteriores ao cadastro de garçons. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "garcom_id")
    private Garcom garcom;

    @Enumerated(EnumType.STRING)
    @Column(name = "comissao_turno", length = 10)
    private Turno comissaoTurno;

    @Column(name = "comissao_data")
    private LocalDate comissaoData;

    @Column(name = "comissao_percentual", precision = 5, scale = 2)
    private BigDecimal comissaoPercentual;

    /** Zero se o cliente não pagou a taxa de serviço. */
    @Column(name = "comissao_valor", precision = 12, scale = 2)
    private BigDecimal comissaoValor;

    /** Pedido do garçom para que a conta seja fechada; nulo se não houve ou se foi desfeito. */
    @Column(name = "fechamento_solicitado_em")
    private OffsetDateTime fechamentoSolicitadoEm;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fechamento_solicitado_por_id")
    private Usuario fechamentoSolicitadoPor;

    /** Evita que dois atendentes fechem ou alterem a mesma comanda ao mesmo tempo. */
    @Version
    private Long versao;

    @OneToMany(mappedBy = "comanda", cascade = CascadeType.ALL)
    @OrderBy("id")
    private List<ComandaItem> itens = new ArrayList<>();

    @OneToMany(mappedBy = "comanda", cascade = CascadeType.ALL)
    @OrderBy("id")
    private List<ComandaPagamento> pagamentos = new ArrayList<>();

    protected Comanda() {
    }

    public Comanda(int numero, String mesa, String cliente, String observacao, Garcom garcom,
                   Usuario abertaPor) {
        this.numero = numero;
        this.mesa = mesa;
        this.cliente = cliente;
        this.observacao = observacao;
        this.garcom = garcom;
        this.abertaPor = abertaPor;
        this.abertaEm = OffsetDateTime.now();
        this.ultimoAtendimentoEm = abertaEm;
    }

    /**
     * Venda de balcão: lance os itens e feche (sem taxa de serviço) antes de gravar.
     * O número vem de uma sequência própria (Balcão 1, 2, 3...).
     */
    public static Comanda vendaBalcao(int numero, String cliente, Usuario vendedor) {
        Comanda c = new Comanda(numero, null, cliente, null, null, vendedor);
        c.tipo = TipoComanda.BALCAO;
        return c;
    }

    /** "Comanda 12" ou "Balcão 7": vai no documento das movimentações de estoque. */
    public String getDocumento() {
        return (tipo == TipoComanda.BALCAO ? "Balcão " : "Comanda ") + numero;
    }

    /** "comanda 12" ou "venda de balcão 7", para mensagens. */
    public String getDescricao() {
        return (tipo == TipoComanda.BALCAO ? "venda de balcão " : "comanda ") + numero;
    }

    public void atualizarIdentificacao(int numero, String mesa, String cliente, String observacao,
                                       Garcom garcom) {
        exigirAberta();
        this.numero = numero;
        this.mesa = mesa;
        this.cliente = cliente;
        this.observacao = observacao;
        this.garcom = garcom;
    }

    /** O garçom foi à mesa, mesmo sem pedido novo: o tempo sem atendimento volta a zero. */
    public void registrarAtendimento() {
        exigirAberta();
        this.ultimoAtendimentoEm = OffsetDateTime.now();
    }

    /** Pedir de novo não muda o horário: vale o tempo de espera do cliente. Conta como atendimento. */
    public void solicitarFechamento(Usuario usuario) {
        exigirAberta();
        if (itensAtivos().isEmpty()) {
            throw new RegraNegocioException("A comanda não tem itens para fechar");
        }
        if (fechamentoSolicitadoEm == null) {
            fechamentoSolicitadoEm = OffsetDateTime.now();
            fechamentoSolicitadoPor = usuario;
        }
        registrarAtendimento();
    }

    public void desfazerSolicitacaoDeFechamento() {
        exigirAberta();
        fechamentoSolicitadoEm = null;
        fechamentoSolicitadoPor = null;
    }

    /** Sem itens não há conta a fechar. */
    private void aposCancelarItem() {
        if (itensAtivos().isEmpty()) {
            desfazerSolicitacaoDeFechamento();
        }
    }

    /**
     * Lança um produto. Cada produto ocupa uma só linha: se ele já está na comanda, a quantidade
     * é somada na linha existente (com o preço do primeiro lançamento) e a observação, se houver,
     * é acrescentada à da linha.
     */
    public ComandaItem lancarItem(Produto produto, int quantidade, String observacao, Usuario usuario) {
        exigirAberta();
        if (quantidade <= 0) {
            throw new RegraNegocioException("Quantidade deve ser maior que zero");
        }
        if (!produto.isAtivo()) {
            throw new RegraNegocioException("Produto " + produto.getNome() + " está inativo e não pode ser vendido");
        }
        Optional<ComandaItem> existente = itens.stream().filter(i -> i.ehDoProduto(produto)).findFirst();
        if (existente.isPresent()) {
            existente.get().somarLancamento(quantidade, observacao, usuario);
            registrarAtendimento();
            return existente.get();
        }
        ComandaItem item = new ComandaItem(this, produto, quantidade, produto.getPrecoVenda(), observacao, usuario);
        itens.add(item);
        registrarAtendimento();
        return item;
    }

    public void cancelarItem(Long itemId, Usuario usuario) {
        exigirAberta();
        itemAtivo(itemId).cancelar(usuario);
        aposCancelarItem();
    }

    /**
     * Botões + e − da linha: soma `delta` à quantidade. Se chegar a zero, o item é cancelado
     * (fica no histórico como cancelado). Só o aumento conta como atendimento: diminuir é correção.
     */
    public void alterarQuantidadeItem(Long itemId, int delta, Usuario usuario) {
        exigirAberta();
        if (delta == 0) {
            throw new RegraNegocioException("Informe quanto aumentar ou diminuir");
        }
        ComandaItem item = itemAtivo(itemId);
        int nova = item.getQuantidade() + delta;
        if (nova < 0) {
            throw new RegraNegocioException("O item tem só " + item.getQuantidade() + ". Não dá para diminuir " + (-delta) + ".");
        }
        if (nova > 9999) {
            throw new RegraNegocioException("Quantidade muito alta");
        }
        if (nova == 0) {
            item.cancelar(usuario);
            aposCancelarItem();
        } else {
            item.alterarQuantidade(nova, usuario);
        }
        if (delta > 0) {
            registrarAtendimento();
        }
    }

    private ComandaItem itemAtivo(Long itemId) {
        ComandaItem item = itens.stream()
                .filter(i -> Objects.equals(i.getId(), itemId))
                .findFirst()
                .orElseThrow(() -> new RegraNegocioException("Item " + itemId + " não pertence a esta comanda"));
        if (item.isCancelado()) {
            throw new RegraNegocioException("Item já está cancelado");
        }
        return item;
    }

    /** Soma dos itens não cancelados. */
    public BigDecimal calcularSubtotal() {
        return itensAtivos().stream()
                .map(ComandaItem::getTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }

    public List<ComandaItem> itensAtivos() {
        return itens.stream().filter(i -> !i.isCancelado()).toList();
    }

    /** Quantidade total por produto (itens não cancelados), em ordem de id do produto. */
    public SortedMap<Long, Integer> quantidadesPorProduto() {
        SortedMap<Long, Integer> mapa = new TreeMap<>();
        for (ComandaItem i : itensAtivos()) {
            mapa.merge(i.getProduto().getId(), i.getQuantidade(), Integer::sum);
        }
        return mapa;
    }

    public record Pagamento(FormaPagamento forma, BigDecimal valor) {
    }

    /**
     * Fecha a comanda: calcula subtotal, taxa de serviço, desconto e total, confere os pagamentos
     * e calcula o troco (só permitido quando há pagamento em dinheiro).
     * A baixa de estoque é feita pelo serviço, na mesma transação.
     */
    public void fechar(boolean cobrarTaxaServico, BigDecimal desconto, Integer pessoas,
                       List<Pagamento> pagamentos, Usuario usuario) {
        exigirAberta();
        if (cobrarTaxaServico && tipo == TipoComanda.BALCAO) {
            throw new RegraNegocioException("Venda de balcão não tem taxa de serviço");
        }
        if (itensAtivos().isEmpty()) {
            throw new RegraNegocioException("A comanda não tem itens. Para descartá-la, cancele a comanda.");
        }
        BigDecimal sub = calcularSubtotal();
        BigDecimal taxa = cobrarTaxaServico
                ? sub.multiply(PERCENTUAL_TAXA_SERVICO).setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2);
        BigDecimal desc = (desconto == null ? BigDecimal.ZERO : desconto).setScale(2, RoundingMode.HALF_UP);
        if (desc.signum() < 0) {
            throw new RegraNegocioException("Desconto não pode ser negativo");
        }
        if (desc.compareTo(sub.add(taxa)) > 0) {
            throw new RegraNegocioException("Desconto (" + reais(desc) + ") maior que o valor da comanda ("
                    + reais(sub.add(taxa)) + ")");
        }
        BigDecimal tot = sub.add(taxa).subtract(desc);

        List<Pagamento> pags = pagamentos == null ? List.of() : pagamentos;
        BigDecimal pago = BigDecimal.ZERO;
        BigDecimal emDinheiro = BigDecimal.ZERO;
        for (Pagamento p : pags) {
            if (p.forma() == null || p.valor() == null || p.valor().signum() <= 0) {
                throw new RegraNegocioException("Cada pagamento precisa de forma e valor maior que zero");
            }
            pago = pago.add(p.valor());
            if (p.forma() == FormaPagamento.DINHEIRO) {
                emDinheiro = emDinheiro.add(p.valor());
            }
        }
        if (pago.compareTo(tot) < 0) {
            throw new RegraNegocioException("Pagamentos (" + reais(pago) + ") não cobrem o total (" + reais(tot)
                    + "). Faltam " + reais(tot.subtract(pago)) + ".");
        }
        BigDecimal trc = pago.subtract(tot).setScale(2, RoundingMode.HALF_UP);
        if (trc.signum() > 0 && trc.compareTo(emDinheiro) > 0) {
            throw new RegraNegocioException("Pagamentos passam do total em " + reais(trc)
                    + ". Valor acima do total só é aceito em dinheiro (troco).");
        }

        this.subtotal = sub;
        this.taxaServico = taxa;
        this.desconto = desc;
        this.total = tot;
        this.troco = trc;
        this.pessoas = pessoas;
        for (Pagamento p : pags) {
            this.pagamentos.add(new ComandaPagamento(this, p.forma(), p.valor().setScale(2, RoundingMode.HALF_UP)));
        }
        encerrar(StatusComanda.FECHADA, usuario);
    }

    /**
     * Grava a comissão do garçom, se houver, com as porcentagens vigentes agora. Vale o turno em que a
     * comanda foi aberta, sobre o subtotal dos itens (o desconto dado ao cliente não reduz a comissão).
     * Chamar depois de fechar.
     */
    public void registrarComissao(ZoneId zona) {
        if (status != StatusComanda.FECHADA) {
            throw new IllegalStateException("A comissão só é calculada depois do fechamento");
        }
        if (garcom == null) {
            return;
        }
        TurnoTrabalho t = TurnoTrabalho.em(abertaEm, zona);
        comissaoTurno = t.turno();
        comissaoData = t.data();
        comissaoPercentual = garcom.comissaoEm(t);
        comissaoValor = isTaxaServicoPaga() ? comissaoSobreItens() : BigDecimal.ZERO.setScale(2);
    }

    /** Grava o custo atual dos produtos vendidos. Chamar na baixa do estoque, com os produtos já relidos. */
    public void registrarCustos() {
        if (status != StatusComanda.FECHADA) {
            throw new IllegalStateException("O custo só é gravado depois do fechamento");
        }
        itensAtivos().forEach(ComandaItem::registrarCusto);
    }

    /** O que o garçom deixou de receber porque o cliente não pagou a taxa de serviço. */
    public BigDecimal getComissaoNaoRecebida() {
        return comissaoPercentual == null || isTaxaServicoPaga() ? BigDecimal.ZERO.setScale(2) : comissaoSobreItens();
    }

    public boolean isTaxaServicoPaga() {
        return taxaServico != null && taxaServico.signum() > 0;
    }

    private BigDecimal comissaoSobreItens() {
        return subtotal.multiply(comissaoPercentual).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    }

    /**
     * Cancela a comanda.
     * <ul>
     *   <li>Aberta: descarta sem cobrança; o estoque nunca foi baixado.</li>
     *   <li>Fechada: desfaz a venda. Totais e pagamentos ficam gravados como estavam; o serviço
     *       devolve os itens ao estoque (estorno) na mesma transação.</li>
     * </ul>
     */
    public void cancelar(String motivo, Usuario usuario) {
        if (status == StatusComanda.CANCELADA) {
            throw new RegraNegocioException("Comanda " + numero + " já está cancelada");
        }
        if (motivo == null || motivo.isBlank()) {
            throw new RegraNegocioException("Informe o motivo do cancelamento");
        }
        if (status == StatusComanda.ABERTA) {
            this.subtotal = calcularSubtotal();
            encerrar(StatusComanda.CANCELADA, usuario);
        } else {
            this.status = StatusComanda.CANCELADA;
        }
        this.motivoCancelamento = motivo.trim();
        this.canceladaEm = OffsetDateTime.now();
        this.canceladaPor = usuario;
    }

    /** Foi fechada (estoque baixado) e depois cancelada: os itens voltaram ao estoque. */
    public boolean isEstornada() {
        return status == StatusComanda.CANCELADA && total != null;
    }

    private void encerrar(StatusComanda novoStatus, Usuario usuario) {
        this.status = novoStatus;
        this.encerradaEm = OffsetDateTime.now();
        this.encerradaPor = usuario;
    }

    private void exigirAberta() {
        if (status != StatusComanda.ABERTA) {
            throw new RegraNegocioException("Comanda " + numero + " já está "
                    + (status == StatusComanda.FECHADA ? "fechada" : "cancelada"));
        }
    }

    private static String reais(BigDecimal valor) {
        return NumberFormat.getCurrencyInstance(Locale.of("pt", "BR")).format(valor).replace('\u00a0', ' ');
    }

    public boolean isAberta() { return status == StatusComanda.ABERTA; }

    public Long getId() { return id; }
    public TipoComanda getTipo() { return tipo; }
    public int getNumero() { return numero; }
    public String getMesa() { return mesa; }
    public String getCliente() { return cliente; }
    public String getObservacao() { return observacao; }
    public StatusComanda getStatus() { return status; }
    public BigDecimal getSubtotal() { return subtotal; }
    public BigDecimal getTaxaServico() { return taxaServico; }
    public BigDecimal getDesconto() { return desconto; }
    public BigDecimal getTotal() { return total; }
    public BigDecimal getTroco() { return troco; }
    public Integer getPessoas() { return pessoas; }
    public String getMotivoCancelamento() { return motivoCancelamento; }
    public OffsetDateTime getAbertaEm() { return abertaEm; }
    public OffsetDateTime getFechamentoSolicitadoEm() { return fechamentoSolicitadoEm; }
    public Usuario getFechamentoSolicitadoPor() { return fechamentoSolicitadoPor; }
    public OffsetDateTime getUltimoAtendimentoEm() { return ultimoAtendimentoEm; }
    public Usuario getAbertaPor() { return abertaPor; }
    public OffsetDateTime getEncerradaEm() { return encerradaEm; }
    public Usuario getEncerradaPor() { return encerradaPor; }
    public OffsetDateTime getCanceladaEm() { return canceladaEm; }
    public Usuario getCanceladaPor() { return canceladaPor; }
    public Garcom getGarcom() { return garcom; }
    public Turno getComissaoTurno() { return comissaoTurno; }
    public LocalDate getComissaoData() { return comissaoData; }
    public BigDecimal getComissaoPercentual() { return comissaoPercentual; }
    public BigDecimal getComissaoValor() { return comissaoValor; }
    public Long getVersao() { return versao; }
    public List<ComandaItem> getItens() { return Collections.unmodifiableList(itens); }
    public List<ComandaPagamento> getPagamentos() { return Collections.unmodifiableList(pagamentos); }
}
