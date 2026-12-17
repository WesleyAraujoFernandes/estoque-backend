package br.com.estoque.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class AuthDtos {

        private AuthDtos() {
        }

        public record LoginRequest(
                        @NotBlank(message = "E-mail é obrigatório") String email,

                        @NotBlank(message = "Senha é obrigatória") String senha) {
        }

        /**
         * Resposta do login: o Angular guarda o token e o envia em "Authorization:
         * Bearer ...".
         */
        public record TokenResponse(String token, String tipo, Instant expiraEm, UsuarioDtos.UsuarioResponse usuario) {
        }

        public record AlterarMinhaSenhaRequest(
                        @NotBlank(message = "Senha atual é obrigatória") String senhaAtual,

                        @NotBlank(message = "Nova senha é obrigatória") @Size(min = 8, max = 72, message = "Nova senha deve ter entre 8 e 72 caracteres") String novaSenha) {
        }
}
