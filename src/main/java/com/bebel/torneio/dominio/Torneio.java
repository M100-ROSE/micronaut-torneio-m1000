package com.bebel.torneio.dominio;

import java.util.ArrayList;
import java.util.List;

/**
 * Torneio de xadrez no sistema suico.
 *
 * <p>Campos publicos de proposito: o projeto usa Jackson direto (sem DTO espelho) e o
 * dominio e um modelo mutavel simples, persistido como JSON. Nada de logica de infraestrutura aqui.</p>
 */
public class Torneio {

    public static final String INSCRICOES = "inscricoes";
    public static final String EM_ANDAMENTO = "emAndamento";
    public static final String ENCERRADO = "encerrado";

    public long id;
    public String nome;
    public int rodadasPrevistas;
    public String status = INSCRICOES;
    public List<Jogador> jogadores = new ArrayList<>();
    public List<Rodada> rodadas = new ArrayList<>();

    public Torneio() {
    }

    public Torneio(long id, String nome, int rodadasPrevistas) {
        this.id = id;
        this.nome = nome;
        this.rodadasPrevistas = rodadasPrevistas;
    }

    public Rodada ultimaRodada() {
        return rodadas.isEmpty() ? null : rodadas.get(rodadas.size() - 1);
    }

    public Jogador jogador(long jogadorId) {
        for (Jogador j : jogadores) {
            if (j.id == jogadorId) {
                return j;
            }
        }
        return null;
    }

    public Rodada rodada(int numero) {
        for (Rodada r : rodadas) {
            if (r.numero == numero) {
                return r;
            }
        }
        return null;
    }
}
