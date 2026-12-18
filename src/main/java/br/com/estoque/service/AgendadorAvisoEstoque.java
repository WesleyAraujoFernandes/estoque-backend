package br.com.estoque.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * De tempos em tempos (app.aviso.verificar-a-cada, padrão 1 minuto) confere se há aviso de estoque
 * baixo a enviar. Desligue com app.aviso.agendamento=false.
 */
@Component
@ConditionalOnProperty(name = "app.aviso.agendamento", havingValue = "true", matchIfMissing = true)
public class AgendadorAvisoEstoque {

    private static final Logger log = LoggerFactory.getLogger(AgendadorAvisoEstoque.class);

    private final AvisoEstoqueService service;

    public AgendadorAvisoEstoque(AvisoEstoqueService service) {
        this.service = service;
    }

    @Scheduled(initialDelayString = "${app.aviso.atraso-inicial:PT30S}",
            fixedDelayString = "${app.aviso.verificar-a-cada:PT1M}")
    public void verificar() {
        try {
            int enviados = service.verificar();
            if (enviados > 0) {
                log.info("Avisos de estoque baixo enviados: {}", enviados);
            }
        } catch (RuntimeException e) {
            log.warn("Falha na verificação dos avisos de estoque baixo", e);
        }
    }
}
