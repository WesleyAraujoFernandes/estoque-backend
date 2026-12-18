package br.com.estoque.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Envia mensagens pelo WhatsApp usando a API oficial da Meta (WhatsApp Business Cloud API).
 * <p>
 * Mensagens iniciadas pela empresa precisam de um modelo (template) aprovado pela Meta; aqui o modelo
 * do aviso de estoque baixo recebe os parâmetros do corpo na ordem {{1}}, {{2}}, ... Sem token e id do
 * número configurados, a mensagem é só registrada no log (como o e-mail sem SMTP).
 */
@Component
public class EnvioWhatsApp {

    private static final Logger log = LoggerFactory.getLogger(EnvioWhatsApp.class);
    /** A Meta recusa parâmetro com quebra de linha, tabulação ou mais de 4 espaços seguidos. */
    private static final String ESPACOS_PROIBIDOS = "[\\r\\n\\t]+| {4,}";

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final JsonMapper json;
    private final String apiUrl;
    private final String numeroId;
    private final String token;
    private final String modelo;
    private final String idioma;

    public EnvioWhatsApp(JsonMapper json,
                         @Value("${app.whatsapp.api-url}") String apiUrl,
                         @Value("${app.whatsapp.numero-id:}") String numeroId,
                         @Value("${app.whatsapp.token:}") String token,
                         @Value("${app.whatsapp.modelo}") String modelo,
                         @Value("${app.whatsapp.idioma}") String idioma) {
        this.json = json;
        this.apiUrl = apiUrl.replaceAll("/+$", "");
        this.numeroId = numeroId.trim();
        this.token = token.trim();
        this.modelo = modelo.trim();
        this.idioma = idioma.trim();
    }

    public boolean configurado() {
        return StringUtils.hasText(token) && StringUtils.hasText(numeroId) && StringUtils.hasText(modelo);
    }

    /**
     * Envia o modelo de aviso para o número (só dígitos, com o código do país).
     *
     * @return true se a Meta aceitou; false se só registrou no log (WhatsApp não configurado)
     * @throws IllegalStateException se a Meta recusar ou não responder
     */
    public boolean enviar(String para, List<String> parametros) {
        List<String> textos = parametros.stream().map(EnvioWhatsApp::limpar).toList();
        if (!configurado()) {
            log.info("WhatsApp não configurado (WHATSAPP_TOKEN / WHATSAPP_NUMERO_ID). Mensagem que seria enviada "
                    + "para {} com o modelo {}: {}", para, modelo, textos);
            return false;
        }
        Map<String, Object> corpo = Map.of(
                "messaging_product", "whatsapp",
                "to", para,
                "type", "template",
                "template", Map.of(
                        "name", modelo,
                        "language", Map.of("code", idioma),
                        "components", List.of(Map.of(
                                "type", "body",
                                "parameters", textos.stream().map(t -> Map.of("type", "text", "text", t)).toList()))));
        HttpRequest requisicao = HttpRequest.newBuilder(URI.create(apiUrl + "/" + numeroId + "/messages"))
                .timeout(Duration.ofSeconds(15))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(corpo)))
                .build();
        HttpResponse<String> resposta;
        try {
            resposta = http.send(requisicao, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new IllegalStateException("Não foi possível falar com a API do WhatsApp: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Envio pelo WhatsApp interrompido.", e);
        }
        if (resposta.statusCode() / 100 != 2) {
            throw new IllegalStateException("O WhatsApp recusou o envio: " + erro(resposta));
        }
        return true;
    }

    /** Tira o que a Meta não aceita num parâmetro de modelo (e parâmetro vazio também é recusado). */
    static String limpar(String texto) {
        String limpo = texto == null ? "" : texto.replaceAll(ESPACOS_PROIBIDOS, " ").trim();
        return limpo.isEmpty() ? "-" : limpo;
    }

    private String erro(HttpResponse<String> resposta) {
        try {
            JsonNode erro = json.readTree(resposta.body()).path("error");
            String detalhe = erro.path("error_data").path("details").asString("");
            String mensagem = erro.path("message").asString("");
            if (!mensagem.isBlank()) {
                return mensagem + (detalhe.isBlank() ? "" : " (" + detalhe + ")");
            }
        } catch (RuntimeException ignorado) {
            // resposta fora do formato da Meta: cai no status abaixo
        }
        return "HTTP " + resposta.statusCode();
    }
}
