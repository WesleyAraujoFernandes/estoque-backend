package br.com.estoque.dto;

import br.com.estoque.domain.Acao;
import br.com.estoque.domain.Modulo;
import br.com.estoque.domain.Perfil;
import br.com.estoque.domain.Permissao;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Collection;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public final class PerfilDtos {

    private PerfilDtos() {
    }

    /** @param permissoes ações liberadas por módulo; módulo ausente fica sem acesso */
    public record PerfilRequest(
            @NotBlank(message = "Nome é obrigatório")
            @Size(max = 50, message = "Nome deve ter no máximo 50 caracteres")
            String nome,

            @Size(max = 200, message = "Descrição deve ter no máximo 200 caracteres")
            String descricao,

            @NotNull(message = "Permissões são obrigatórias")
            Map<Modulo, Set<Acao>> permissoes
    ) {
    }

    public record PerfilResponse(Long id, String nome, String descricao, boolean admin, long usuarios,
                                 Map<Modulo, Set<Acao>> permissoes) {
        public static PerfilResponse from(Perfil p, long usuarios) {
            return new PerfilResponse(p.getId(), p.getNome(), p.getDescricao(), p.isAdmin(), usuarios,
                    porModulo(p.getPermissoes()));
        }
    }

    /** Módulo que pode ser liberado, com as ações que existem nele. */
    public record ModuloResponse(Modulo codigo, String nome, String secao, String observacao, Set<Acao> acoes) {
        public static ModuloResponse from(Modulo m) {
            return new ModuloResponse(m, m.getNome(), m.getSecao(), m.getObservacao(), m.getAcoes());
        }
    }

    private static Map<Modulo, Set<Acao>> porModulo(Collection<Permissao> permissoes) {
        Map<Modulo, Set<Acao>> mapa = new TreeMap<>();
        permissoes.forEach(p -> mapa.computeIfAbsent(p.modulo(), m -> EnumSet.noneOf(Acao.class)).add(p.acao()));
        return mapa;
    }
}
