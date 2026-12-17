package br.com.estoque.dto;

import br.com.estoque.domain.Categoria;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

public final class CategoriaDtos {

    private CategoriaDtos() {
    }

    public record CategoriaRequest(
            @NotBlank(message = "Nome é obrigatório")
            @Size(max = 100, message = "Nome deve ter no máximo 100 caracteres")
            String nome,

            @Size(max = 500, message = "Descrição deve ter no máximo 500 caracteres")
            String descricao
    ) {
    }

    public record CategoriaResponse(Long id, String nome, String descricao, OffsetDateTime criadoEm) {
        public static CategoriaResponse from(Categoria c) {
            return new CategoriaResponse(c.getId(), c.getNome(), c.getDescricao(), c.getCriadoEm());
        }
    }
}
