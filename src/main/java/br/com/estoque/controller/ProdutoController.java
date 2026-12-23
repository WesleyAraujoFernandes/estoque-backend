package br.com.estoque.controller;

import br.com.estoque.dto.PageResponse;
import br.com.estoque.dto.ProdutoDtos.ProdutoRequest;
import br.com.estoque.dto.ProdutoDtos.ProdutoResponse;
import br.com.estoque.security.ConsultaCompartilhada;
import br.com.estoque.service.ProdutoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;

@RestController
@RequestMapping("/api/produtos")
@Tag(name = "Produtos")
public class ProdutoController {

    private final ProdutoService service;

    public ProdutoController(ProdutoService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize(ConsultaCompartilhada.PRODUTOS)
    @Operation(summary = "Lista produtos com filtros e paginação (?page=0&size=20&sort=nome,asc)")
    public PageResponse<ProdutoResponse> listar(
            @RequestParam(required = false) String busca,
            @RequestParam(required = false) Long categoriaId,
            @RequestParam(required = false) Long fornecedorId,
            @RequestParam(required = false) Boolean ativo,
            @RequestParam(required = false) Boolean abaixoDoMinimo,
            @PageableDefault(size = 20, sort = "nome", direction = Sort.Direction.ASC) Pageable pageable) {
        var filtro = new ProdutoService.Filtro(busca, categoriaId, fornecedorId, ativo, abaixoDoMinimo);
        return service.listar(filtro, pageable);
    }

    @GetMapping("/reposicao")
    @PreAuthorize("hasAuthority('PRODUTOS_CONSULTAR')")
    @Operation(summary = "Produtos ativos no estoque mínimo ou abaixo, do mais crítico para o menos")
    public List<ProdutoResponse> reposicao() {
        return service.reposicao();
    }

    @GetMapping("/{id}")
    @PreAuthorize(ConsultaCompartilhada.PRODUTOS)
    public ProdutoResponse buscar(@PathVariable Long id) {
        return service.buscar(id);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('PRODUTOS_INCLUIR')")
    @Operation(summary = "Cadastra produto; 'estoqueInicial' gera uma entrada automática")
    public ResponseEntity<ProdutoResponse> criar(@Valid @RequestBody ProdutoRequest req) {
        ProdutoResponse criado = service.criar(req);
        var location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(criado.id()).toUri();
        return ResponseEntity.created(location).body(criado);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('PRODUTOS_ALTERAR')")
    @Operation(summary = "Atualiza o cadastro (o saldo só muda via movimentações)")
    public ProdutoResponse atualizar(@PathVariable Long id, @Valid @RequestBody ProdutoRequest req) {
        return service.atualizar(id, req);
    }

    @PatchMapping("/{id}/ativar")
    @PreAuthorize("hasAuthority('PRODUTOS_EXCLUIR')")
    public ProdutoResponse ativar(@PathVariable Long id) {
        return service.alterarStatus(id, true);
    }

    @PatchMapping("/{id}/inativar")
    @PreAuthorize("hasAuthority('PRODUTOS_EXCLUIR')")
    public ProdutoResponse inativar(@PathVariable Long id) {
        return service.alterarStatus(id, false);
    }
}
