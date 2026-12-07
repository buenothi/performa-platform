package br.com.performacloud.platform.core.clientes.internal.dominio;

/** Como o cliente chegou à Performa. Só o time Performa vê e edita. */
public enum Origem {
    INDICACAO,
    CONTADOR_PARCEIRO,
    SITE,
    REDES_SOCIAIS,
    PROSPECCAO,
    OUTRO
}
