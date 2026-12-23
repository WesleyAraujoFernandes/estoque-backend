package br.com.estoque.service;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Envia e-mail de texto pelo SMTP configurado (spring.mail.*). Sem SMTP configurado, a mensagem é
 * só registrada no log, para o sistema funcionar em desenvolvimento sem servidor de e-mail.
 */
@Component
public class EnvioEmail {

    private static final Logger log = LoggerFactory.getLogger(EnvioEmail.class);

    private final ObjectProvider<JavaMailSender> mailSender;
    private final String host;
    private final String remetente;

    public EnvioEmail(ObjectProvider<JavaMailSender> mailSender,
                      @Value("${spring.mail.host:}") String host,
                      @Value("${app.aviso.remetente}") String remetente) {
        this.mailSender = mailSender;
        this.host = host;
        this.remetente = remetente;
        if (mailSender.getIfAvailable() instanceof JavaMailSenderImpl smtp) {
            smtp.setPassword(senha(host, smtp.getPassword()));
        }
    }

    /** O Google mostra a senha de app em grupos de 4 letras; os espaços não fazem parte dela. */
    static String senha(String host, String senha) {
        return senha != null && "smtp.gmail.com".equalsIgnoreCase(host) ? senha.replaceAll("\\s", "") : senha;
    }

    public boolean configurado() {
        return StringUtils.hasText(host) && mailSender.getIfAvailable() != null;
    }

    /**
     * @return true se entregou ao servidor SMTP; false se só registrou no log (SMTP não configurado)
     * @throws org.springframework.mail.MailException se o servidor SMTP recusar ou não responder
     */
    public boolean enviar(String para, String assunto, String texto) {
        if (!configurado()) {
            log.info("E-mail não configurado (MAIL_HOST). Mensagem que seria enviada para {}:%nAssunto: {}%n{}"
                    .formatted(), para, assunto, texto);
            return false;
        }
        JavaMailSender sender = mailSender.getObject();
        MimeMessage mensagem = sender.createMimeMessage();
        try {
            MimeMessageHelper helper = new MimeMessageHelper(mensagem, false, "UTF-8");
            helper.setFrom(remetente);
            helper.setTo(para);
            helper.setSubject(assunto);
            helper.setText(texto, false);
        } catch (MessagingException e) {
            throw new IllegalStateException("Mensagem de e-mail inválida: " + e.getMessage(), e);
        }
        sender.send(mensagem);
        return true;
    }
}
