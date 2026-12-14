package br.com.performacloud.platform.core.telefonia.internal.dominio;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * A central em nuvem como o navegador precisa dela: onde abrir o WebSocket, em que domínio registrar e por quais
 * servidores STUN/TURN atravessar NAT. {@code prefixoExterno} (ex.: {@code 0}) vai antes dos números de fora discados a
 * partir de um contato. Vem da integração {@code PABX} de Configurações.
 */
public record Central(String servidorWss, String dominioSip, String prefixoExterno, List<ServidorIce> servidoresIce) {

    /** {@code usuario}/{@code senha} só valem para TURN. */
    public record ServidorIce(String url, String usuario, String senha) {
    }

    public static Central de(Map<String, String> valores) {
        String wss = valores.get("servidor_wss");
        String dominio = valores.get("dominio_sip");
        if (wss == null || dominio == null) {
            throw new TelefoniaIndisponivelException("A central (PABX) está incompleta em Configurações > Telefonia");
        }
        String usuarioTurn = valores.get("turn_usuario");
        String senhaTurn = valores.get("turn_senha");
        List<ServidorIce> ice = Arrays.stream(valores.getOrDefault("servidores_ice", "").split("[,;\\s]+"))
                .filter(u -> !u.isBlank())
                .map(u -> u.startsWith("turn")
                        ? new ServidorIce(u, usuarioTurn, senhaTurn)
                        : new ServidorIce(u, null, null))
                .toList();
        return new Central(wss, dominio, valores.get("prefixo_externo"), ice);
    }
}
