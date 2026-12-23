package br.com.estoque.controller;

import br.com.estoque.dto.FornecedorDtos.FornecedorRequest;
import br.com.estoque.dto.FornecedorDtos.FornecedorResponse;
import br.com.estoque.dto.PageResponse;
import br.com.estoque.security.ConsultaCompartilhada;
import br.com.estoque.service.FornecedorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/fornecedores")
@Tag(name = "Fornecedores")
public class FornecedorController {

    private final FornecedorService service;

    public FornecedorController(FornecedorService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize(ConsultaCompartilhada.FORNECEDORES)
    public PageResponse<FornecedorResponse> listar(
            @RequestParam(required = false) String nome,
            @PageableDefault(size = 20, sort = "nome", direction = Sort.Direction.ASC) Pageable pageable) {
        return service.listar(nome, pageable);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('FORNECEDORES_CONSULTAR')")
    public FornecedorResponse buscar(@PathVariable Long id) {
        return service.buscar(id);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('FORNECEDORES_INCLUIR')")
    public ResponseEntity<FornecedorResponse> criar(@Valid @RequestBody FornecedorRequest req) {
        FornecedorResponse criado = service.criar(req);
        var location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(criado.id()).toUri();
        return ResponseEntity.created(location).body(criado);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('FORNECEDORES_ALTERAR')")
    public FornecedorResponse atualizar(@PathVariable Long id, @Valid @RequestBody FornecedorRequest req) {
        return service.atualizar(id, req);
    }

    @PatchMapping("/{id}/ativar")
    @PreAuthorize("hasAuthority('FORNECEDORES_EXCLUIR')")
    public FornecedorResponse ativar(@PathVariable Long id) {
        return service.alterarStatus(id, true);
    }

    @PatchMapping("/{id}/inativar")
    @PreAuthorize("hasAuthority('FORNECEDORES_EXCLUIR')")
    public FornecedorResponse inativar(@PathVariable Long id) {
        return service.alterarStatus(id, false);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('FORNECEDORES_EXCLUIR')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Exclui o fornecedor, ou apenas o inativa se houver produtos vinculados ou compras registradas")
    public void excluir(@PathVariable Long id) {
        service.excluir(id);
    }
}
