package br.com.performacloud.platform.core.vendas.internal.dominio;

import java.time.Instant;
import java.util.UUID;

/** Item da linha do tempo do lead. Não se edita nem se apaga: é o histórico do relacionamento. */
public record Interacao(UUID id, UUID leadId, TipoDeInteracao tipo, String descricao, Pessoa autor, Instant em) {

    public Interacao {
        if (tipo == null) {
            throw new IllegalArgumentException("Informe o tipo da interação");
        }
        descricao = Campos.texto(descricao, "o que aconteceu", 4000, true);
    }

    /** Registrada pela pessoa: só os tipos manuais. */
    public static Interacao manual(UUID id, UUID leadId, TipoDeInteracao tipo, String descricao, Pessoa autor, Instant em) {
        if (tipo == null || !tipo.manual()) {
            throw new IllegalArgumentException("Tipo de interação inválido: use NOTA, LIGACAO, WHATSAPP, EMAIL, REUNIAO ou MENSAGEM_REDE");
        }
        return new Interacao(id, leadId, tipo, descricao, autor, em);
    }

    /** A tarefa concluída entra na linha do tempo como o que foi feito, com a nota de quem fez (se houver). */
    public static Interacao daTarefa(UUID id, Tarefa tarefa, String nota, Pessoa autor, Instant em) {
        String texto = nota == null || nota.isBlank() ? tarefa.titulo() : tarefa.titulo() + "\n" + nota.strip();
        return new Interacao(id, tarefa.leadId(), TipoDeInteracao.de(tarefa.tipo()), texto, autor, em);
    }
}
