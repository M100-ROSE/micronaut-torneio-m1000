package com.bebel.torneio.servico;

import com.bebel.torneio.dominio.Jogador;

/** Resposta de POST /torneios/{id}/resultados: estado do jogador das brancas/pretas apos o lance. */
public record ResultadoAplicado(int rodada, int mesa, String resultado, Jogador brancas, Jogador pretas) {
}
