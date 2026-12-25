package br.com.estoque.dto;

import br.com.estoque.domain.*;
import br.com.estoque.domain.TipoComanda;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import jakarta.validation.constraints.NotEmpty;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public final class ComandaDtos {

    private ComandaDtos() {
    }

    /** Abrir comanda e alterar a identificação de uma comanda aberta. */
    public record ComandaRequest(
            @NotNull(message = "Número da comanda é obrigatório")
            @Positive(message = "Número da comanda deve ser maior que zero")
            @Max(value = 99999, message = "Número da comanda deve ter no máximo 5 dígitos")
            Integer numero,

            @Size(max = 20, message = "Mesa deve ter no máximo 20 caracteres")
            String mesa,

            @Size(max = 100, message = "Cliente deve ter no máximo 100 caracteres")
            String cliente,

            @Size(max = 500, message = "Observação deve ter no máximo 500 caracteres")
            String observacao,

            /**
             * Quem atende a mesa e recebe a comissão. Obrigatório para quem tem COMANDAS_FECHAR; para os
             * demais é ignorado: a comanda sai no nome do garçom ligado ao login.
             */
            Long garcomId
    ) {
    }

    public record LancarItemRequest(
            @NotNull(message = "Produto é obrigatório")
            Long produtoId,

            @NotNull(message = "Quantidade é obrigatória")
            @Positive(message = "Quantidade deve ser maior que zero")
            @Max(value = 9999, message = "Quantidade muito alta")
            Integer quantidade,

            @Size(max = 200, message = "Observação deve ter no máximo 200 caracteres")
            String observacao
    ) {
    }

    /** Botões + e − de um item: quanto somar (positivo) ou tirar (negativo). */
    public record AlterarQuantidadeRequest(
            @NotNull(message = "Informe quanto aumentar ou diminuir")
            @Min(value = -9999, message = "Valor inválido")
            @Max(value = 9999, message = "Valor inválido")
            Integer delta
    ) {
    }

    public record PagamentoRequest(
            @NotNull(message = "Forma de pagamento é obrigatória")
            FormaPagamento forma,

            @NotNull(message = "Valor do pagamento é obrigatório")
            @Positive(message = "Valor do pagamento deve ser maior que zero")
            @Digits(integer = 10, fraction = 2, message = "Valor do pagamento inválido")
            BigDecimal valor
    ) {
    }

    public record ItemVendaRequest(
            @NotNull(message = "Produto é obrigatório")
            Long produtoId,

            @NotNull(message = "Quantidade é obrigatória")
            @Positive(message = "Quantidade deve ser maior que zero")
            @Max(value = 9999, message = "Quantidade deve ser no máximo 9999")
            Integer quantidade
    ) {
    }

    /** Venda de balcão: itens e pagamento de uma vez; sem taxa de serviço. */
    public record VendaBalcaoRequest(
            @NotEmpty(message = "Inclua ao menos um item")
            @Size(max = 200, message = "No máximo 200 itens por venda")
            List<@Valid ItemVendaRequest> itens,

            /** Opcional: nome para chamar o cliente quando o pedido ficar pronto. */
            @Size(max = 100, message = "Nome deve ter no máximo 100 caracteres")
            String cliente,

            @PositiveOrZero(message = "Desconto não pode ser negativo")
            @Digits(integer = 10, fraction = 2, message = "Desconto inválido")
            BigDecimal desconto,

            @NotEmpty(message = "Informe o pagamento")
            List<@Valid PagamentoRequest> pagamentos
    ) {
    }

    public record FecharComandaRequest(
            /** Cobra 10% de taxa de serviço sobre o subtotal. */
            boolean taxaServico,

            @PositiveOrZero(message = "Desconto não pode ser negativo")
            @Digits(integer = 10, fraction = 2, message = "Desconto inválido")
            BigDecimal desconto,

            /** Só informativo: em quantas pessoas a conta foi dividida. */
            @Min(value = 1, message = "Pessoas deve ser pelo menos 1")
            @Max(value = 99, message = "Pessoas deve ser no máximo 99")
            Integer pessoas,

            @Valid
            List<PagamentoRequest> pagamentos
    ) {
    }

    public record CancelarComandaRequest(
            @NotBlank(message = "Informe o motivo do cancelamento")
            @Size(max = 500, message = "Motivo deve ter no máximo 500 caracteres")
            String motivo
    ) {
    }

    public record ComandaItemResponse(
            Long id,
            Long produtoId,
            String produtoSku,
            String produtoNome,
            UnidadeMedida unidade,
            int quantidade,
            BigDecimal precoUnitario,
            BigDecimal total,
            String observacao,
            boolean cancelado,
            OffsetDateTime lancadoEm,
            String lancadoPor,
            OffsetDateTime canceladoEm,
            String canceladoPor,
            /** Mudanças de quantidade depois do primeiro lançamento, da mais antiga para a mais recente. */
            List<AlteracaoResponse> alteracoes
    ) {
        public static ComandaItemResponse from(ComandaItem i) {
            Produto p = i.getProduto();
            return new ComandaItemResponse(i.getId(), p.getId(), p.getSku(), p.getNome(), p.getUnidade(),
                    i.getQuantidade(), i.getPrecoUnitario(), i.getTotal(), i.getObservacao(), i.isCancelado(),
                    i.getLancadoEm(), nome(i.getLancadoPor()), i.getCanceladoEm(), nome(i.getCanceladoPor()),
                    i.getAlteracoes().stream().map(a -> new AlteracaoResponse(a.getQuantidadeAnterior(),
                            a.getQuantidadeNova(), nome(a.getUsuario()), a.getAlteradoEm())).toList());
        }
    }

    public record AlteracaoResponse(int quantidadeAnterior, int quantidadeNova, String usuario,
                                    OffsetDateTime alteradoEm) {
    }

    public record PagamentoResponse(FormaPagamento forma, BigDecimal valor) {
    }

    public record ComandaResponse(
            Long id,
            TipoComanda tipo,
            int numero,
            String mesa,
            String cliente,
            String observacao,
            /** Null em venda de balcão e em comandas antigas. */
            Ref garcom,
            StatusComanda status,
            /** Aberta: soma atual dos itens. Encerrada: valor gravado. */
            BigDecimal subtotal,
            BigDecimal taxaServico,
            BigDecimal desconto,
            BigDecimal total,
            BigDecimal troco,
            Integer pessoas,
            String motivoCancelamento,
            OffsetDateTime abertaEm,
            String abertaPor,
            /** Abertura, pedido ou visita registrada, o que for mais recente. */
            OffsetDateTime ultimoAtendimentoEm,
            /** Quando e quem pediu o fechamento da conta; null se ninguém pediu. */
            OffsetDateTime fechamentoSolicitadoEm,
            String fechamentoSolicitadoPor,
            /** Aberta cancelada: igual ao cancelamento. Fechada: momento do fechamento. */
            OffsetDateTime encerradaEm,
            String encerradaPor,
            OffsetDateTime canceladaEm,
            String canceladaPor,
            /** Foi fechada e depois cancelada: os itens voltaram ao estoque. */
            boolean estornada,
            List<ComandaItemResponse> itens,
            List<PagamentoResponse> pagamentos
    ) {
        public static ComandaResponse from(Comanda c) {
            return new ComandaResponse(c.getId(), c.getTipo(), c.getNumero(), c.getMesa(), c.getCliente(), c.getObservacao(),
                    c.getGarcom() == null ? null : new Ref(c.getGarcom().getId(), c.getGarcom().getNome()),
                    c.getStatus(), c.isAberta() ? c.calcularSubtotal() : c.getSubtotal(), c.getTaxaServico(),
                    c.getDesconto(), c.getTotal(), c.getTroco(), c.getPessoas(), c.getMotivoCancelamento(),
                    c.getAbertaEm(), nome(c.getAbertaPor()), c.getUltimoAtendimentoEm(),
                    c.getFechamentoSolicitadoEm(), nome(c.getFechamentoSolicitadoPor()), c.getEncerradaEm(), nome(c.getEncerradaPor()),
                    c.getCanceladaEm(), nome(c.getCanceladaPor()), c.isEstornada(),
                    c.getItens().stream().map(ComandaItemResponse::from).toList(),
                    c.getPagamentos().stream().map(p -> new PagamentoResponse(p.getForma(), p.getValor())).toList());
        }
    }

    /** Linha de listagem (painel de abertas e histórico). */
    public record ComandaResumo(
            Long id,
            TipoComanda tipo,
            int numero,
            String mesa,
            String cliente,
            /** Nome do garçom; null em venda de balcão e em comandas antigas. */
            String garcom,
            Long garcomId,
            StatusComanda status,
            /** Só nas abertas: quantidade de itens não cancelados. */
            Integer quantidadeItens,
            BigDecimal subtotal,
            BigDecimal total,
            OffsetDateTime abertaEm,
            /** Abertura, pedido ou visita registrada, o que for mais recente. */
            OffsetDateTime ultimoAtendimentoEm,
            /** Quando pediram o fechamento da conta; null se ninguém pediu. */
            OffsetDateTime fechamentoSolicitadoEm,
            OffsetDateTime encerradaEm,
            /** Foi fechada e depois cancelada (itens devolvidos ao estoque). */
            boolean estornada
    ) {
        /** Para comandas abertas (com itens carregados). */
        public static ComandaResumo deAberta(Comanda c) {
            int qtd = c.itensAtivos().stream().mapToInt(ComandaItem::getQuantidade).sum();
            return new ComandaResumo(c.getId(), c.getTipo(), c.getNumero(), c.getMesa(), c.getCliente(),
                    nome(c.getGarcom()), c.getGarcom() == null ? null : c.getGarcom().getId(),
                    c.getStatus(), qtd, c.calcularSubtotal(), null, c.getAbertaEm(), c.getUltimoAtendimentoEm(),
                    c.getFechamentoSolicitadoEm(), null, false);
        }

        /** Para comandas encerradas: usa os valores gravados, sem carregar itens. */
        public static ComandaResumo deEncerrada(Comanda c) {
            return new ComandaResumo(c.getId(), c.getTipo(), c.getNumero(), c.getMesa(), c.getCliente(),
                    nome(c.getGarcom()), c.getGarcom() == null ? null : c.getGarcom().getId(),
                    c.getStatus(), null, c.getSubtotal(), c.getTotal(), c.getAbertaEm(), c.getUltimoAtendimentoEm(),
                    c.getFechamentoSolicitadoEm(), c.getEncerradaEm(), c.isEstornada());
        }
    }

    /** Conta que alguém pediu para fechar. */
    public record SolicitacaoFechamento(Long comandaId, int numero, String mesa, String cliente,
                                        OffsetDateTime solicitadoEm, String solicitadoPor) {
        public static SolicitacaoFechamento from(Comanda c) {
            return new SolicitacaoFechamento(c.getId(), c.getNumero(), c.getMesa(), c.getCliente(),
                    c.getFechamentoSolicitadoEm(), nome(c.getFechamentoSolicitadoPor()));
        }
    }

    private static String nome(Garcom g) {
        return g == null ? null : g.getNome();
    }

    private static String nome(Usuario u) {
        return u == null ? null : u.getNome();
    }
}
