package br.com.performacloud.platform.core;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Core API da plataforma Performa: monólito modular. Cada subpacote direto é um módulo do Spring Modulith
 * ({@code clientes}, {@code auditoria}, {@code shared}...), e {@code ModularidadeTest} quebra o build
 * se um módulo acessar o interior de outro.
 */
@SpringBootApplication
public class CoreApiApplication {

    public static void main(String[] args) {
        SpringApplication.run(CoreApiApplication.class, args);
    }
}
