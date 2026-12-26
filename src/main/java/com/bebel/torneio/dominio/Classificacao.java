package com.bebel.torneio.dominio;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Classificacao do torneio com os desempates do sistema suico.
 *
 * <ol>
 *   <li>pontos (desc);</li>
 *   <li>Buchholz (desc): soma dos pontos ATUAIS de todos os adversarios enfrentados (bye nao soma);</li>
 *   <li>Sonneborn-Berger (desc): soma dos pontos dos adversarios vencidos + metade dos pontos
 *       dos adversarios empatados (derrota nao soma);</li>
 *   <li>vitorias (desc): partidas ganhas (bye nao conta como vitoria);</li>
 *   <li>rating (desc);</li>
 *   <li>nome (asc) apenas para dar ordem total e deterministica ao resultado.</li>
 * </ol>
 */
public final class Classificacao {

    private Classificacao() {
    }

    public static List<LinhaClassificacao> calcular(Torneio torneio) {
        Map<Long, double[]> acumulado = new HashMap<>(); // [buchholz, sb, vitorias]
        for (Jogador j : torneio.jogadores) {
            acumulado.put(j.id, new double[3]);
        }

        for (Rodada rodada : torneio.rodadas) {
            for (Mesa mesa : rodada.mesas) {
                if (mesa.ehBye() || mesa.resultado == null) {
                    continue; // bye nao tem adversario; mesa sem resultado nao entra nos desempates
                }
                Jogador brancas = torneio.jogador(mesa.brancasId);
                Jogador pretas = torneio.jogador(mesa.pretasId);
                if (brancas == null || pretas == null) {
                    continue;
                }
                double[] ab = acumulado.get(brancas.id);
                double[] ap = acumulado.get(pretas.id);
                ab[0] += pretas.pontos;
                ap[0] += brancas.pontos;
                switch (mesa.resultado) {
                    case RegrasSuico.BRANCAS -> {
                        ab[1] += pretas.pontos;
                        ab[2] += 1;
                    }
                    case RegrasSuico.PRETAS -> {
                        ap[1] += brancas.pontos;
                        ap[2] += 1;
                    }
                    default -> {
                        ab[1] += pretas.pontos / 2.0;
                        ap[1] += brancas.pontos / 2.0;
                    }
                }
            }
        }

        List<LinhaClassificacao> linhas = new ArrayList<>();
        for (Jogador j : torneio.jogadores) {
            double[] a = acumulado.get(j.id);
            linhas.add(new LinhaClassificacao(0, j.id, j.nome, j.rating, j.pontos,
                    a[0], a[1], (int) a[2], j.coresBrancas, j.coresPretas));
        }

        linhas.sort(Comparator
                .comparingDouble((LinhaClassificacao l) -> -l.pontos())
                .thenComparingDouble(l -> -l.buchholz())
                .thenComparingDouble(l -> -l.sonnebornBerger())
                .thenComparing(Comparator.comparingInt((LinhaClassificacao l) -> -l.vitorias()))
                .thenComparing(Comparator.comparingInt((LinhaClassificacao l) -> -l.rating()))
                .thenComparing(LinhaClassificacao::nome));

        List<LinhaClassificacao> resultado = new ArrayList<>(linhas.size());
        for (int i = 0; i < linhas.size(); i++) {
            LinhaClassificacao l = linhas.get(i);
            resultado.add(new LinhaClassificacao(i + 1, l.id(), l.nome(), l.rating(), l.pontos(),
                    l.buchholz(), l.sonnebornBerger(), l.vitorias(), l.coresBrancas(), l.coresPretas()));
        }
        return resultado;
    }
}
