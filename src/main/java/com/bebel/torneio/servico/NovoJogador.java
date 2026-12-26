package com.bebel.torneio.servico;

/** Entrada de jogador na inscricao (rating opcional: ausente = 0). */
public record NovoJogador(String nome, Integer rating) {
}
