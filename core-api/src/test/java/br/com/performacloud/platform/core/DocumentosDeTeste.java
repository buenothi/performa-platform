package br.com.performacloud.platform.core;

import java.util.concurrent.ThreadLocalRandom;

/** CNPJ e CPF válidos e aleatórios, para os testes não colidirem no banco compartilhado. */
public final class DocumentosDeTeste {

    private DocumentosDeTeste() {
    }

    public static String cnpj() {
        int[] d = new int[14];
        for (int i = 0; i < 8; i++) {
            d[i] = ThreadLocalRandom.current().nextInt(10);
        }
        d[8] = 0;
        d[9] = 0;
        d[10] = 0;
        d[11] = 1;
        d[12] = digitoCnpj(d, 12);
        d[13] = digitoCnpj(d, 13);
        return juntar(d);
    }

    public static String cpf() {
        int[] d = new int[11];
        for (int i = 0; i < 9; i++) {
            d[i] = ThreadLocalRandom.current().nextInt(10);
        }
        d[0] = 1 + ThreadLocalRandom.current().nextInt(9);
        d[1] = (d[0] + 3) % 10; // evita todos os dígitos iguais
        d[9] = digitoCpf(d, 9);
        d[10] = digitoCpf(d, 10);
        return juntar(d);
    }

    private static int digitoCnpj(int[] d, int tamanho) {
        int[] pesos = tamanho == 12 ? new int[] {5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2}
                : new int[] {6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};
        int soma = 0;
        for (int i = 0; i < tamanho; i++) {
            soma += d[i] * pesos[i];
        }
        int resto = soma % 11;
        return resto < 2 ? 0 : 11 - resto;
    }

    private static int digitoCpf(int[] d, int tamanho) {
        int soma = 0;
        for (int i = 0; i < tamanho; i++) {
            soma += d[i] * (tamanho + 1 - i);
        }
        int resto = (soma * 10) % 11;
        return resto == 10 ? 0 : resto;
    }

    private static String juntar(int[] d) {
        StringBuilder sb = new StringBuilder();
        for (int x : d) {
            sb.append(x);
        }
        return sb.toString();
    }
}
