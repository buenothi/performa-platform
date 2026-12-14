package br.com.performacloud.platform.auth.usuarios;

import java.net.URI;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.performacloud.platform.auth.usuarios.GestaoDeUsuarios.RegraDeUsuario;
import br.com.performacloud.platform.auth.usuarios.GestaoDeUsuarios.Usuario;
import br.com.performacloud.platform.auth.usuarios.GestaoDeUsuarios.UsuarioComConvite;
import br.com.performacloud.platform.auth.usuarios.GestaoDeUsuarios.UsuarioNaoEncontrado;

/**
 * Usuários do time Performa, para Configurações &gt; Usuários do Service Manager. Chega aqui pelo BFF com o token do
 * administrador; a regra de acesso (OPERADOR + PERFORMA_ADMIN) fica no {@code SecurityConfig}.
 */
@RestController
@RequestMapping("/api/v1/usuarios")
class UsuariosController {

    private final GestaoDeUsuarios gestao;

    private final ConfiguracaoDeAcesso acesso;

    UsuariosController(GestaoDeUsuarios gestao, ConfiguracaoDeAcesso acesso) {
        this.gestao = gestao;
        this.acesso = acesso;
    }

    /** Configurações &gt; Acesso: validade do convite e domínios liberados. */
    @GetMapping("/regras-de-acesso")
    ConfiguracaoDeAcesso.Regras regras() {
        return acesso.atuais();
    }

    @PutMapping("/regras-de-acesso")
    ConfiguracaoDeAcesso.Regras salvarRegras(@RequestBody RegrasDeAcesso body, @AuthenticationPrincipal Jwt jwt) {
        return acesso.salvar(body.validadeConviteHoras() == null ? 0 : body.validadeConviteHoras(), body.dominiosLiberados(),
                quem(jwt));
    }

    @GetMapping
    List<Usuario> listar() {
        return gestao.listar();
    }

    /**
     * Pessoas do time, só id, nome e se está ativo: o que o Service Manager precisa para mostrar e escolher o
     * responsável de uma empresa. Aberto a todo o time (não só ao administrador), ver {@code SecurityConfig}.
     */
    @GetMapping("/time")
    List<PessoaDoTime> time() {
        return gestao.listar().stream()
                .map(u -> new PessoaDoTime(u.id(), u.nome(), u.situacao() != GestaoDeUsuarios.Situacao.DESATIVADO))
                .toList();
    }

    /** Papéis que a tela oferece, com a descrição de cada um. */
    @GetMapping("/papeis")
    List<Papel> papeis() {
        return PapeisDoTime.TODOS.entrySet().stream().map(e -> new Papel(e.getKey(), e.getValue())).toList();
    }

    @PostMapping
    ResponseEntity<UsuarioComConvite> criar(@RequestBody NovoUsuario body, @AuthenticationPrincipal Jwt jwt) {
        UsuarioComConvite criado = gestao.criar(body.nome(), body.email(), body.papeis(), quem(jwt));
        return ResponseEntity.created(URI.create("/api/v1/usuarios/" + criado.usuario().id())).body(criado);
    }

    @GetMapping("/{id}")
    Usuario buscar(@PathVariable UUID id) {
        return gestao.buscar(id);
    }

    @PutMapping("/{id}")
    Usuario atualizar(@PathVariable UUID id, @RequestBody AlteracaoDeUsuario body, @AuthenticationPrincipal Jwt jwt) {
        return gestao.atualizar(id, body.nome(), body.papeis(), quem(jwt));
    }

    @PostMapping("/{id}/acoes/desativar")
    Usuario desativar(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return gestao.desativar(id, quem(jwt));
    }

    @PostMapping("/{id}/acoes/reativar")
    Usuario reativar(@PathVariable UUID id) {
        return gestao.reativar(id);
    }

    @PostMapping("/{id}/acoes/gerar-convite")
    UsuarioComConvite gerarConvite(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return gestao.gerarConvite(id, quem(jwt));
    }

    record PessoaDoTime(UUID id, String nome, boolean ativo) {
    }

    @ExceptionHandler(RegraDeUsuario.class)
    ProblemDetail regra(RegraDeUsuario e) {
        return problema(e.conflito() ? HttpStatus.CONFLICT : HttpStatus.BAD_REQUEST, "Não foi possível salvar", e.getMessage());
    }

    @ExceptionHandler(UsuarioNaoEncontrado.class)
    ProblemDetail naoEncontrado(UsuarioNaoEncontrado e) {
        return problema(HttpStatus.NOT_FOUND, "Usuário não encontrado", e.getMessage());
    }

    private static UUID quem(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }

    private static ProblemDetail problema(HttpStatus status, String titulo, String detalhe) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(status, detalhe);
        p.setTitle(titulo);
        return p;
    }

    record NovoUsuario(String nome, String email, Set<String> papeis) {
    }

    record AlteracaoDeUsuario(String nome, Set<String> papeis) {
    }

    record Papel(String codigo, String descricao) {
    }

    record RegrasDeAcesso(Integer validadeConviteHoras, List<String> dominiosLiberados) {
    }

}
