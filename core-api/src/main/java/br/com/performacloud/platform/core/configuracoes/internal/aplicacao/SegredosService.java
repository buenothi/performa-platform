package br.com.performacloud.platform.core.configuracoes.internal.aplicacao;

import org.springframework.stereotype.Service;

import br.com.performacloud.platform.core.configuracoes.Segredos;
import br.com.performacloud.platform.core.configuracoes.internal.dominio.Cofre;

/** Expõe o {@link Cofre} aos outros módulos pela API pública {@link Segredos}. */
@Service
class SegredosService implements Segredos {

    private final Cofre cofre;

    SegredosService(Cofre cofre) {
        this.cofre = cofre;
    }

    @Override
    public boolean disponivel() {
        return cofre.disponivel();
    }

    @Override
    public String cifrar(String texto, String contexto) {
        return cofre.cifrar(texto, contexto);
    }

    @Override
    public String decifrar(String cifrado, String contexto) {
        return cofre.decifrar(cifrado, contexto);
    }
}
