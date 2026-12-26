package com.bebel.torneio.dominio;

/**
 * Erro de regra de negocio. O status HTTP ja nasce aqui para que o controller/handler
 * nao precise adivinhar: 400 (dado invalido), 404 (nao encontrado), 409 (conflito de estado).
 */
public class ErroRegra extends RuntimeException {

    private final int status;

    public ErroRegra(int status, String mensagem) {
        super(mensagem);
        this.status = status;
    }

    public static ErroRegra invalido(String mensagem) {
        return new ErroRegra(400, mensagem);
    }

    public static ErroRegra naoEncontrado(String mensagem) {
        return new ErroRegra(404, mensagem);
    }

    public static ErroRegra conflito(String mensagem) {
        return new ErroRegra(409, mensagem);
    }

    public int status() {
        return status;
    }
}
