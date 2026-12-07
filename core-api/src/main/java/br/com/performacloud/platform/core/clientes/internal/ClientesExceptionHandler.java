package br.com.performacloud.platform.core.clientes.internal;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Erros do módulo em Problem Details (RFC 9457). */
@RestControllerAdvice(basePackageClasses = ClientesExceptionHandler.class)
class ClientesExceptionHandler {

    @ExceptionHandler(EmpresaNaoEncontradaException.class)
    ProblemDetail naoEncontrada(EmpresaNaoEncontradaException e) {
        return problema(HttpStatus.NOT_FOUND, "Empresa não encontrada", e.getMessage());
    }

    @ExceptionHandler(DocumentoDuplicadoException.class)
    ProblemDetail duplicado(DocumentoDuplicadoException e) {
        return problema(HttpStatus.CONFLICT, "Documento já cadastrado", e.getMessage());
    }

    @ExceptionHandler({DocumentoInvalidoException.class, IllegalArgumentException.class})
    ProblemDetail invalido(RuntimeException e) {
        return problema(HttpStatus.BAD_REQUEST, "Dados inválidos", e.getMessage());
    }

    @ExceptionHandler(ConsultaPublica.ConsultaException.class)
    ProblemDetail consulta(ConsultaPublica.ConsultaException e) {
        return problema(e.status(), e.status() == HttpStatus.NOT_FOUND ? "Não encontrado" : "Consulta indisponível",
                e.getMessage());
    }

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    ProblemDetail conflitoDeVersao() {
        return problema(HttpStatus.PRECONDITION_FAILED, "Versão desatualizada",
                "O cadastro foi alterado por outra pessoa. Recarregue e tente de novo.");
    }

    private static ProblemDetail problema(HttpStatus status, String titulo, String detalhe) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detalhe);
        problem.setTitle(titulo);
        return problem;
    }
}
