package br.com.estoque.controller;

import br.com.estoque.domain.Modulo;
import br.com.estoque.dto.PerfilDtos.ModuloResponse;
import br.com.estoque.dto.PerfilDtos.PerfilRequest;
import br.com.estoque.dto.PerfilDtos.PerfilResponse;
import br.com.estoque.service.PerfilService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.Arrays;
import java.util.List;

/** Perfis de acesso: só o administrador. */
@RestController
@RequestMapping("/api/perfis")
@Tag(name = "Perfis de acesso")
@PreAuthorize("hasRole('ADMIN')")
public class PerfilController {

    private final PerfilService service;

    public PerfilController(PerfilService service) {
        this.service = service;
    }

    @GetMapping
    public List<PerfilResponse> listar() {
        return service.listar();
    }

    @GetMapping("/modulos")
    @Operation(summary = "Módulos que podem ser liberados e as ações de cada um")
    public List<ModuloResponse> modulos() {
        return Arrays.stream(Modulo.values()).map(ModuloResponse::from).toList();
    }

    @GetMapping("/{id}")
    public PerfilResponse buscar(@PathVariable Long id) {
        return service.buscar(id);
    }

    @PostMapping
    public ResponseEntity<PerfilResponse> criar(@Valid @RequestBody PerfilRequest req) {
        PerfilResponse criado = service.criar(req);
        var location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(criado.id()).toUri();
        return ResponseEntity.created(location).body(criado);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Altera o perfil; vale na hora para quem já está no sistema")
    public PerfilResponse atualizar(@PathVariable Long id, @Valid @RequestBody PerfilRequest req) {
        return service.atualizar(id, req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Exclui um perfil sem usuários")
    public void excluir(@PathVariable Long id) {
        service.excluir(id);
    }
}
