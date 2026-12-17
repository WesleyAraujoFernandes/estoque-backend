package br.com.estoque.controller;

import br.com.estoque.domain.Usuario;
import br.com.estoque.dto.AuthDtos.AlterarMinhaSenhaRequest;
import br.com.estoque.dto.AuthDtos.LoginRequest;
import br.com.estoque.dto.AuthDtos.TokenResponse;
import br.com.estoque.dto.UsuarioDtos.UsuarioResponse;
import br.com.estoque.repository.UsuarioRepository;
import br.com.estoque.security.JwtService;
import br.com.estoque.security.UsuarioLogado;
import br.com.estoque.service.UsuarioService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Autenticação")
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final UsuarioRepository usuarioRepository;
    private final UsuarioService usuarioService;
    private final JwtService jwtService;

    public AuthController(AuthenticationManager authenticationManager, UsuarioRepository usuarioRepository,
            UsuarioService usuarioService, JwtService jwtService) {
        this.authenticationManager = authenticationManager;
        this.usuarioRepository = usuarioRepository;
        this.usuarioService = usuarioService;
        this.jwtService = jwtService;
    }

    @PostMapping("/login")
    @SecurityRequirements // rota pública: não exige token no Swagger
    @Operation(summary = "Autentica com e-mail e senha e devolve o token JWT")
    public TokenResponse login(@Valid @RequestBody LoginRequest req) {
        // Lança BadCredentialsException/DisabledException (401) se e-mail, senha ou
        // status não conferirem
        authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(req.email().trim(), req.senha()));
        Usuario usuario = usuarioRepository.findByEmailIgnoreCase(req.email().trim()).orElseThrow();
        JwtService.TokenGerado token = jwtService.gerar(usuario);
        return new TokenResponse(token.token(), "Bearer", token.expiraEm(), UsuarioResponse.from(usuario));
    }

    @GetMapping("/me")
    @Operation(summary = "Dados do usuário logado")
    public UsuarioResponse me(Authentication authentication) {
        return usuarioService.buscar(UsuarioLogado.id(authentication));
    }

    @PatchMapping("/senha")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Troca a senha do usuário logado (exige a senha atual)")
    public void alterarMinhaSenha(@Valid @RequestBody AlterarMinhaSenhaRequest req, Authentication authentication) {
        usuarioService.alterarMinhaSenha(UsuarioLogado.id(authentication), req.senhaAtual(), req.novaSenha());
    }
}
