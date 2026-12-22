package br.com.estoque.dto;

import br.com.estoque.domain.Movimentacao;
import br.com.estoque.domain.TipoMovimentacao;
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
            String observacao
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
            String documento,
            String observacao,
            OffsetDateTime dataMovimentacao
    ) {
        public static MovimentacaoResponse from(Movimentacao m) {
            var p = m.getProduto();
            return new MovimentacaoResponse(
                    m.getId(), p.getId(), p.getSku(), p.getNome(), m.getTipo(), m.getQuantidade(),
                    m.getSaldoAnterior(), m.getSaldoPosterior(), m.getCustoUnitario(),
                    m.getDocumento(), m.getObservacao(), m.getDataMovimentacao());
        }
    }
}
