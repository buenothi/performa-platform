package br.com.performacloud.platform.core.financeiro.internal.adaptadores.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import br.com.performacloud.platform.core.financeiro.internal.aplicacao.GatewayDeCobranca.FalhaNoGateway;
import br.com.performacloud.platform.core.financeiro.internal.dominio.NaoEncontradoException;
import br.com.performacloud.platform.core.financeiro.internal.dominio.RegraContabilException;
import br.com.performacloud.platform.core.shared.VersaoDesatualizadaException;

/** Erros do módulo em Problem Details (RFC 9457). */
@RestControllerAdvice(basePackageClasses = FinanceiroExceptionHandler.class)
class FinanceiroExceptionHandler {

    @ExceptionHandler(NaoEncontradoException.class)
    ProblemDetail naoEncontrado(RuntimeException e) {
        return problema(HttpStatus.NOT_FOUND, "Não encontrado", e.getMessage());
    }

    @ExceptionHandler(RegraContabilException.class)
    ProblemDetail regra(RuntimeException e) {
        return problema(HttpStatus.UNPROCESSABLE_CONTENT, "Regra da escrituração", e.getMessage());
    }

    @ExceptionHandler(FalhaNoGateway.class)
    ProblemDetail gateway(RuntimeException e) {
        return problema(HttpStatus.BAD_GATEWAY, "Banco de cobrança", e.getMessage());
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
                "Outra pessoa alterou este registro enquanto você editava. Recarregue e tente de novo.");
    }

    private static ProblemDetail problema(HttpStatus status, String titulo, String detalhe) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(status, detalhe);
        p.setTitle(titulo);
        return p;
    }
}
