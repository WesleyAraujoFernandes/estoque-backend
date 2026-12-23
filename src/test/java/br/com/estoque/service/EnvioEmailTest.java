package br.com.estoque.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import static org.assertj.core.api.Assertions.assertThat;

class EnvioEmailTest {

    @Test
    void tiraOsEspacosDaSenhaDeAppDoGmail() {
        assertThat(senhaUsada("smtp.gmail.com")).isEqualTo("abcdefghijklmnop");
    }

    @Test
    void naoMexeNaSenhaDeOutroServidor() {
        assertThat(senhaUsada("smtp.exemplo.com")).isEqualTo("abcd efgh ijkl mnop");
    }

    @Test
    void semSmtpSoRegistraNoLog() {
        EnvioEmail envio = new EnvioEmail(new StaticListableBeanFactory().getBeanProvider(JavaMailSender.class), "",
                "StockOnYou <a@exemplo.com>");

        assertThat(envio.configurado()).isFalse();
        assertThat(envio.enviar("b@exemplo.com", "Assunto", "Texto")).isFalse();
    }

    private static String senhaUsada(String host) {
        JavaMailSenderImpl smtp = new JavaMailSenderImpl();
        smtp.setPassword("abcd efgh ijkl mnop");
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        beans.addBean("mailSender", smtp);
        new EnvioEmail(beans.getBeanProvider(JavaMailSender.class), host, "StockOnYou <a@exemplo.com>");
        return smtp.getPassword();
    }
}
