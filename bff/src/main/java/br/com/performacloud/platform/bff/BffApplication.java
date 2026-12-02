package br.com.performacloud.platform.bff;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * BFF da plataforma (ADR-002). A mesma aplicação sobe duas vezes: uma como Performa Service Manager
 * ({@code BFF_CLIENT_ID=service-manager-bff}) e outra como Performa Smart Cloud ({@code smart-cloud-bff}).
 * O navegador só recebe cookie de sessão; os tokens ficam aqui e seguem para a Core API via token relay.
 */
@SpringBootApplication
public class BffApplication {

    public static void main(String[] args) {
        SpringApplication.run(BffApplication.class, args);
    }
}
