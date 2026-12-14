/**
 * Módulo Arquivos: onde ficam os arquivos da plataforma (PDFs de contrato e, depois, outros anexos). Guarda num
 * destino escolhido em Configurações &gt; Armazenamento (banco, S3/MinIO, Google Drive ou Dropbox) e mantém um índice
 * que diz onde cada arquivo está, para trocar de destino sem perder os antigos.
 * API pública: {@link Arquivos}. O resto fica em {@code internal}.
 */
@org.springframework.modulith.ApplicationModule(displayName = "Arquivos")
package br.com.performacloud.platform.core.arquivos;
