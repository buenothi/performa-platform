package br.com.performacloud.platform.core.configuracoes.internal.dominio;

import java.util.List;
import java.util.Optional;

/** Integrações que se configuram em Configurações &gt; Integrações, com os campos de cada uma. */
public enum TipoIntegracao {

    ASAAS("Asaas", "Cobrança, boletos, Pix e NFS-e", List.of("SANDBOX", "PRODUCAO"), List.of(
            Campo.segredo("api_key", "Chave de API", true, "Em Asaas > Integrações > Chave de API"),
            Campo.segredo("token_webhook", "Token do webhook", false,
                    "O mesmo token informado ao criar o webhook no Asaas"))),

    CLICKSIGN("Clicksign", "Assinatura eletrônica dos contratos", List.of("SANDBOX", "PRODUCAO"), List.of(
            Campo.segredo("access_token", "Access token", true, "Em Clicksign > Configurações > API"))),

    WHATSAPP_OFICIAL("WhatsApp oficial (Meta)", "API oficial do WhatsApp Business (Cloud API)", List.of("PRODUCAO"), List.of(
            Campo.parametro("phone_number_id", "ID do número de telefone", true, "No painel da Meta, em WhatsApp > Configuração da API"),
            Campo.parametro("waba_id", "ID da conta do WhatsApp Business", true, null),
            Campo.segredo("access_token", "Token de acesso permanente", true, "Token de um usuário do sistema da Meta"),
            Campo.segredo("app_secret", "Chave secreta do app", false, "Valida a assinatura dos webhooks"),
            Campo.segredo("verify_token", "Token de verificação do webhook", false, null),
            Campo.parametro("modelo_alerta", "Modelo de mensagem dos alertas", false,
                    "Nome de um modelo da categoria Utilidade aprovado na Meta, com duas variáveis: {{1}} título e {{2}} texto"),
            Campo.parametro("idioma_modelo", "Idioma do modelo", false, "Padrão: pt_BR"))),

    EVOLUTION("Evolution API", "WhatsApp não oficial, para estruturas enxutas", List.of("PRODUCAO"), List.of(
            Campo.parametro("url_base", "Endereço da Evolution API", true, "Ex.: https://evolution.seudominio.com.br"),
            Campo.parametro("instancia_padrao", "Instância padrão", false, null),
            Campo.segredo("api_key", "API key global", true, "AUTHENTICATION_API_KEY do servidor da Evolution"))),

    /** App OAuth da Performa no Google Cloud: cada pessoa do time conecta a própria agenda em Agenda. */
    GOOGLE_AGENDA("Google Agenda", "Cada pessoa do time conecta a própria agenda do Google (OAuth)", List.of("PRODUCAO"), List.of(
            Campo.parametro("client_id", "ID do cliente OAuth", true,
                    "Google Cloud > APIs e serviços > Credenciais. Endereço de retorno: <Service Manager>/api/v1/agenda/retorno/google"),
            Campo.segredo("client_secret", "Chave secreta do cliente", true, null))),

    /** App no Microsoft Entra (registro de aplicativo) que aceita contas pessoais e corporativas. */
    MICROSOFT_AGENDA("Outlook (Microsoft)", "Cada pessoa do time conecta a agenda do Outlook.com ou do Microsoft 365 (OAuth)",
            List.of("PRODUCAO"), List.of(
            Campo.parametro("client_id", "ID do aplicativo (cliente)", true,
                    "Entra > Registros de aplicativo. Endereço de retorno: <Service Manager>/api/v1/agenda/retorno/microsoft"),
            Campo.segredo("client_secret", "Segredo do cliente", true, "Em Certificados e segredos. Anote quando vence"),
            Campo.parametro("tenant", "Locatário", false,
                    "Vazio = common (contas pessoais e de qualquer empresa). Use o ID do locatário para aceitar só o seu M365"))),
    SLACK("Slack", "Alertas e lembretes do time num canal do Slack", List.of("PRODUCAO"), List.of(
            Campo.segredo("webhook_url", "URL do webhook de entrada", true,
                    "No Slack: crie um app, ative Incoming Webhooks e adicione um webhook ao canal (https://hooks.slack.com/...)"))),

    TEAMS("Microsoft Teams", "Alertas e lembretes do time num canal do Teams (precisa do Microsoft 365)", List.of("PRODUCAO"), List.of(
            Campo.segredo("webhook_url", "URL do webhook do fluxo", true,
                    "No Teams: Workflows > \"Enviar alertas de webhook para um canal\" e copie a URL gerada"))),

    /** Lida pelo módulo Telefonia: o softphone do Service Manager registra os ramais do time nesta central. */
    PABX("Telefonia (PABX em nuvem)", "Central que o softphone do Service Manager usa para ligar e atender", List.of("PRODUCAO"), List.of(
            Campo.parametro("servidor_wss", "Endereço WebSocket seguro (WSS) da central", true,
                    "Ex.: wss://pabx.seudominio.com.br:8089/ws. A central precisa aceitar ramais WebRTC"),
            Campo.parametro("dominio_sip", "Domínio SIP", true,
                    "Domínio ou IP em que os ramais se registram (ex.: pabx.seudominio.com.br)"),
            Campo.parametro("prefixo_externo", "Prefixo para ligação externa", false,
                    "Dígitos que a central pede antes de um número de fora (ex.: 0). Usado no Ligar dos contatos"),
            Campo.parametro("servidores_ice", "Servidores STUN/TURN", false,
                    "Separados por vírgula. Ex.: stun:stun.l.google.com:19302, turn:turn.seudominio.com.br:3478"),
            Campo.parametro("turn_usuario", "Usuário do TURN", false, null),
            Campo.segredo("turn_senha", "Senha do TURN", false, null))),

    // Destinos de arquivos (Configurações > Armazenamento escolhe qual deles recebe os contratos).
    ARMAZENAMENTO_S3("S3 / MinIO", "Contratos e anexos num bucket S3 ou compatível (MinIO, Cloudflare R2, Wasabi)",
            List.of("PRODUCAO"), List.of(
            Campo.parametro("url_endpoint", "Endereço do serviço", false,
                    "Vazio para o S3 da AWS. MinIO, R2 etc.: ex. https://minio.seudominio.com.br"),
            Campo.parametro("regiao", "Região", true, "Ex.: us-east-1 ou sa-east-1. No MinIO, us-east-1"),
            Campo.parametro("bucket", "Bucket", true, "Crie o bucket antes, privado e com versionamento ligado"),
            Campo.parametro("prefixo", "Prefixo das chaves", false, "Ex.: producao. Vazio grava na raiz do bucket"),
            Campo.segredo("access_key_id", "Access key ID", true, "Chave de um usuário só com acesso a este bucket"),
            Campo.segredo("secret_access_key", "Secret access key", true, null))),

    GOOGLE_DRIVE("Google Drive", "Contratos e anexos numa pasta do Google Drive, organizados por empresa",
            List.of("PRODUCAO"), List.of(
            Campo.parametro("pasta_id", "ID da pasta", true,
                    "O final do endereço da pasta: drive.google.com/drive/folders/<ID>"),
            Campo.parametro("client_id", "Client ID (OAuth)", true, "Google Cloud > APIs e serviços > Credenciais"),
            Campo.segredo("client_secret", "Client secret", true, null),
            Campo.segredo("refresh_token", "Refresh token", true,
                    "Com o escopo https://www.googleapis.com/auth/drive (passo a passo em docs/arquivos.md)"))),

    DROPBOX("Dropbox", "Contratos e anexos numa pasta do Dropbox, organizados por empresa", List.of("PRODUCAO"), List.of(
            Campo.parametro("pasta", "Pasta", false, "Ex.: /Performa. Vazio grava na raiz da pasta do app"),
            Campo.parametro("app_key", "App key", true, "Em dropbox.com/developers/apps > seu app"),
            Campo.segredo("app_secret", "App secret", true, null),
            Campo.segredo("refresh_token", "Refresh token", true,
                    "Gerado com token_access_type=offline (passo a passo em docs/arquivos.md)")));

    private final String nome;
    private final String descricao;
    private final List<String> ambientes;
    private final List<Campo> campos;

    TipoIntegracao(String nome, String descricao, List<String> ambientes, List<Campo> campos) {
        this.nome = nome;
        this.descricao = descricao;
        this.ambientes = ambientes;
        this.campos = campos;
    }

    /** {@code segredo}: guardado cifrado e nunca devolvido pela API (só se está preenchido e o final). */
    public record Campo(String nome, String rotulo, boolean segredo, boolean obrigatorio, String dica) {

        static Campo segredo(String nome, String rotulo, boolean obrigatorio, String dica) {
            return new Campo(nome, rotulo, true, obrigatorio, dica);
        }

        static Campo parametro(String nome, String rotulo, boolean obrigatorio, String dica) {
            return new Campo(nome, rotulo, false, obrigatorio, dica);
        }
    }

    public Optional<Campo> campo(String nome) {
        return campos.stream().filter(c -> c.nome().equals(nome)).findFirst();
    }

    public static TipoIntegracao de(String valor) {
        for (TipoIntegracao t : values()) {
            if (t.name().equalsIgnoreCase(valor) || t.name().replace('_', '-').equalsIgnoreCase(valor)) {
                return t;
            }
        }
        throw new IntegracaoDesconhecidaException(valor);
    }

    public String nome() { return nome; }
    public String descricao() { return descricao; }
    public List<String> ambientes() { return ambientes; }
    public List<Campo> campos() { return campos; }
}
