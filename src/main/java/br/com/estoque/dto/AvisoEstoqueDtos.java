package br.com.estoque.dto;

import br.com.estoque.domain.CanalAviso;
import br.com.estoque.domain.ModoAviso;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;

public final class AvisoEstoqueDtos {

    private AvisoEstoqueDtos() {
    }

    public record PreferenciaRequest(
            @NotNull Boolean ativo,
            @NotNull Set<CanalAviso> canais,
            @NotNull ModoAviso modo,
            @Min(1) @Max(24) Integer intervaloHoras,
            LocalTime horario,
            /** Número de WhatsApp com DDD (qualquer formatação); obrigatório se o canal WHATSAPP estiver marcado. */
            @Size(max = 30) String whatsapp
    ) {
    }

    public record PreferenciaResponse(
            boolean ativo,
            Set<CanalAviso> canais,
            ModoAviso modo,
            Integer intervaloHoras,
            LocalTime horario,
            /** Para onde vai o e-mail (o do cadastro do usuário). */
            String email,
            /** Número de WhatsApp gravado, só dígitos com o código do país. */
            String whatsapp,
            /** Canais que o servidor já sabe enviar. */
            Set<CanalAviso> canaisDisponiveis,
            /** Sem SMTP configurado, os e-mails só são registrados no log do servidor. */
            boolean emailConfigurado,
            /** Sem token/número da Meta configurados, as mensagens de WhatsApp só são registradas no log. */
            boolean whatsappConfigurado,
            OffsetDateTime ultimoEnvioEm,
            String ultimoErro,
            /** Quando sai o próximo aviso, se houver produto pendente (null com o aviso desligado). */
            OffsetDateTime proximoEnvioEm,
            /** Produtos no mínimo ou abaixo que o usuário ainda não confirmou. */
            int produtosPendentes,
            /** Produtos avisados aguardando a confirmação de recebimento. */
            int aguardandoConfirmacao
    ) {
    }

    public record ProdutoAvisado(Long id, String nome, int quantidade, int estoqueMinimo) {
    }

    /** Aviso já enviado e ainda não confirmado (para a faixa no sistema). */
    public record AvisoPendente(OffsetDateTime enviadoEm, List<ProdutoAvisado> produtos) {
    }

    public record ConfirmacaoLinkRequest(@NotBlank @Size(max = 64) String token) {
    }

    public record ConfirmacaoResponse(String nome, int produtos) {
    }

    public record TesteResponse(boolean entregue, String mensagem) {
    }
}
