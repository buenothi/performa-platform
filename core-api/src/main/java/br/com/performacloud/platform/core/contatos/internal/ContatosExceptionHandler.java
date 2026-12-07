package br.com.performacloud.platform.core.contatos.internal;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Erros do módulo em Problem Details (RFC 9457). */
@RestControllerAdvice(basePackageClasses = ContatosExceptionHandler.class)
class ContatosExceptionHandler {

    @ExceptionHandler(ContatoService.ContatoNaoEncontradoException.class)
    ProblemDetail contato(RuntimeException e) {
        return problema(HttpStatus.NOT_FOUND, "Contato não encontrado", e.getMessage());
    }

    @ExceptionHandler(ContatoService.EmpresaInexistenteException.class)
    ProblemDetail empresa(RuntimeException e) {
        return problema(HttpStatus.NOT_FOUND, "Empresa não encontrada", e.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail invalido(IllegalArgumentException e) {
        return problema(HttpStatus.BAD_REQUEST, "Dados inválidos", e.getMessage());
    }

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    ProblemDetail conflitoDeVersao() {
        return problema(HttpStatus.PRECONDITION_FAILED, "Versão desatualizada",
                "O contato foi alterado por outra pessoa. Recarregue e tente de novo.");
    }

    private static ProblemDetail problema(HttpStatus status, String titulo, String detalhe) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detalhe);
        problem.setTitle(titulo);
        return problem;
    }
}
