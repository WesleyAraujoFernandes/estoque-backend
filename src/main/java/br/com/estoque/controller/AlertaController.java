package br.com.estoque.controller;

import br.com.estoque.domain.ImportanciaAlerta;
import br.com.estoque.dto.AlertaDtos.AlertaResponse;
import br.com.estoque.dto.AlertaDtos.ConfiguracaoRequest;
import br.com.estoque.dto.AlertaDtos.IdsRequest;
import br.com.estoque.dto.AlertaDtos.Ordem;
import br.com.estoque.dto.AlertaDtos.Situacao;
import br.com.estoque.dto.PageResponse;
import br.com.estoque.security.UsuarioLogado;
import br.com.estoque.service.AlertaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** O descarte é de cada usuário, e basta consultar; ativo e periodicidade valem para todos. */
@RestController
@RequestMapping("/api/alertas")
@Tag(name = "Alertas de estoque")
public class AlertaController {

    private final AlertaService service;

    public AlertaController(AlertaService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('ALERTAS_CONSULTAR')")
    @Operation(summary = "Lista os alertas (?ordem=IMPORTANCIA|DATA&direcao=DESC|ASC&page=0&size=20)")
    public PageResponse<AlertaResponse> listar(
            @RequestParam(required = false) String busca,
            @RequestParam(required = false) ImportanciaAlerta importancia,
            @RequestParam(required = false) Situacao situacao,
            @RequestParam(required = false) Boolean ativo,
            @RequestParam(defaultValue = "IMPORTANCIA") Ordem ordem,
            @RequestParam(defaultValue = "DESC") Sort.Direction direcao,
            @PageableDefault(size = 20) Pageable pageable,
            Authentication authentication) {
        return service.listar(new AlertaService.Filtro(busca, importancia, situacao, ativo), ordem, direcao, pageable,
                UsuarioLogado.id(authentication));
    }

    @GetMapping("/pendentes")
    @PreAuthorize("hasAuthority('ALERTAS_CONSULTAR')")
    @Operation(summary = "Alertas a mostrar no login do usuário (sem os que ele descartou)")
    public List<AlertaResponse> pendentes(Authentication authentication) {
        return service.pendentes(UsuarioLogado.id(authentication));
    }

    @PostMapping("/exibidos")
    @PreAuthorize("hasAuthority('ALERTAS_CONSULTAR')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Registra que os alertas foram mostrados (base da periodicidade)")
    public void exibidos(@Valid @RequestBody IdsRequest req, Authentication authentication) {
        service.registrarExibicao(UsuarioLogado.id(authentication), req.ids());
    }

    @PostMapping("/descartar")
    @PreAuthorize("hasAuthority('ALERTAS_CONSULTAR')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Descarta um ou vários alertas, só para o usuário logado")
    public void descartar(@Valid @RequestBody IdsRequest req, Authentication authentication) {
        service.descartar(UsuarioLogado.id(authentication), req.ids());
    }

    @PostMapping("/{id}/restaurar")
    @PreAuthorize("hasAuthority('ALERTAS_CONSULTAR')")
    @Operation(summary = "Desfaz o descarte do usuário logado")
    public AlertaResponse restaurar(@PathVariable Long id, Authentication authentication) {
        return service.restaurar(id, UsuarioLogado.id(authentication));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasAuthority('ALERTAS_ALTERAR')")
    @Operation(summary = "Define se o alerta está ativo e a periodicidade, para todos os usuários")
    public AlertaResponse configurar(@PathVariable Long id, @Valid @RequestBody ConfiguracaoRequest req,
                                     Authentication authentication) {
        return service.configurar(id, req, UsuarioLogado.id(authentication));
    }
}
