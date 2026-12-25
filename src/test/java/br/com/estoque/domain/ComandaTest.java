package br.com.estoque.domain;

import br.com.estoque.domain.Comanda.Pagamento;
import br.com.estoque.exception.RegraNegocioException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ComandaTest {

    private Comanda comanda;
    private Produto refrigerante;
    private Produto pao;

    @BeforeEach
    void setUp() {
        comanda = new Comanda(27, "5", "Maria", null, null, null);
        refrigerante = produto(1L, "Refrigerante lata", "6.50");
        pao = produto(2L, "Pão francês", "0.80");
    }

    @Test
    void subtotalIgnoraItensCancelados() {
        comanda.lancarItem(refrigerante, 2, null, null);
        ComandaItem cancelado = comanda.lancarItem(pao, 10, null, null);
        ReflectionTestUtils.setField(cancelado, "id", 99L);

        comanda.cancelarItem(99L, null);

        assertThat(comanda.calcularSubtotal()).isEqualByComparingTo("13.00");
        assertThat(comanda.quantidadesPorProduto()).containsExactly(java.util.Map.entry(1L, 2));
    }

    @Test
    void pedidoEVisitaZeramOTempoSemAtendimento() {
        assertThat(comanda.getUltimoAtendimentoEm()).isEqualTo(comanda.getAbertaEm());

        assertThat(atendeu(() -> comanda.registrarAtendimento())).isTrue();
        assertThat(atendeu(() -> comanda.lancarItem(pao, 5, null, null))).isTrue();
        assertThat(atendeu(() -> comanda.lancarItem(pao, 1, null, null))).isTrue();
        ReflectionTestUtils.setField(comanda.getItens().get(0), "id", 9L);
        assertThat(atendeu(() -> comanda.alterarQuantidadeItem(9L, 1, null))).isTrue();
    }

    @Test
    void correcoesNaoContamComoAtendimento() {
        ReflectionTestUtils.setField(comanda.lancarItem(pao, 5, null, null), "id", 9L);

        assertThat(atendeu(() -> comanda.alterarQuantidadeItem(9L, -1, null))).isFalse();
        assertThat(atendeu(() -> comanda.atualizarIdentificacao(27, "6", null, null, null))).isFalse();
        assertThat(atendeu(() -> comanda.cancelarItem(9L, null))).isFalse();
    }

    @Test
    void comandaEncerradaNaoRecebeAtendimento() {
        comanda.cancelar("desistiu", null);

        assertThatThrownBy(() -> comanda.registrarAtendimento()).isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void solicitacaoDeFechamentoGuardaOPrimeiroHorario() {
        assertThatThrownBy(() -> comanda.solicitarFechamento(null))
                .isInstanceOf(RegraNegocioException.class).hasMessageContaining("não tem itens");
        ReflectionTestUtils.setField(comanda.lancarItem(pao, 5, null, null), "id", 9L);

        assertThat(atendeu(() -> comanda.solicitarFechamento(null))).isTrue();
        OffsetDateTime primeiro = comanda.getFechamentoSolicitadoEm();
        comanda.solicitarFechamento(null);
        assertThat(comanda.getFechamentoSolicitadoEm()).isNotNull().isEqualTo(primeiro);

        // Pedido novo não desfaz a solicitação; ficar sem itens, sim
        comanda.alterarQuantidadeItem(9L, 1, null);
        assertThat(comanda.getFechamentoSolicitadoEm()).isEqualTo(primeiro);
        comanda.cancelarItem(9L, null);
        assertThat(comanda.getFechamentoSolicitadoEm()).isNull();
    }

    @Test
    void solicitacaoDeFechamentoSoEmComandaAberta() {
        comanda.lancarItem(pao, 5, null, null);
        comanda.solicitarFechamento(null);
        comanda.desfazerSolicitacaoDeFechamento();
        assertThat(comanda.getFechamentoSolicitadoEm()).isNull();
        comanda.cancelar("desistiu", null);
        assertThatThrownBy(() -> comanda.solicitarFechamento(null)).isInstanceOf(RegraNegocioException.class);
    }

    /** Faz de conta que a mesa está há uma hora sem atendimento e diz se a ação zerou o tempo. */
    private boolean atendeu(Runnable acao) {
        OffsetDateTime antes = OffsetDateTime.now().minusHours(1);
        ReflectionTestUtils.setField(comanda, "ultimoAtendimentoEm", antes);
        acao.run();
        return comanda.getUltimoAtendimentoEm().isAfter(antes);
    }

    @Test
    void mesmoProdutoSomaNoItemExistente() {
        ComandaItem primeiro = comanda.lancarItem(pao, 5, null, null);
        comanda.lancarItem(refrigerante, 1, null, null);
        ComandaItem segundo = comanda.lancarItem(pao, 3, null, null);

        assertThat(segundo).isSameAs(primeiro);
        assertThat(primeiro.getQuantidade()).isEqualTo(8);
        assertThat(comanda.getItens()).hasSize(2);
        assertThat(comanda.calcularSubtotal()).isEqualByComparingTo("12.90"); // 8 × 0,80 + 6,50
        assertThat(comanda.quantidadesPorProduto()).containsEntry(2L, 8).containsEntry(1L, 1);
    }

    @Test
    void mesmoProdutoComObservacaoFicaNaMesmaLinhaEJuntaAsObservacoes() {
        comanda.lancarItem(refrigerante, 1, null, null);
        comanda.lancarItem(refrigerante, 1, "sem gelo", null);
        comanda.lancarItem(refrigerante, 2, "com limão", null);
        comanda.lancarItem(refrigerante, 1, "sem gelo", null);

        assertThat(comanda.getItens()).hasSize(1);
        ComandaItem item = comanda.getItens().get(0);
        assertThat(item.getQuantidade()).isEqualTo(5);
        assertThat(item.getObservacao()).isEqualTo("sem gelo; com limão");
        assertThat(item.getAlteracoes()).extracting(ComandaItemAlteracao::getQuantidadeNova).containsExactly(2, 4, 5);
    }

    @Test
    void mesmoProdutoComPrecoAlteradoMantemOPrecoDoPrimeiroLancamento() {
        comanda.lancarItem(refrigerante, 2, null, null);
        refrigerante.atualizarDados("R1", "Refrigerante lata", null, UnidadeMedida.UN,
                BigDecimal.ONE, new BigDecimal("7.00"), 0, null);
        comanda.lancarItem(refrigerante, 1, null, null);

        assertThat(comanda.getItens()).hasSize(1);
        assertThat(comanda.calcularSubtotal()).isEqualByComparingTo("19.50"); // 3 × 6,50
    }

    @Test
    void botoesMaisEMenosAlteramAQuantidadeERegistramQuemMudou() {
        Usuario ana = new Usuario("Ana", "ana@x.com", PerfisTeste.OPERADOR);
        ComandaItem item = comanda.lancarItem(pao, 3, null, null);
        ReflectionTestUtils.setField(item, "id", 5L);

        comanda.alterarQuantidadeItem(5L, 1, ana);
        comanda.alterarQuantidadeItem(5L, -2, ana);

        assertThat(item.getQuantidade()).isEqualTo(2);
        assertThat(item.getAlteracoes()).hasSize(2);
        assertThat(item.getAlteracoes().get(1).getQuantidadeAnterior()).isEqualTo(4);
        assertThat(item.getAlteracoes().get(1).getUsuario()).isSameAs(ana);
        assertThat(comanda.calcularSubtotal()).isEqualByComparingTo("1.60");
    }

    @Test
    void diminuirAteZeroCancelaOItem() {
        ComandaItem item = comanda.lancarItem(pao, 1, null, null);
        ReflectionTestUtils.setField(item, "id", 5L);

        comanda.alterarQuantidadeItem(5L, -1, null);

        assertThat(item.isCancelado()).isTrue();
        assertThat(item.getQuantidade()).isEqualTo(1); // fica registrado o que foi cancelado
        assertThat(comanda.itensAtivos()).isEmpty();
    }

    @Test
    void naoDiminuiMaisDoQueTem() {
        ComandaItem item = comanda.lancarItem(pao, 2, null, null);
        ReflectionTestUtils.setField(item, "id", 5L);

        assertThatThrownBy(() -> comanda.alterarQuantidadeItem(5L, -3, null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("só 2");
    }

    @Test
    void itemCanceladoNaoRecebeNovosLancamentos() {
        ComandaItem cancelado = comanda.lancarItem(pao, 4, null, null);
        ReflectionTestUtils.setField(cancelado, "id", 7L);
        comanda.cancelarItem(7L, null);

        ComandaItem novo = comanda.lancarItem(pao, 2, null, null);

        assertThat(novo).isNotSameAs(cancelado);
        assertThat(cancelado.getQuantidade()).isEqualTo(4);
        assertThat(comanda.quantidadesPorProduto()).containsEntry(2L, 2);
    }

    @Test
    void guardaPrecoDoMomentoDoLancamento() {
        ComandaItem item = comanda.lancarItem(refrigerante, 1, null, null);
        refrigerante.atualizarDados("R1", "Refrigerante lata", null, UnidadeMedida.UN,
                BigDecimal.ONE, new BigDecimal("9.00"), 0, null);

        assertThat(item.getPrecoUnitario()).isEqualByComparingTo("6.50");
    }

    @Test
    void fechaComTaxaDescontoETrocoEmDinheiro() {
        comanda.lancarItem(refrigerante, 2, null, null); // 13,00
        comanda.lancarItem(pao, 10, null, null);         //  8,00 -> subtotal 21,00

        comanda.fechar(true, new BigDecimal("1.10"), 2,
                List.of(new Pagamento(FormaPagamento.PIX, new BigDecimal("10.00")),
                        new Pagamento(FormaPagamento.DINHEIRO, new BigDecimal("20.00"))),
                null);

        assertThat(comanda.getStatus()).isEqualTo(StatusComanda.FECHADA);
        assertThat(comanda.getSubtotal()).isEqualByComparingTo("21.00");
        assertThat(comanda.getTaxaServico()).isEqualByComparingTo("2.10");
        assertThat(comanda.getDesconto()).isEqualByComparingTo("1.10");
        assertThat(comanda.getTotal()).isEqualByComparingTo("22.00");
        assertThat(comanda.getTroco()).isEqualByComparingTo("8.00");
        assertThat(comanda.getPessoas()).isEqualTo(2);
        assertThat(comanda.getPagamentos()).hasSize(2);
        assertThat(comanda.getEncerradaEm()).isNotNull();
    }

    @Test
    void recusaPagamentoQueNaoCobreOTotal() {
        comanda.lancarItem(refrigerante, 2, null, null); // 13,00

        assertThatThrownBy(() -> comanda.fechar(false, null, null,
                List.of(new Pagamento(FormaPagamento.DEBITO, new BigDecimal("10.00"))), null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("Faltam R$ 3,00");
        assertThat(comanda.isAberta()).isTrue();
    }

    @Test
    void trocoSoEmDinheiro() {
        comanda.lancarItem(refrigerante, 2, null, null); // 13,00

        assertThatThrownBy(() -> comanda.fechar(false, null, null,
                List.of(new Pagamento(FormaPagamento.CREDITO, new BigDecimal("15.00"))), null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("só é aceito em dinheiro");
    }

    @Test
    void descontoNaoPodePassarDoValor() {
        comanda.lancarItem(pao, 1, null, null); // 0,80

        assertThatThrownBy(() -> comanda.fechar(false, new BigDecimal("1.00"), null, List.of(), null))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void descontoTotalDispensaPagamento() {
        comanda.lancarItem(pao, 1, null, null);

        comanda.fechar(false, new BigDecimal("0.80"), null, List.of(), null);

        assertThat(comanda.getTotal()).isEqualByComparingTo("0.00");
        assertThat(comanda.getStatus()).isEqualTo(StatusComanda.FECHADA);
    }

    @Test
    void naoFechaComandaSemItens() {
        assertThatThrownBy(() -> comanda.fechar(false, null, null, List.of(), null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("cancele a comanda");
    }

    @Test
    void naoLancaProdutoInativo() {
        refrigerante.inativar();

        assertThatThrownBy(() -> comanda.lancarItem(refrigerante, 1, null, null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("inativo");
    }

    @Test
    void comandaEncerradaNaoAceitaItens() {
        comanda.cancelar("Cliente desistiu", null);

        assertThat(comanda.getStatus()).isEqualTo(StatusComanda.CANCELADA);
        assertThatThrownBy(() -> comanda.lancarItem(pao, 1, null, null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("cancelada");
    }

    @Test
    void cancelarComandaFechadaMantemTotaisEMarcaEstorno() {
        comanda.lancarItem(refrigerante, 2, null, null);
        comanda.fechar(false, null, null, List.of(new Pagamento(FormaPagamento.PIX, new BigDecimal("13.00"))), null);
        var fechadaEm = comanda.getEncerradaEm();

        comanda.cancelar("Cliente devolveu", null);

        assertThat(comanda.getStatus()).isEqualTo(StatusComanda.CANCELADA);
        assertThat(comanda.isEstornada()).isTrue();
        assertThat(comanda.getTotal()).isEqualByComparingTo("13.00");
        assertThat(comanda.getPagamentos()).hasSize(1);
        assertThat(comanda.getEncerradaEm()).isEqualTo(fechadaEm); // quem/quando fechou continua gravado
        assertThat(comanda.getCanceladaEm()).isNotNull();
        assertThat(comanda.getMotivoCancelamento()).isEqualTo("Cliente devolveu");
    }

    @Test
    void cancelarComandaAbertaNaoEhEstorno() {
        comanda.lancarItem(pao, 1, null, null);

        comanda.cancelar("Aberta por engano", null);

        assertThat(comanda.isEstornada()).isFalse();
        assertThat(comanda.getCanceladaEm()).isEqualTo(comanda.getEncerradaEm());
    }

    @Test
    void naoCancelaDuasVezes() {
        comanda.cancelar("Engano", null);

        assertThatThrownBy(() -> comanda.cancelar("De novo", null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("já está cancelada");
    }

    @Test
    void vendaDeBalcaoNaoTemTaxaDeServico() {
        Comanda balcao = Comanda.vendaBalcao(3, null, null);
        balcao.lancarItem(pao, 2, null, null);

        assertThatThrownBy(() -> balcao.fechar(true, null, null, List.of(), null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("taxa de serviço");
        assertThat(balcao.getTipo()).isEqualTo(TipoComanda.BALCAO);
        assertThat(balcao.getDocumento()).isEqualTo("Balcão 3");
        assertThat(comanda.getDocumento()).startsWith("Comanda ");
    }

    @Test
    void cancelarExigeMotivo() {
        assertThatThrownBy(() -> comanda.cancelar("  ", null)).isInstanceOf(RegraNegocioException.class);
    }

    private static Produto produto(Long id, String nome, String precoVenda) {
        Produto p = new Produto("SKU-" + id, nome);
        p.atualizarDados("SKU-" + id, nome, null, UnidadeMedida.UN, BigDecimal.ONE, new BigDecimal(precoVenda),
                0, null);
        ReflectionTestUtils.setField(p, "id", id);
        return p;
    }
}
