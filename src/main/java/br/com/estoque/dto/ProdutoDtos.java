package br.com.estoque.dto;

import br.com.estoque.domain.Produto;
import br.com.estoque.domain.ProdutoFornecedor;
import br.com.estoque.domain.UnidadeMedida;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public final class ProdutoDtos {

    private ProdutoDtos() {
    }

    /** Quanto um fornecedor cobra pelo produto. */
    public record FornecedorPrecoRequest(
            @NotNull(message = "Escolha o fornecedor")
            Long fornecedorId,

            /** Preço da embalagem inteira. Sem valor: ainda não se sabe, fica fora da comparação. */
            @Positive(message = "Preço deve ser maior que zero")
            @Digits(integer = 10, fraction = 2, message = "Preço inválido")
            BigDecimal precoEmbalagem,

            /** Quantas unidades do produto vêm na embalagem: 1 avulso, 12 num pack, 24 num engradado... */
            @NotNull(message = "Informe quantas unidades vêm na embalagem")
            @Positive(message = "Unidades por embalagem deve ser maior que zero")
            @Max(value = 99999, message = "Unidades por embalagem: valor muito alto")
            Integer unidadesPorEmbalagem
    ) {
    }

    public record FornecedorPrecoResponse(
            Long fornecedorId,
            String nome,
            boolean ativo,
            BigDecimal precoEmbalagem,
            int unidadesPorEmbalagem,
            /** Preço de uma unidade, usado na comparação; null sem preço. */
            BigDecimal precoUnitario,
            OffsetDateTime precoAtualizadoEm
    ) {
        static FornecedorPrecoResponse from(ProdutoFornecedor pf) {
            var f = pf.getFornecedor();
            return new FornecedorPrecoResponse(f.getId(), f.getNome(), f.isAtivo(), pf.getPrecoEmbalagem(),
                    pf.getUnidadesPorEmbalagem(), pf.getPrecoUnitario(), pf.getPrecoAtualizadoEm());
        }
    }

    public record ProdutoRequest(
            @NotBlank(message = "SKU é obrigatório")
            @Size(max = 50, message = "SKU deve ter no máximo 50 caracteres")
            String sku,

            @NotBlank(message = "Nome é obrigatório")
            @Size(max = 150, message = "Nome deve ter no máximo 150 caracteres")
            String nome,

            @Size(max = 1000, message = "Descrição deve ter no máximo 1000 caracteres")
            String descricao,

            @NotNull(message = "Unidade é obrigatória")
            UnidadeMedida unidade,

            @NotNull(message = "Preço de custo é obrigatório")
            @PositiveOrZero(message = "Preço de custo não pode ser negativo")
            @Digits(integer = 10, fraction = 2, message = "Preço de custo inválido")
            BigDecimal precoCusto,

            @NotNull(message = "Preço de venda é obrigatório")
            @PositiveOrZero(message = "Preço de venda não pode ser negativo")
            @Digits(integer = 10, fraction = 2, message = "Preço de venda inválido")
            BigDecimal precoVenda,

            @NotNull(message = "Estoque mínimo é obrigatório")
            @PositiveOrZero(message = "Estoque mínimo não pode ser negativo")
            Integer estoqueMinimo,

            /** Opcional; se informado, maior que o mínimo. Usado para sugerir quanto comprar. */
            @PositiveOrZero(message = "Estoque ideal não pode ser negativo")
            Integer estoqueIdeal,

            @NotNull(message = "Categoria é obrigatória")
            Long categoriaId,

            /** Quem vende o produto e por quanto. Sem o campo (null), a edição mantém os atuais. */
            @Size(max = 50, message = "No máximo 50 fornecedores por produto")
            List<@NotNull @Valid FornecedorPrecoRequest> fornecedores,

            /** Usado apenas na criação: gera uma movimentação de ENTRADA inicial. Ignorado na edição. */
            @PositiveOrZero(message = "Estoque inicial não pode ser negativo")
            Integer estoqueInicial
    ) {
    }

    public record ProdutoResponse(
            Long id,
            String sku,
            String nome,
            String descricao,
            UnidadeMedida unidade,
            BigDecimal precoCusto,
            BigDecimal precoVenda,
            int quantidade,
            int estoqueMinimo,
            Integer estoqueIdeal,
            /** Precisa de reposição: saldo no mínimo ou abaixo. */
            boolean abaixoDoMinimo,
            /** Quanto comprar para chegar ao estoque ideal (null se não precisa repor ou sem ideal). */
            Integer sugestaoReposicao,
            boolean ativo,
            Ref categoria,
            /** O mais barato por unidade primeiro; sem preço e inativos no fim. */
            List<FornecedorPrecoResponse> fornecedores,
            Long versao,
            OffsetDateTime criadoEm,
            OffsetDateTime atualizadoEm
    ) {
        public static ProdutoResponse from(Produto p) {
            var cat = p.getCategoria();
            return new ProdutoResponse(
                    p.getId(), p.getSku(), p.getNome(), p.getDescricao(), p.getUnidade(),
                    p.getPrecoCusto(), p.getPrecoVenda(), p.getQuantidade(), p.getEstoqueMinimo(),
                    p.getEstoqueIdeal(), p.isAbaixoDoMinimo(), p.getSugestaoReposicao(), p.isAtivo(),
                    cat == null ? null : new Ref(cat.getId(), cat.getNome()),
                    p.getFornecedoresPorPreco().stream().map(FornecedorPrecoResponse::from).toList(),
                    p.getVersao(), p.getCriadoEm(), p.getAtualizadoEm());
        }
    }
}
