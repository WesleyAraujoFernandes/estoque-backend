package br.com.estoque.dto;

import br.com.estoque.domain.Permissao;
import br.com.estoque.domain.Usuario;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;
import java.util.List;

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
            Long perfilId,

            /** Garçom que vai usar este login; null se não for um garçom. */
            Long garcomId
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
            Long perfilId,

            @NotNull(message = "Ativo é obrigatório")
            Boolean ativo,

            /** Garçom que usa este login; null desfaz a ligação. */
            Long garcomId
    ) {
    }

    public record RedefinirSenhaRequest(
            @NotBlank(message = "Nova senha é obrigatória")
            @Size(min = 8, max = 72, message = "Nova senha deve ter entre 8 e 72 caracteres")
            String novaSenha
    ) {
    }

    /** @param perfil nome do perfil de acesso */
    public record UsuarioResponse(Long id, String nome, String email, Long perfilId, String perfil, Ref garcom,
                                  boolean ativo, OffsetDateTime criadoEm) {
        public static UsuarioResponse from(Usuario u) {
            return new UsuarioResponse(u.getId(), u.getNome(), u.getEmail(), u.getPerfil().getId(),
                    u.getPerfil().getNome(), refGarcom(u), u.isAtivo(), u.getCriadoEm());
        }
    }

    /**
     * Verificação em duas etapas do usuário logado.
     *
     * @param autenticadorId identificador no Keycloak, usado para desativar; null se não estiver ativa
     */
    public record VerificacaoResponse(boolean ativa, String autenticadorId) {
    }

    public record ModoEscuroRequest(@NotNull(message = "Informe o modo") Boolean modoEscuro) {
    }

    private static Ref refGarcom(Usuario u) {
        return u.getGarcom() == null ? null : new Ref(u.getGarcom().getId(), u.getGarcom().getNome());
    }

    /**
     * @param garcom     garçom ligado a este login, ou null
     * @param permissoes o que o usuário pode fazer, no formato MODULO_ACAO (ex.: PRODUTOS_CONSULTAR)
     */
    public record UsuarioLogadoResponse(Long id, String nome, String email, String perfil, boolean admin,
                                        boolean modoEscuro, Ref garcom, List<String> permissoes) {
        public static UsuarioLogadoResponse from(Usuario u) {
            return new UsuarioLogadoResponse(u.getId(), u.getNome(), u.getEmail(), u.getPerfil().getNome(),
                    u.getPerfil().isAdmin(), u.isModoEscuro(), refGarcom(u),
                    u.getPerfil().getPermissoes().stream().map(Permissao::codigo).sorted().toList());
        }
    }
}
