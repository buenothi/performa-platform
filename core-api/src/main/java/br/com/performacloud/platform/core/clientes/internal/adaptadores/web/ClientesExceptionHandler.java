package br.com.performacloud.platform.core.clientes.internal.adaptadores.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import br.com.performacloud.platform.core.clientes.internal.aplicacao.ConsultasCadastrais.ConsultaException;
import br.com.performacloud.platform.core.clientes.internal.dominio.DocumentoDuplicadoException;
import br.com.performacloud.platform.core.clientes.internal.dominio.DocumentoInvalidoException;
import br.com.performacloud.platform.core.clientes.internal.dominio.EmpresaNaoEncontradaException;
import br.com.performacloud.platform.core.shared.VersaoDesatualizadaException;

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

    @ExceptionHandler(ConsultaException.class)
    ProblemDetail consulta(ConsultaException e) {
        return e.naoEncontrado()
                ? problema(HttpStatus.NOT_FOUND, "Não encontrado", e.getMessage())
                : problema(HttpStatus.SERVICE_UNAVAILABLE, "Consulta indisponível", e.getMessage());
    }

    @ExceptionHandler({VersaoDesatualizadaException.class, ObjectOptimisticLockingFailureException.class})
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
