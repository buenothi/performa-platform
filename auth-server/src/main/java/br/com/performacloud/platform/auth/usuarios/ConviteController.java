package br.com.performacloud.platform.auth.usuarios;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import br.com.performacloud.platform.auth.usuarios.GestaoDeUsuarios.RegraDeUsuario;

/** Página pública do link de convite: a pessoa define a própria senha e segue para o login. */
@Controller
class ConviteController {

    private final GestaoDeUsuarios gestao;
    private final String appPadrao;

    ConviteController(GestaoDeUsuarios gestao, @Value("${performa.auth.app-padrao}") String appPadrao) {
        this.gestao = gestao;
        this.appPadrao = appPadrao;
    }

    @GetMapping("/convite/{token}")
    String abrir(@PathVariable String token, Model model) {
        return gestao.conviteValido(token)
                .map(c -> {
                    model.addAttribute("nome", c.nome());
                    model.addAttribute("email", c.email());
                    model.addAttribute("minimo", GestaoDeUsuarios.SENHA_MINIMA);
                    return "convite";
                })
                .orElse("convite-invalido");
    }

    @PostMapping("/convite/{token}")
    String definir(@PathVariable String token, @RequestParam String senha, @RequestParam String confirmacao, Model model) {
        var convite = gestao.conviteValido(token);
        if (convite.isEmpty()) {
            return "convite-invalido";
        }
        model.addAttribute("nome", convite.get().nome());
        model.addAttribute("email", convite.get().email());
        model.addAttribute("minimo", GestaoDeUsuarios.SENHA_MINIMA);
        if (!senha.equals(confirmacao)) {
            model.addAttribute("erro", "As duas senhas não são iguais.");
            return "convite";
        }
        try {
            return gestao.definirSenha(token, senha)
                    .map(c -> {
                        model.addAttribute("entrar", appPadrao);
                        return "convite-concluido";
                    })
                    .orElse("convite-invalido");
        } catch (RegraDeUsuario e) {
            model.addAttribute("erro", e.getMessage() + ".");
            return "convite";
        }
    }
}
