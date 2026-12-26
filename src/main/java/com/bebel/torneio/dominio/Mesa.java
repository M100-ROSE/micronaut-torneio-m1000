package com.bebel.torneio.dominio;

/**
 * Mesa de uma rodada. {@code pretasId == null} significa bye (o jogador das brancas pontua 1
 * ponto automaticamente e a mesa nao aceita resultado).
 */
public class Mesa {

    public int mesa;
    public Long brancasId;
    public Long pretasId;
    /** "brancas" | "pretas" | "empate" | null (sem resultado registrado). */
    public String resultado;

    public Mesa() {
    }

    public Mesa(int mesa, Long brancasId, Long pretasId) {
        this.mesa = mesa;
        this.brancasId = brancasId;
        this.pretasId = pretasId;
    }

    public boolean ehBye() {
        return pretasId == null;
    }
}
