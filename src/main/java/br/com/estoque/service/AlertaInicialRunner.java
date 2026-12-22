package br.com.estoque.service;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Ao subir, deixa os alertas de acordo com o saldo atual dos produtos. */
@Component
public class AlertaInicialRunner implements ApplicationRunner {

    private final AlertaService service;

    public AlertaInicialRunner(AlertaService service) {
        this.service = service;
    }

    @Override
    public void run(ApplicationArguments args) {
        service.sincronizarTodos();
    }
}
