package br.com.estoque.controller;

import br.com.estoque.dto.UsuarioDtos.UsuarioLogadoResponse;
import br.com.estoque.dto.UsuarioDtos.VerificacaoResponse;
import br.com.estoque.security.UsuarioLogado;
import br.com.estoque.service.UsuarioService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Login, saída e troca de senha são feitos no Keycloak. */
@RestController
@RequestMapping("/api/auth")
@Tag(name = "Autenticação")
public class AuthController {

    private final UsuarioService usuarioService;

    public AuthController(UsuarioService usuarioService) {
        this.usuarioService = usuarioService;
    }

    @GetMapping("/me")
    @Operation(summary = "Dados e permissões do usuário logado")
    public UsuarioLogadoResponse me(Authentication authentication) {
        return usuarioService.logado(UsuarioLogado.id(authentication));
    }

    @GetMapping("/verificacao")
    @Operation(summary = "Se o usuário logado usa a verificação em duas etapas")
    public VerificacaoResponse verificacao(Authentication authentication) {
        return usuarioService.verificacao(UsuarioLogado.id(authentication));
    }
}
