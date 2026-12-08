package br.com.performacloud.platform.core.contratos.internal.adaptadores.web;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import br.com.performacloud.platform.core.contratos.internal.dominio.ContratoNaoEncontradoException;
import br.com.performacloud.platform.core.contratos.internal.dominio.DocumentoDivergenteException;
import br.com.performacloud.platform.core.contratos.internal.dominio.EmpresaNaoEncontradaException;
import br.com.performacloud.platform.core.contratos.internal.dominio.ModeloInvalidoException;
import br.com.performacloud.platform.core.contratos.internal.dominio.ModeloNaoEncontradoException;
import br.com.performacloud.platform.core.contratos.internal.dominio.PendenciasException;
import br.com.performacloud.platform.core.contratos.internal.dominio.TransicaoInvalidaException;
import br.com.performacloud.platform.core.shared.VersaoDesatualizadaException;

/** Erros do módulo em Problem Details (RFC 9457). Listas de problemas vão na propriedade {@code pendencias}. */
@RestControllerAdvice(basePackageClasses = ContratosExceptionHandler.class)
class ContratosExceptionHandler {

    @ExceptionHandler(ContratoNaoEncontradoException.class)
    ProblemDetail contrato(RuntimeException e) {
        return problema(HttpStatus.NOT_FOUND, "Contrato não encontrado", e.getMessage());
    }

    @ExceptionHandler(ModeloNaoEncontradoException.class)
    ProblemDetail modelo(RuntimeException e) {
        return problema(HttpStatus.NOT_FOUND, "Modelo não encontrado", e.getMessage());
    }

    @ExceptionHandler(EmpresaNaoEncontradaException.class)
    ProblemDetail empresa(RuntimeException e) {
        return problema(HttpStatus.NOT_FOUND, "Empresa não encontrada", e.getMessage());
    }

    @ExceptionHandler(ModeloInvalidoException.class)
    ProblemDetail modeloInvalido(ModeloInvalidoException e) {
        return comLista(problema(HttpStatus.UNPROCESSABLE_CONTENT, "Modelo com problemas",
                "Corrija o modelo antes de continuar."), e.problemas());
    }

    @ExceptionHandler(PendenciasException.class)
    ProblemDetail pendencias(PendenciasException e) {
        return comLista(problema(HttpStatus.UNPROCESSABLE_CONTENT, "Contrato com pendências",
                "Resolva as pendências antes de enviar."), e.pendencias());
    }

    @ExceptionHandler({TransicaoInvalidaException.class, IllegalStateException.class,
            DocumentoDivergenteException.class})
    ProblemDetail conflito(RuntimeException e) {
        return problema(HttpStatus.CONFLICT, "Ação não permitida agora", e.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail invalido(IllegalArgumentException e) {
        return problema(HttpStatus.BAD_REQUEST, "Dados inválidos", e.getMessage());
    }

    @ExceptionHandler(VersaoDesatualizadaException.class)
    ProblemDetail conflitoDeVersao() {
        return problema(HttpStatus.PRECONDITION_FAILED, "Versão desatualizada",
                "Alguém alterou este registro depois que você o abriu. Recarregue e tente de novo.");
    }

    private static ProblemDetail comLista(ProblemDetail p, List<String> itens) {
        p.setProperty("pendencias", itens);
        return p;
    }

    private static ProblemDetail problema(HttpStatus status, String titulo, String detalhe) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detalhe);
        problem.setTitle(titulo);
        return problem;
    }
}
