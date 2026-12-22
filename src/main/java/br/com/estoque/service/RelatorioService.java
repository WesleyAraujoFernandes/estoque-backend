package br.com.estoque.service;

import br.com.estoque.domain.FormaPagamento;
import br.com.estoque.domain.TipoComanda;
import br.com.estoque.domain.UnidadeMedida;
import br.com.estoque.dto.RelatorioDtos.AjusteEstoque;
import br.com.estoque.dto.RelatorioDtos.CancelamentosResponse;
import br.com.estoque.dto.RelatorioDtos.ComandaCancelada;
import br.com.estoque.dto.RelatorioDtos.EstoqueResponse;
import br.com.estoque.dto.RelatorioDtos.ItemRetirado;
import br.com.estoque.dto.RelatorioDtos.PosicaoEstoque;
import br.com.estoque.dto.RelatorioDtos.ProdutoVendido;
import br.com.estoque.dto.RelatorioDtos.ProdutosVendidosResponse;
import br.com.estoque.dto.RelatorioDtos.VendaPorDia;
import br.com.estoque.dto.RelatorioDtos.VendaPorForma;
import br.com.estoque.dto.RelatorioDtos.VendaPorHora;
import br.com.estoque.dto.RelatorioDtos.VendaPorTipo;
import br.com.estoque.dto.RelatorioDtos.VendasResponse;
import br.com.estoque.exception.RegraNegocioException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Relatórios gerenciais (só leitura, consultas agregadas direto no banco).
 * Períodos em datas locais do fuso app.zona, fim inclusivo.
 */
@Service
@Transactional(readOnly = true)
public class RelatorioService {

    /** Um ano e um dia: cobre "de 1º/jan a 1º/jan do ano seguinte". */
    static final int MAXIMO_DIAS = 367;

    private final NamedParameterJdbcTemplate jdbc;
    private final ZoneId zona;

    public RelatorioService(NamedParameterJdbcTemplate jdbc, @Value("${app.zona:America/Sao_Paulo}") String zona) {
        this.jdbc = jdbc;
        this.zona = ZoneId.of(zona);
    }

    // ---------- Vendas ----------

    public VendasResponse vendas(LocalDate inicio, LocalDate fim) {
        var p = periodo(inicio, fim);

        var resumo = jdbc.queryForMap("""
                SELECT count(*) AS comandas,
                       coalesce(sum(subtotal), 0) AS subtotal,
                       coalesce(sum(taxa_servico), 0) AS taxa,
                       coalesce(sum(desconto), 0) AS desconto,
                       coalesce(sum(total), 0) AS total,
                       coalesce(sum(troco), 0) AS troco
                FROM comanda
                WHERE status = 'FECHADA' AND encerrada_em >= :ini AND encerrada_em < :fim
                """, p);
        long comandas = ((Number) resumo.get("comandas")).longValue();
        BigDecimal faturamento = dinheiro(resumo.get("total"));

        Map<FormaPagamento, BigDecimal> porForma = new EnumMap<>(FormaPagamento.class);
        jdbc.query("""
                SELECT pg.forma, sum(pg.valor) AS valor
                FROM comanda_pagamento pg
                JOIN comanda c ON c.id = pg.comanda_id
                WHERE c.status = 'FECHADA' AND c.encerrada_em >= :ini AND c.encerrada_em < :fim
                GROUP BY pg.forma
                """, p, rs -> {
            porForma.put(FormaPagamento.valueOf(rs.getString("forma")), rs.getBigDecimal("valor"));
        });
        // O troco sai do dinheiro recebido: o que fica no caixa é o valor da venda.
        BigDecimal troco = dinheiro(resumo.get("troco"));
        if (troco.signum() > 0) {
            porForma.computeIfPresent(FormaPagamento.DINHEIRO, (f, v) -> v.subtract(troco));
        }

        Map<LocalDate, VendaPorDia> dias = new HashMap<>();
        jdbc.query("""
                SELECT (encerrada_em AT TIME ZONE :zona)::date AS dia, count(*) AS comandas, sum(total) AS total
                FROM comanda
                WHERE status = 'FECHADA' AND encerrada_em >= :ini AND encerrada_em < :fim
                GROUP BY dia
                """, p, rs -> {
            LocalDate dia = rs.getObject("dia", LocalDate.class);
            dias.put(dia, new VendaPorDia(dia, rs.getLong("comandas"), dinheiro(rs.getBigDecimal("total"))));
        });
        List<VendaPorDia> porDia = new ArrayList<>();
        for (LocalDate d = inicio; !d.isAfter(fim); d = d.plusDays(1)) {
            porDia.add(dias.getOrDefault(d, new VendaPorDia(d, 0, BigDecimal.ZERO.setScale(2))));
        }

        List<VendaPorTipo> porTipo = jdbc.query("""
                SELECT tipo, count(*) AS comandas, sum(total) AS total
                FROM comanda
                WHERE status = 'FECHADA' AND encerrada_em >= :ini AND encerrada_em < :fim
                GROUP BY tipo
                ORDER BY tipo DESC
                """, p, (rs, n) -> new VendaPorTipo(TipoComanda.valueOf(rs.getString("tipo")),
                rs.getLong("comandas"), dinheiro(rs.getBigDecimal("total"))));

        VendaPorHora[] porHora = new VendaPorHora[24];
        jdbc.query("""
                SELECT extract(HOUR FROM encerrada_em AT TIME ZONE :zona)::int AS hora,
                       count(*) AS comandas, sum(total) AS total
                FROM comanda
                WHERE status = 'FECHADA' AND encerrada_em >= :ini AND encerrada_em < :fim
                GROUP BY hora
                """, p, rs -> {
            int h = rs.getInt("hora");
            porHora[h] = new VendaPorHora(h, rs.getLong("comandas"), dinheiro(rs.getBigDecimal("total")));
        });
        for (int h = 0; h < 24; h++) {
            if (porHora[h] == null) {
                porHora[h] = new VendaPorHora(h, 0, BigDecimal.ZERO.setScale(2));
            }
        }

        return new VendasResponse(inicio, fim, comandas,
                dinheiro(resumo.get("subtotal")), dinheiro(resumo.get("taxa")), dinheiro(resumo.get("desconto")),
                faturamento,
                comandas == 0 ? BigDecimal.ZERO.setScale(2)
                        : faturamento.divide(BigDecimal.valueOf(comandas), 2, RoundingMode.HALF_UP),
                porForma.entrySet().stream().map(e -> new VendaPorForma(e.getKey(), dinheiro(e.getValue()))).toList(),
                porTipo,
                porDia,
                List.of(porHora));
    }

    // ---------- Produtos mais vendidos ----------

    public ProdutosVendidosResponse produtosVendidos(LocalDate inicio, LocalDate fim) {
        var p = periodo(inicio, fim);
        List<ProdutoVendido> produtos = jdbc.query("""
                SELECT pr.id, pr.sku, pr.nome, cat.nome AS categoria, pr.unidade,
                       sum(i.quantidade) AS quantidade,
                       sum(i.quantidade * i.preco_unitario) AS faturamento,
                       sum(i.quantidade * i.custo_unitario) AS custo
                FROM comanda_item i
                JOIN comanda c ON c.id = i.comanda_id
                JOIN produto pr ON pr.id = i.produto_id
                JOIN categoria cat ON cat.id = pr.categoria_id
                WHERE c.status = 'FECHADA' AND NOT i.cancelado
                  AND c.encerrada_em >= :ini AND c.encerrada_em < :fim
                GROUP BY pr.id, cat.nome
                ORDER BY faturamento DESC, quantidade DESC, pr.nome
                """, p, (rs, n) -> {
            BigDecimal fat = dinheiro(rs.getBigDecimal("faturamento"));
            BigDecimal custo = dinheiro(rs.getBigDecimal("custo"));
            BigDecimal margem = fat.subtract(custo);
            return new ProdutoVendido(rs.getLong("id"), rs.getString("sku"), rs.getString("nome"),
                    rs.getString("categoria"), UnidadeMedida.valueOf(rs.getString("unidade")),
                    rs.getLong("quantidade"), fat, custo, margem, percentual(margem, fat));
        });
        BigDecimal fat = soma(produtos.stream().map(ProdutoVendido::faturamento).toList());
        BigDecimal custo = soma(produtos.stream().map(ProdutoVendido::custoEstimado).toList());
        return new ProdutosVendidosResponse(inicio, fim,
                produtos.stream().mapToLong(ProdutoVendido::quantidade).sum(),
                fat, custo, fat.subtract(custo), produtos);
    }

    // ---------- Posição do estoque ----------

    /** Produtos ativos, opcionalmente de um tipo e/ou só os que estão no mínimo ou abaixo. */
    public EstoqueResponse estoque(Long categoriaId, boolean somenteAbaixoDoMinimo) {
        var p = new MapSqlParameterSource()
                .addValue("categoria", categoriaId)
                .addValue("abaixo", somenteAbaixoDoMinimo);
        List<PosicaoEstoque> itens = jdbc.query("""
                SELECT pr.id, pr.sku, pr.nome, cat.id AS categoria_id, cat.nome AS categoria, pr.unidade,
                       pr.quantidade, pr.estoque_minimo, pr.estoque_ideal, pr.preco_custo, pr.preco_venda
                FROM produto pr
                JOIN categoria cat ON cat.id = pr.categoria_id
                WHERE pr.ativo
                  AND (CAST(:categoria AS BIGINT) IS NULL OR cat.id = :categoria)
                  AND (NOT :abaixo OR pr.quantidade <= pr.estoque_minimo)
                ORDER BY cat.nome, pr.nome
                """, p, (rs, n) -> {
            int qtd = rs.getInt("quantidade");
            int minimo = rs.getInt("estoque_minimo");
            Integer ideal = rs.getObject("estoque_ideal", Integer.class);
            boolean abaixo = qtd <= minimo;
            BigDecimal custo = rs.getBigDecimal("preco_custo");
            BigDecimal venda = rs.getBigDecimal("preco_venda");
            return new PosicaoEstoque(rs.getLong("id"), rs.getString("sku"), rs.getString("nome"),
                    rs.getLong("categoria_id"), rs.getString("categoria"),
                    UnidadeMedida.valueOf(rs.getString("unidade")), qtd, minimo, ideal,
                    abaixo && ideal != null ? ideal - Math.max(qtd, 0) : null, custo, venda,
                    dinheiro(custo.multiply(BigDecimal.valueOf(qtd))),
                    dinheiro(venda.multiply(BigDecimal.valueOf(qtd))),
                    abaixo);
        });
        return new EstoqueResponse(itens.size(),
                itens.stream().mapToLong(PosicaoEstoque::quantidade).sum(),
                itens.stream().filter(PosicaoEstoque::abaixoDoMinimo).count(),
                soma(itens.stream().map(PosicaoEstoque::valorCusto).toList()),
                soma(itens.stream().map(PosicaoEstoque::valorVenda).toList()),
                itens);
    }

    // ---------- Cancelamentos e ajustes ----------

    public CancelamentosResponse cancelamentos(LocalDate inicio, LocalDate fim) {
        var p = periodo(inicio, fim);

        List<ComandaCancelada> comandas = jdbc.query("""
                SELECT c.id, c.tipo, c.numero, c.mesa, c.cliente, c.total IS NOT NULL AS estornada,
                       coalesce(c.total, c.subtotal, 0) AS valor, c.motivo_cancelamento,
                       u.nome AS usuario, c.cancelada_em
                FROM comanda c
                LEFT JOIN usuario u ON u.id = c.cancelada_por_id
                WHERE c.status = 'CANCELADA' AND c.cancelada_em >= :ini AND c.cancelada_em < :fim
                ORDER BY c.cancelada_em DESC
                """, p, (rs, n) -> new ComandaCancelada(rs.getLong("id"),
                TipoComanda.valueOf(rs.getString("tipo")), rs.getInt("numero"),
                rs.getString("mesa"), rs.getString("cliente"), rs.getBoolean("estornada"),
                dinheiro(rs.getBigDecimal("valor")), rs.getString("motivo_cancelamento"),
                rs.getString("usuario"), data(rs, "cancelada_em")));

        // Itens cancelados e quantidades diminuídas (botão −). Aumentos não entram.
        List<ItemRetirado> itens = jdbc.query("""
                SELECT * FROM (
                    SELECT c.id AS comanda_id, c.numero, pr.nome AS produto,
                           i.quantidade AS anterior, 0 AS nova,
                           i.quantidade * i.preco_unitario AS valor,
                           u.nome AS usuario, i.cancelado_em AS quando
                    FROM comanda_item i
                    JOIN comanda c ON c.id = i.comanda_id
                    JOIN produto pr ON pr.id = i.produto_id
                    LEFT JOIN usuario u ON u.id = i.cancelado_por_id
                    WHERE i.cancelado AND i.cancelado_em >= :ini AND i.cancelado_em < :fim
                    UNION ALL
                    SELECT c.id, c.numero, pr.nome,
                           a.quantidade_anterior, a.quantidade_nova,
                           (a.quantidade_anterior - a.quantidade_nova) * i.preco_unitario,
                           u.nome, a.alterado_em
                    FROM comanda_item_alteracao a
                    JOIN comanda_item i ON i.id = a.comanda_item_id
                    JOIN comanda c ON c.id = i.comanda_id
                    JOIN produto pr ON pr.id = i.produto_id
                    LEFT JOIN usuario u ON u.id = a.usuario_id
                    WHERE a.quantidade_nova < a.quantidade_anterior
                      AND a.alterado_em >= :ini AND a.alterado_em < :fim
                ) x
                ORDER BY quando DESC
                """, p, (rs, n) -> new ItemRetirado(rs.getLong("comanda_id"), rs.getInt("numero"),
                rs.getString("produto"), rs.getInt("anterior"), rs.getInt("nova"),
                dinheiro(rs.getBigDecimal("valor")), rs.getString("usuario"), data(rs, "quando")));

        List<AjusteEstoque> ajustes = jdbc.query("""
                SELECT m.id, pr.sku, pr.nome, m.saldo_anterior, m.saldo_posterior, m.custo_produto,
                       m.observacao, m.data_movimentacao
                FROM movimentacao m
                JOIN produto pr ON pr.id = m.produto_id
                WHERE m.tipo = 'AJUSTE' AND m.data_movimentacao >= :ini AND m.data_movimentacao < :fim
                ORDER BY m.data_movimentacao DESC
                """, p, (rs, n) -> {
            int dif = rs.getInt("saldo_posterior") - rs.getInt("saldo_anterior");
            return new AjusteEstoque(rs.getLong("id"), rs.getString("sku"), rs.getString("nome"),
                    rs.getInt("saldo_anterior"), rs.getInt("saldo_posterior"), dif,
                    dinheiro(rs.getBigDecimal("custo_produto").multiply(BigDecimal.valueOf(dif))),
                    rs.getString("observacao"), data(rs, "data_movimentacao"));
        });
        BigDecimal perdas = soma(ajustes.stream().map(AjusteEstoque::valorCusto).filter(v -> v.signum() < 0).toList());

        return new CancelamentosResponse(inicio, fim, comandas, itens, ajustes, perdas.negate());
    }

    // ---------- Apoio ----------

    private MapSqlParameterSource periodo(LocalDate inicio, LocalDate fim) {
        if (inicio == null || fim == null) {
            throw new RegraNegocioException("Informe o período (data inicial e final)");
        }
        if (fim.isBefore(inicio)) {
            throw new RegraNegocioException("A data final é anterior à inicial");
        }
        if (ChronoUnit.DAYS.between(inicio, fim) + 1 > MAXIMO_DIAS) {
            throw new RegraNegocioException("Escolha um período de até um ano");
        }
        return new MapSqlParameterSource()
                .addValue("ini", inicio.atStartOfDay(zona).toOffsetDateTime())
                .addValue("fim", fim.plusDays(1).atStartOfDay(zona).toOffsetDateTime())
                .addValue("zona", zona.getId());
    }

    private static OffsetDateTime data(ResultSet rs, String coluna) throws SQLException {
        return rs.getObject(coluna, OffsetDateTime.class);
    }

    private static BigDecimal dinheiro(Object v) {
        BigDecimal b = v == null ? BigDecimal.ZERO : v instanceof BigDecimal bd ? bd : new BigDecimal(v.toString());
        return b.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal soma(List<BigDecimal> valores) {
        return valores.stream().reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal percentual(BigDecimal parte, BigDecimal todo) {
        return todo.signum() == 0 ? null
                : parte.multiply(BigDecimal.valueOf(100)).divide(todo, 1, RoundingMode.HALF_UP);
    }
}
