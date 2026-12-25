package br.com.estoque.controller;

import br.com.estoque.dto.UsuarioDtos.RedefinirSenhaRequest;
import br.com.estoque.dto.UsuarioDtos.UsuarioAtualizacaoRequest;
import br.com.estoque.dto.UsuarioDtos.UsuarioCriacaoRequest;
import br.com.estoque.dto.UsuarioDtos.UsuarioResponse;
import br.com.estoque.security.UsuarioLogado;
import br.com.estoque.service.UsuarioService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;

/** Gestão de usuários: somente ADMIN. */
@RestController
@RequestMapping("/api/usuarios")
@Tag(name = "Usuários")
@PreAuthorize("hasRole('ADMIN')")
public class UsuarioController {

    private final UsuarioService service;

    public UsuarioController(UsuarioService service) {
        this.service = service;
    }

    @GetMapping
    public List<UsuarioResponse> listar() {
        return service.listar();
    }

    @GetMapping("/{id}")
    public UsuarioResponse buscar(@PathVariable Long id) {
        return service.buscar(id);
    }

    @PostMapping
    public ResponseEntity<UsuarioResponse> criar(@Valid @RequestBody UsuarioCriacaoRequest req) {
        UsuarioResponse criado = service.criar(req);
        var location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(criado.id()).toUri();
        return ResponseEntity.created(location).body(criado);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Atualiza nome, e-mail, perfil e status (ativo/inativo)")
    public UsuarioResponse atualizar(@PathVariable Long id, @Valid @RequestBody UsuarioAtualizacaoRequest req,
                                     Authentication authentication) {
        return service.atualizar(id, req, UsuarioLogado.id(authentication));
    }

    @PatchMapping("/{id}/senha")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Define uma senha provisória, trocada no próximo acesso")
    public void redefinirSenha(@PathVariable Long id, @Valid @RequestBody RedefinirSenhaRequest req) {
        service.redefinirSenha(id, req.novaSenha());
    }

    @GetMapping("/verificacao")
    @Operation(summary = "Ids dos usuários com a verificação em duas etapas ativada")
    public List<Long> comVerificacao() {
        return service.comVerificacao();
    }

    @DeleteMapping("/{id}/verificacao")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Remove a verificação em duas etapas de quem perdeu ou trocou o celular")
    public void removerVerificacao(@PathVariable Long id, Authentication authentication) {
        service.removerVerificacao(id, UsuarioLogado.id(authentication));
    }
}
