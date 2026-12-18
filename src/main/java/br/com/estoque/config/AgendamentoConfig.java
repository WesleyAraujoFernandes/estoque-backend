package br.com.estoque.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Liga as tarefas agendadas (avisos de estoque baixo). */
@Configuration
@EnableScheduling
public class AgendamentoConfig {
}
