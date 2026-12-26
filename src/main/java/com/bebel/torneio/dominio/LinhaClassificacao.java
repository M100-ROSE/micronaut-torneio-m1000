package com.bebel.torneio.dominio;

/**
 * Linha da classificacao final/parcial, com todas as colunas de desempate expostas.
 * Ordem de desempate: pontos, Buchholz, Sonneborn-Berger, vitorias, rating (ver {@link Classificacao}).
 */
public record LinhaClassificacao(
        int posicao,
        long id,
        String nome,
        int rating,
        double pontos,
        double buchholz,
        double sonnebornBerger,
        int vitorias,
        int coresBrancas,
        int coresPretas) {
}
