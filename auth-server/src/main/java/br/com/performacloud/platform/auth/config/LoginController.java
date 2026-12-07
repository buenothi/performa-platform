package br.com.performacloud.platform.auth.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
class LoginController {

    private final String appPadrao;

    LoginController(@Value("${performa.auth.app-padrao}") String appPadrao) {
        this.appPadrao = appPadrao;
    }

    @GetMapping("/login")
    String login() {
        return "login";
    }

    /**
     * O Auth Server não tem página inicial. Quem abre o endereço dele direto (ou faz login sem ter vindo
     * de uma aplicação) é mandado para o Service Manager, que inicia o fluxo OAuth e volta com a sessão.
     */
    @GetMapping("/")
    String raiz() {
        return "redirect:" + appPadrao;
    }
}
