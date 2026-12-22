package br.com.estoque.dto;

import br.com.estoque.domain.*;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public final class GarcomDtos {

    private GarcomDtos() {
    }

    public record GarcomRequest(
            @NotBlank(message = "Nome é obrigatório")
            @Size(max = 100, message = "Nome deve ter no máximo 100 caracteres")
            String nome,

            @NotNull(message = "Turno preferencial é obrigatório")
            Turno turnoPreferencial,

            /** Em porcentagem (10 = 10%). Sem valor: 10%. */
            @DecimalMin(value = "0", message = "Comissão não pode ser negativa")
            @DecimalMax(value = "100", message = "Comissão deve ser no máximo 100%")
            @Digits(integer = 3, fraction = 2, message = "Comissão deve ter no máximo 2 casas decimais")
            BigDecimal comissaoPadrao,

            /** Só os turnos com porcentagem diferente da padrão, ex.: {"NOITE": 12}. */
            Map<@NotNull Turno,
                    @NotNull(message = "Informe a comissão do turno")
                    @DecimalMin(value = "0", message = "Comissão não pode ser negativa")
                    @DecimalMax(value = "100", message = "Comissão deve ser no máximo 100%")
                    @Digits(integer = 3, fraction = 2, message = "Comissão deve ter no máximo 2 casas decimais")
                    BigDecimal> comissoesPorTurno,

            @NotEmpty(message = "Informe ao menos um dia de trabalho")
            Set<@NotNull(message = "Dia inválido") DiaSemana> diasTrabalho,

            /** Só os dias com porcentagem diferente da padrão, ex.: {"SAB": 15}. */
            Map<@NotNull DiaSemana,
                    @NotNull(message = "Informe a comissão do dia")
                    @DecimalMin(value = "0", message = "Comissão não pode ser negativa")
                    @DecimalMax(value = "100", message = "Comissão deve ser no máximo 100%")
                    @Digits(integer = 3, fraction = 2, message = "Comissão deve ter no máximo 2 casas decimais")
                    BigDecimal> comissoesPorDia,

            /** Mensal, além da comissão. Sem valor: recebe só comissão. */
            @PositiveOrZero(message = "Salário não pode ser negativo")
            @Digits(integer = 10, fraction = 2, message = "Salário inválido")
            BigDecimal salarioFixo
    ) {
    }

    public record GarcomResponse(
            Long id,
            String nome,
            Turno turnoPreferencial,
            BigDecimal comissaoPadrao,
            Map<Turno, BigDecimal> comissoesPorTurno,
            /** De segunda a domingo. */
            List<DiaSemana> diasTrabalho,
            Map<DiaSemana, BigDecimal> comissoesPorDia,
            BigDecimal salarioFixo,
            boolean ativo,
            OffsetDateTime criadoEm
    ) {
        public static GarcomResponse from(Garcom g) {
            return new GarcomResponse(g.getId(), g.getNome(), g.getTurnoPreferencial(), g.getComissaoPadrao(),
                    new TreeMap<>(g.getComissoesPorTurno()), g.getDiasTrabalho().stream().sorted().toList(),
                    new TreeMap<>(g.getComissoesPorDia()), g.getSalarioFixo(), g.isAtivo(), g.getCriadoEm());
        }
    }

    public record DescontoRequest(
            @NotNull(message = "Motivo é obrigatório")
            MotivoDesconto motivo,

            @NotBlank(message = "Descreva o que aconteceu")
            @Size(max = 300, message = "Descrição deve ter no máximo 300 caracteres")
            String descricao,

            @NotNull(message = "Valor é obrigatório")
            @Positive(message = "Valor deve ser maior que zero")
            @Digits(integer = 10, fraction = 2, message = "Valor inválido")
            BigDecimal valor,

            /** Dia em que aconteceu. Sem valor: hoje. */
            LocalDate data
    ) {
    }

    public record DescontoResponse(
            Long id,
            MotivoDesconto motivo,
            String descricao,
            BigDecimal valor,
            LocalDate data,
            OffsetDateTime lancadoEm,
            String lancadoPor,
            OffsetDateTime canceladoEm,
            String canceladoPor
    ) {
        public static DescontoResponse from(GarcomDesconto d) {
            return new DescontoResponse(d.getId(), d.getMotivo(), d.getDescricao(), d.getValor(), d.getData(),
                    d.getLancadoEm(), nome(d.getLancadoPor()), d.getCanceladoEm(), nome(d.getCanceladoPor()));
        }
    }

    /** Comissão de uma comanda fechada. */
    public record ComissaoResponse(
            Long comandaId,
            int numero,
            /** Dia do turno em que a comanda foi aberta. */
            LocalDate data,
            Turno turno,
            /** Valor dos itens, base da comissão. */
            BigDecimal subtotal,
            BigDecimal percentual,
            /** Zero se o cliente não pagou a taxa de serviço. */
            BigDecimal valor,
            boolean taxaServicoPaga,
            /** O que receberia se a taxa tivesse sido paga; zero se foi. */
            BigDecimal naoRecebida
    ) {
        public static ComissaoResponse from(Comanda c) {
            return new ComissaoResponse(c.getId(), c.getNumero(), c.getComissaoData(), c.getComissaoTurno(),
                    c.getSubtotal(), c.getComissaoPercentual(), c.getComissaoValor(), c.isTaxaServicoPaga(),
                    c.getComissaoNaoRecebida());
        }
    }

    /** Acerto do mês: salário fixo + comissões - descontos. */
    public record ExtratoResponse(
            YearMonth mes,
            /** O que valia no mês; zero se recebe só comissão. */
            BigDecimal salarioFixo,
            BigDecimal totalComissoes,
            BigDecimal totalDescontos,
            /** Negativo se os descontos passam do que há a receber. */
            BigDecimal totalReceber,
            /** Informativo: comissões zeradas porque a taxa de serviço não foi paga. */
            BigDecimal totalNaoRecebido,
            List<ComissaoResponse> comissoes,
            List<DescontoResponse> descontos
    ) {
        public static ExtratoResponse of(YearMonth mes, BigDecimal fixo, List<ComissaoResponse> comissoes,
                                         List<DescontoResponse> descontos) {
            BigDecimal ganho = comissoes.stream().map(ComissaoResponse::valor).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal descontado = descontos.stream().map(DescontoResponse::valor)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal perdido = comissoes.stream().map(ComissaoResponse::naoRecebida)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            return new ExtratoResponse(mes, fixo, ganho, descontado, fixo.add(ganho).subtract(descontado), perdido,
                    comissoes, descontos);
        }
    }

    private static String nome(Usuario u) {
        return u == null ? null : u.getNome();
    }
}
