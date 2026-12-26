package com.bebel.torneio.dominio;

/**
 * Participante do torneio. {@code coresBrancas}/{@code coresPretas} contam partidas com cada cor
 * (bye nao conta cor) e sao atualizados no momento em que o resultado da mesa e aplicado.
 */
public class Jogador {

    public long id;
    public long torneioId;
    public String nome;
    public int rating;
    public double pontos;
    public int coresBrancas;
    public int coresPretas;
    /** Controle interno do suico: cada jogador recebe no maximo um bye por torneio. */
    public boolean teveBye;

    public Jogador() {
    }

    public Jogador(long id, long torneioId, String nome, int rating) {
        this.id = id;
        this.torneioId = torneioId;
        this.nome = nome;
        this.rating = rating;
    }

    public double pontos() {
        return pontos;
    }
}
