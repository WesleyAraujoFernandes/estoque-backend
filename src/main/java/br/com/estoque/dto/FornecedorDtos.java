package br.com.estoque.dto;

import br.com.estoque.domain.Fornecedor;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

public final class FornecedorDtos {

    private FornecedorDtos() {
    }

    public record FornecedorRequest(
            @NotBlank(message = "Nome é obrigatório")
            @Size(max = 150, message = "Nome deve ter no máximo 150 caracteres")
            String nome,

            @Pattern(regexp = "^$|\\d{14}", message = "CNPJ deve conter 14 dígitos (somente números)")
            String cnpj,

            @Email(message = "E-mail inválido")
            @Size(max = 150)
            String email,

            @Size(max = 20, message = "Telefone deve ter no máximo 20 caracteres")
            String telefone,

            /** Pessoa com quem falar no fornecedor. */
            @Size(max = 100, message = "Nome do contato deve ter no máximo 100 caracteres")
            String nomeContato
    ) {
    }

    public record FornecedorResponse(Long id, String nome, String cnpj, String email, String telefone,
                                     String nomeContato, boolean ativo, OffsetDateTime criadoEm) {
        public static FornecedorResponse from(Fornecedor f) {
            return new FornecedorResponse(f.getId(), f.getNome(), f.getCnpj(), f.getEmail(),
                    f.getTelefone(), f.getNomeContato(), f.isAtivo(), f.getCriadoEm());
        }
    }
}
