package br.com.estoque.dto;

import br.com.estoque.domain.Perfil;
import br.com.estoque.domain.Usuario;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

public final class UsuarioDtos {

    private UsuarioDtos() {
    }

    public record UsuarioCriacaoRequest(
            @NotBlank(message = "Nome é obrigatório")
            @Size(max = 100, message = "Nome deve ter no máximo 100 caracteres")
            String nome,

            @NotBlank(message = "E-mail é obrigatório")
            @Email(message = "E-mail inválido")
            @Size(max = 150, message = "E-mail deve ter no máximo 150 caracteres")
            String email,

            @NotBlank(message = "Senha é obrigatória")
            @Size(min = 8, max = 72, message = "Senha deve ter entre 8 e 72 caracteres")
            String senha,

            @NotNull(message = "Perfil é obrigatório")
            Perfil perfil
    ) {
    }

    public record UsuarioAtualizacaoRequest(
            @NotBlank(message = "Nome é obrigatório")
            @Size(max = 100, message = "Nome deve ter no máximo 100 caracteres")
            String nome,

            @NotBlank(message = "E-mail é obrigatório")
            @Email(message = "E-mail inválido")
            @Size(max = 150, message = "E-mail deve ter no máximo 150 caracteres")
            String email,

            @NotNull(message = "Perfil é obrigatório")
            Perfil perfil,

            @NotNull(message = "Ativo é obrigatório")
            Boolean ativo
    ) {
    }

    public record RedefinirSenhaRequest(
            @NotBlank(message = "Nova senha é obrigatória")
            @Size(min = 8, max = 72, message = "Nova senha deve ter entre 8 e 72 caracteres")
            String novaSenha
    ) {
    }

    /** Nunca expõe o hash da senha. */
    public record UsuarioResponse(Long id, String nome, String email, Perfil perfil, boolean ativo,
                                  OffsetDateTime criadoEm) {
        public static UsuarioResponse from(Usuario u) {
            return new UsuarioResponse(u.getId(), u.getNome(), u.getEmail(), u.getPerfil(), u.isAtivo(),
                    u.getCriadoEm());
        }
    }
}
