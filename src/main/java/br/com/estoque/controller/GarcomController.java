package br.com.estoque.controller;

import br.com.estoque.dto.GarcomDtos.DescontoRequest;
import br.com.estoque.dto.GarcomDtos.DescontoResponse;
import br.com.estoque.dto.GarcomDtos.ExtratoResponse;
import br.com.estoque.dto.GarcomDtos.GarcomRequest;
import br.com.estoque.dto.GarcomDtos.GarcomResponse;
import br.com.estoque.dto.PageResponse;
import br.com.estoque.security.UsuarioLogado;
import br.com.estoque.service.GarcomService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.time.YearMonth;

/** A leitura mostra salário e descontos: para só escolher o garçom, há /api/comandas/garcons. */
@RestController
@RequestMapping("/api/garcons")
@Tag(name = "Garçons")
public class GarcomController {

    private final GarcomService service;

    public GarcomController(GarcomService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('GARCONS_CONSULTAR')")
    public PageResponse<GarcomResponse> listar(
            @RequestParam(required = false) String nome,
            @PageableDefault(size = 20, sort = "nome", direction = Sort.Direction.ASC) Pageable pageable) {
        return service.listar(nome, pageable);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('GARCONS_CONSULTAR')")
    public GarcomResponse buscar(@PathVariable Long id) {
        return service.buscar(id);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('GARCONS_INCLUIR')")
    public ResponseEntity<GarcomResponse> criar(@Valid @RequestBody GarcomRequest req) {
        GarcomResponse criado = service.criar(req);
        var location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(criado.id()).toUri();
        return ResponseEntity.created(location).body(criado);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('GARCONS_ALTERAR')")
    public GarcomResponse atualizar(@PathVariable Long id, @Valid @RequestBody GarcomRequest req) {
        return service.atualizar(id, req);
    }

    @PatchMapping("/{id}/ativar")
    @PreAuthorize("hasAuthority('GARCONS_EXCLUIR')")
    public GarcomResponse ativar(@PathVariable Long id) {
        return service.alterarStatus(id, true);
    }

    @PatchMapping("/{id}/inativar")
    @PreAuthorize("hasAuthority('GARCONS_EXCLUIR')")
    public GarcomResponse inativar(@PathVariable Long id) {
        return service.alterarStatus(id, false);
    }

    @GetMapping("/meu-extrato")
    @Operation(summary = "Extrato do mês (AAAA-MM) do garçom ligado ao usuário logado; não exige permissão")
    public ExtratoResponse meuExtrato(
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth mes, Authentication auth) {
        return service.meuExtrato(UsuarioLogado.id(auth), mes);
    }

    @GetMapping("/{id}/extrato")
    @PreAuthorize("hasAuthority('GARCONS_CONSULTAR')")
    @Operation(summary = "Acerto do mês (AAAA-MM; sem valor, o atual): salário fixo + comissões - descontos")
    public ExtratoResponse extrato(@PathVariable Long id,
                                   @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth mes) {
        return service.extrato(id, mes);
    }

    @GetMapping("/{id}/descontos")
    @PreAuthorize("hasAuthority('GARCONS_CONSULTAR')")
    @Operation(summary = "Descontos do garçom, mais recentes primeiro, inclusive os cancelados")
    public PageResponse<DescontoResponse> descontos(@PathVariable Long id,
                                                    @PageableDefault(size = 20) Pageable pageable) {
        return service.listarDescontos(id, pageable);
    }

    @PostMapping("/{id}/descontos")
    @PreAuthorize("hasAuthority('GARCONS_ALTERAR')")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Lança um desconto (quebra de utensílio ou outro motivo)")
    public DescontoResponse lancarDesconto(@PathVariable Long id, @Valid @RequestBody DescontoRequest req,
                                           Authentication authentication) {
        return service.lancarDesconto(id, req, UsuarioLogado.id(authentication));
    }

    @PostMapping("/{id}/descontos/{descontoId}/cancelar")
    @PreAuthorize("hasAuthority('GARCONS_EXCLUIR')")
    @Operation(summary = "Cancela um desconto lançado por engano; ele continua no histórico")
    public DescontoResponse cancelarDesconto(@PathVariable Long id, @PathVariable Long descontoId,
                                             Authentication authentication) {
        return service.cancelarDesconto(id, descontoId, UsuarioLogado.id(authentication));
    }
}
