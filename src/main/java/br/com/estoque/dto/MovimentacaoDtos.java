package br.com.estoque.dto;

import br.com.estoque.domain.Movimentacao;
import br.com.estoque.domain.TipoMovimentacao;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;

public final class MovimentacaoDtos {

    private MovimentacaoDtos() {
    }

    /**
     * ENTRADA/SAIDA: quantidade movimentada (> 0).
     * AJUSTE: quantidade contada no inventário, que passa a ser o novo saldo (>= 0).
     */
    public record MovimentacaoRequest(
            @NotNull(message = "Produto é obrigatório")
            Long produtoId,

            @NotNull(message = "Tipo é obrigatório")
            TipoMovimentacao tipo,

            @NotNull(message = "Quantidade é obrigatória")
            @PositiveOrZero(message = "Quantidade não pode ser negativa")
            Integer quantidade,

            /** Opcional, só em ENTRADA: atualiza o preço de custo do produto. */
            @PositiveOrZero(message = "Custo unitário não pode ser negativo")
            @Digits(integer = 10, fraction = 2, message = "Custo unitário inválido")
            BigDecimal custoUnitario,

            @Size(max = 60, message = "Documento deve ter no máximo 60 caracteres")
            String documento,

            @Size(max = 500, message = "Observação deve ter no máximo 500 caracteres")
            String observacao,

            /** Opcional, só em ENTRADA e no lugar do custo unitário, que passa a ser calculado. */
            @Valid
            CompraRequest compra
    ) {
    }

    /** De quem se comprou e quanto se pagou. Atualiza o preço do fornecedor no cadastro do produto. */
    public record CompraRequest(
            @NotNull(message = "Fornecedor é obrigatório")
            Long fornecedorId,

            @NotNull(message = "Preço da embalagem é obrigatório")
            @Positive(message = "Preço da embalagem deve ser maior que zero")
            @Digits(integer = 10, fraction = 2, message = "Preço da embalagem inválido")
            BigDecimal precoEmbalagem,

            @NotNull(message = "Unidades por embalagem é obrigatório")
            @Positive(message = "Unidades por embalagem deve ser maior que zero")
            Integer unidadesPorEmbalagem
    ) {
    }

    public record CancelarCompraRequest(
            @NotBlank(message = "Informe o motivo do cancelamento")
            @Size(max = 500, message = "Motivo deve ter no máximo 500 caracteres")
            String motivo
    ) {
    }

    public record CancelamentoCompraResponse(
            MovimentacaoResponse compra,
            int saldoAnterior,
            int saldoPosterior,
            /** Custo a que o produto voltou; null se não mudou. */
            BigDecimal custoRestaurado,
            /** O preço do fornecedor no cadastro voltou ao de antes da compra. */
            boolean precoFornecedorRestaurado,
            /** Compra anterior à V20: não se sabe o que havia antes, e os valores dela continuam no cadastro. */
            boolean conferirPrecos
    ) {
    }

    /** Movimentações do mesmo dia, produto e tipo somadas numa linha. */
    public record MovimentacaoAgrupadaResponse(
            LocalDate data,
            Long produtoId,
            String produtoSku,
            String produtoNome,
            TipoMovimentacao tipo,
            /** Quantas movimentações foram somadas. */
            long movimentacoes,
            /** Mudança total no saldo: positiva em entradas, negativa em saídas, líquida em ajustes. */
            long variacao,
            Instant primeira,
            Instant ultima,
            /** Preenchida só quando o grupo tem uma movimentação; nos demais, saldo e documento variam. */
            MovimentacaoResponse unica
    ) {
    }

    public record MovimentacaoResponse(
            Long id,
            Long produtoId,
            String produtoSku,
            String produtoNome,
            TipoMovimentacao tipo,
            int quantidade,
            int saldoAnterior,
            int saldoPosterior,
            BigDecimal custoUnitario,
            /** Dados da compra; null quando a entrada não é compra. */
            Long fornecedorId,
            String fornecedorNome,
            BigDecimal precoEmbalagem,
            Integer unidadesPorEmbalagem,
            String documento,
            String observacao,
            OffsetDateTime dataMovimentacao,
            /** Só em compras canceladas. */
            OffsetDateTime canceladaEm,
            String canceladaPor,
            String motivoCancelamento
    ) {
        public static MovimentacaoResponse from(Movimentacao m) {
            var p = m.getProduto();
            var f = m.getFornecedor();
            return new MovimentacaoResponse(
                    m.getId(), p.getId(), p.getSku(), p.getNome(), m.getTipo(), m.getQuantidade(),
                    m.getSaldoAnterior(), m.getSaldoPosterior(), m.getCustoUnitario(),
                    f == null ? null : f.getId(), f == null ? null : f.getNome(),
                    m.getPrecoEmbalagem(), m.getUnidadesPorEmbalagem(),
                    m.getDocumento(), m.getObservacao(), m.getDataMovimentacao(),
                    m.getCanceladaEm(), m.getCanceladaPor() == null ? null : m.getCanceladaPor().getNome(),
                    m.getMotivoCancelamento());
        }
    }
}
