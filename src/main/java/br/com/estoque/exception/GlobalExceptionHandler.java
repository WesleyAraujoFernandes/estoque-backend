package br.com.estoque.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Converte exceções em respostas RFC 9457 (application/problem+json).
 * Erros de validação trazem o mapa "campos" -> mensagem, pronto para o formulário no Angular.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(RecursoNaoEncontradoException.class)
    ProblemDetail naoEncontrado(RecursoNaoEncontradoException ex) {
        return problem(HttpStatus.NOT_FOUND, "Recurso não encontrado", ex.getMessage());
    }

    @ExceptionHandler(RegraNegocioException.class)
    ProblemDetail regraNegocio(RegraNegocioException ex) {
        return problem(HttpStatus.valueOf(422), "Regra de negócio violada", ex.getMessage());
    }

    @ExceptionHandler(ConflitoException.class)
    ProblemDetail conflito(ConflitoException ex) {
        return problem(HttpStatus.CONFLICT, "Conflito", ex.getMessage());
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    ProblemDetail concorrencia(OptimisticLockingFailureException ex) {
        return problem(HttpStatus.CONFLICT, "Conflito de edição",
                "O registro foi alterado por outro usuário. Recarregue e tente novamente.");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail integridade(DataIntegrityViolationException ex) {
        log.warn("Violação de integridade: {}", ex.getMostSpecificCause().getMessage());
        return problem(HttpStatus.CONFLICT, "Violação de integridade",
                "A operação viola uma restrição do banco de dados (registro duplicado ou em uso).");
    }

    @ExceptionHandler(KeycloakIndisponivelException.class)
    ProblemDetail keycloakIndisponivel(KeycloakIndisponivelException ex) {
        log.error("Keycloak indisponível: {}", ex.getMessage());
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "Serviço de login indisponível",
                "O serviço de login não respondeu. Nada foi alterado; tente novamente em instantes.");
    }

    /** 401: login com e-mail/senha errados, token ausente, inválido ou expirado, usuário inativo. */
    @ExceptionHandler(AuthenticationException.class)
    ProblemDetail naoAutenticado(AuthenticationException ex) {
        String detalhe;
        if (ex instanceof BadCredentialsException) {
            // Mesma mensagem para e-mail inexistente e senha errada
            detalhe = "E-mail ou senha inválidos.";
        } else if (ex instanceof DisabledException) {
            detalhe = "Usuário inativo.";
        } else if (ex instanceof InsufficientAuthenticationException) {
            detalhe = "Faça login para acessar este recurso.";
        } else if (ex instanceof InvalidBearerTokenException) {
            detalhe = "Token inválido ou expirado. Faça login novamente.";
        } else {
            detalhe = "Não foi possível autenticar.";
        }
        return problem(HttpStatus.UNAUTHORIZED, "Não autenticado", detalhe);
    }

    /** 403: usuário logado, mas o perfil dele não permite a operação. */
    @ExceptionHandler(AccessDeniedException.class)
    ProblemDetail acessoNegado(AccessDeniedException ex) {
        return problem(HttpStatus.FORBIDDEN, "Acesso negado",
                "Seu perfil não tem permissão para esta operação.");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail validacao(MethodArgumentNotValidException ex) {
        Map<String, String> campos = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(e -> campos.putIfAbsent(e.getField(), e.getDefaultMessage()));
        ProblemDetail pd = problem(HttpStatus.BAD_REQUEST, "Dados inválidos",
                "Um ou mais campos estão inválidos.");
        pd.setProperty("campos", campos);
        return pd;
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    ProblemDetail requisicaoInvalida(Exception ex) {
        return problem(HttpStatus.BAD_REQUEST, "Requisição inválida",
                "Corpo ou parâmetros da requisição em formato inválido.");
    }

    private static ProblemDetail problem(HttpStatus status, String titulo, String detalhe) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detalhe);
        pd.setTitle(titulo);
        return pd;
    }
}
