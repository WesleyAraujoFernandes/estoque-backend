package br.com.estoque.dto;

import br.com.estoque.domain.Alerta;
import br.com.estoque.domain.ImportanciaAlerta;
import br.com.estoque.domain.PeriodicidadeAlerta;
import br.com.estoque.domain.Produto;
import br.com.estoque.domain.UnidadeMedida;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;
import java.util.List;

public final class AlertaDtos {

    private AlertaDtos() {
    }

    public enum Situacao { ABERTO, RESOLVIDO }

    public enum Ordem { IMPORTANCIA, DATA }

    public record ConfiguracaoRequest(
            @NotNull(message = "Informe se o alerta está ativo") Boolean ativo,
            @NotNull(message = "Periodicidade é obrigatória") PeriodicidadeAlerta periodicidade) {
    }

    public record IdsRequest(
            @NotEmpty(message = "Informe ao menos um alerta")
            @Size(max = 1000, message = "Informe no máximo 1000 alertas por vez")
            List<@NotNull(message = "Alerta inválido") Long> ids) {
    }

    public record ProdutoDoAlerta(Long id, String sku, String nome, UnidadeMedida unidade, int quantidade,
                                  int estoqueMinimo, Integer sugestaoReposicao) {
    }

    public record AlertaResponse(
            Long id,
            String nome,
            String descricao,
            /** Atual, se aberto; a última que teve, se resolvido. */
            ImportanciaAlerta importancia,
            boolean ativo,
            PeriodicidadeAlerta periodicidade,
            Situacao situacao,
            OffsetDateTime criadoEm,
            OffsetDateTime encerradoEm,
            /** Quando o usuário logado descartou (null se não descartou). */
            OffsetDateTime descartadoEm,
            ProdutoDoAlerta produto) {

        public static AlertaResponse from(Alerta a, OffsetDateTime descartadoEm) {
            Produto p = a.getProduto();
            return new AlertaResponse(a.getId(), nome(a, p), descricao(a, p), a.getImportancia(), a.isAtivo(),
                    a.getPeriodicidade(), a.isAberto() ? Situacao.ABERTO : Situacao.RESOLVIDO, a.getCriadoEm(),
                    a.getEncerradoEm(), descartadoEm,
                    new ProdutoDoAlerta(p.getId(), p.getSku(), p.getNome(), p.getUnidade(), p.getQuantidade(),
                            p.getEstoqueMinimo(), p.getSugestaoReposicao()));
        }

        private static String nome(Alerta a, Produto p) {
            if (a.isAberto() && p.getQuantidade() <= 0) {
                return "Sem estoque: " + p.getNome();
            }
            return (a.isAberto() && !p.isAbaixoDoMinimo() ? "Estoque perto do mínimo: " : "Estoque baixo: ")
                    + p.getNome();
        }

        private static String descricao(Alerta a, Produto p) {
            String saldo = p.getQuantidade() + " " + p.getUnidade();
            String minimo = p.getEstoqueMinimo() + " " + p.getUnidade();
            if (!a.isAberto()) {
                return p.isAtivo() ? "Resolvido: o saldo agora é " + saldo + "." : "Encerrado: o produto está inativo.";
            }
            if (p.getQuantidade() <= 0) {
                return "O produto acabou. O mínimo é " + minimo + ".";
            }
            if (p.getQuantidade() == p.getEstoqueMinimo()) {
                return "Saldo de " + saldo + ", igual ao mínimo.";
            }
            return "Saldo de " + saldo + (p.isAbaixoDoMinimo() ? ", abaixo" : ", perto") + " do mínimo de " + minimo + ".";
        }
    }
}
