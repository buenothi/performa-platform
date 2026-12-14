# Documentação

- **Projeto de arquitetura e UX** (documento vivo): https://claude.ai/artifact/U7kXLdQ5qxvGrp8JP1CEn2
- [ADRs](adr/README.md): as decisões de arquitetura aceitas.
- [Contrato da API](api/openapi.yaml): OpenAPI 3.1, contract-first. Mude o contrato antes do código.
- [Contratos e modelos](contratos.md): como o módulo funciona hoje e o que ficou para depois.
- [Configurações](configuracoes.md): usuários do time, convite por link e dados da Performa.
- [Vendas](vendas.md): funil de leads por canal, tarefas de follow-up e conversão em empresa.
- [Alertas e lembretes](notificacoes.md): avisos do time por Slack, Teams e WhatsApp, e como configurar cada canal.
- [Telefonia](telefonia.md): softphone do Service Manager (WebRTC), ramais do time e o que a central precisa aceitar.
- [Arquivos](arquivos.md): onde ficam os contratos (banco, S3/MinIO, Google Drive, Dropbox), migração e passo a passo das credenciais.
- [API de usuários do time](api/usuarios-auth-server.yaml): servida pelo Auth Server, via BFF.
