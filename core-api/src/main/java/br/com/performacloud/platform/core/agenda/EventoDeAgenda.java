package br.com.performacloud.platform.core.agenda;

import java.time.Instant;

/**
 * Um evento de uma agenda conectada. Em evento de dia inteiro, {@code inicio} e {@code fim} são a meia-noite no fuso da
 * Performa ({@code performa.agenda.fuso}) e o fim é exclusivo, como no Google e no Outlook.
 *
 * @param provedor      {@code GOOGLE} ou {@code MICROSOFT}
 * @param id            id do evento no provedor
 * @param linkDaReuniao Meet, Teams ou outro link de videochamada, quando houver
 * @param link          o evento aberto no Google Agenda ou no Outlook
 */
public record EventoDeAgenda(String provedor, String id, String titulo, Instant inicio, Instant fim, boolean diaInteiro,
                             String local, String linkDaReuniao, String link) {
}
