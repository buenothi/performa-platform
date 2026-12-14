package br.com.performacloud.platform.core.vendas.internal.adaptadores.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import br.com.performacloud.platform.core.shared.VersaoDesatualizadaException;
import br.com.performacloud.platform.core.vendas.internal.dominio.EmpresaInexistenteException;
import br.com.performacloud.platform.core.vendas.internal.dominio.LeadNaoEncontradoException;
import br.com.performacloud.platform.core.vendas.internal.dominio.TarefaNaoEncontradaException;

/** Erros do módulo em Problem Details (RFC 9457). */
@RestControllerAdvice(basePackageClasses = VendasExceptionHandler.class)
class VendasExceptionHandler {

    @ExceptionHandler(LeadNaoEncontradoException.class)
    ProblemDetail lead(RuntimeException e) {
        return problema(HttpStatus.NOT_FOUND, "Lead não encontrado", e.getMessage());
    }

    @ExceptionHandler(TarefaNaoEncontradaException.class)
    ProblemDetail tarefa(RuntimeException e) {
        return problema(HttpStatus.NOT_FOUND, "Tarefa não encontrada", e.getMessage());
    }

    @ExceptionHandler(EmpresaInexistenteException.class)
    ProblemDetail empresa(RuntimeException e) {
        return problema(HttpStatus.UNPROCESSABLE_CONTENT, "Empresa não encontrada", e.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail invalido(IllegalArgumentException e) {
        return problema(HttpStatus.BAD_REQUEST, "Dados inválidos", e.getMessage());
    }

    @ExceptionHandler(IllegalStateException.class)
    ProblemDetail conflito(IllegalStateException e) {
        return problema(HttpStatus.CONFLICT, "Ação não permitida agora", e.getMessage());
    }

    @ExceptionHandler(VersaoDesatualizadaException.class)
    ProblemDetail versao() {
        return problema(HttpStatus.PRECONDITION_FAILED, "Versão desatualizada",
                "Outra pessoa alterou este lead enquanto você editava. Recarregue e tente de novo.");
    }

    private static ProblemDetail problema(HttpStatus status, String titulo, String detalhe) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(status, detalhe);
        p.setTitle(titulo);
        return p;
    }
}
