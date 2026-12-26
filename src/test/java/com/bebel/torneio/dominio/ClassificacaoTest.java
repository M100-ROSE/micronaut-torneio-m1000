package com.bebel.torneio.dominio;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Classificacao com numeros calculados a mao. Os torneios aqui sao montados mesa a mesa
 * (nao passam pelo emparceiramento) para controlar exatamente pontos e adversarios.
 */
class ClassificacaoTest {

    private static Jogador jogador(long id, String nome, int rating, double pontos, int brancas, int pretas) {
        Jogador j = new Jogador(id, 1L, nome, rating);
        j.pontos = pontos;
        j.coresBrancas = brancas;
        j.coresPretas = pretas;
        return j;
    }

    private static Torneio torneioCom(Jogador... jogadores) {
        Torneio t = new Torneio(1L, "Classificacao", jogadores.length);
        for (Jogador j : jogadores) {
            t.jogadores.add(j);
        }
        return t;
    }

    private static Rodada rodada(Torneio t, int numero, Mesa... mesas) {
        Rodada r = new Rodada(numero);
        for (Mesa m : mesas) {
            r.mesas.add(m);
        }
        t.rodadas.add(r);
        return r;
    }

    private static LinhaClassificacao porNome(List<LinhaClassificacao> linhas, String nome) {
        return linhas.stream().filter(l -> l.nome().equals(nome)).findFirst().orElseThrow();
    }

    private static List<String> nomes(List<LinhaClassificacao> linhas) {
        return linhas.stream().map(LinhaClassificacao::nome).toList();
    }

    /**
     * Torneio de 5 jogadores, 3 rodadas (Duda tem bye na 1a), pontos ja consolidados.
     *
     * <pre>
     * R1: Edu x Caio = empate | Ana x Beto = pretas (Beto vence) | bye: Duda
     * R2: Edu x Beto = empate | Ana x Caio = brancas (Ana vence)
     * R3: Duda x Ana = pretas (Ana vence) | Beto x Caio = pretas (Caio vence)
     *
     * Pontos: Ana 2.0 | Beto 1.5 | Caio 1.5 | Duda 1.0 (bye) | Edu 1.0
     * Buchholz (soma dos pontos dos adversarios):
     *   Ana  = Beto 1.5 + Caio 1.5 + Duda 1.0 = 4.0
     *   Beto = Ana 2.0 + Edu 1.0 + Caio 1.5  = 4.5
     *   Caio = Edu 1.0 + Ana 2.0 + Beto 1.5  = 4.5
     *   Edu  = Caio 1.5 + Beto 1.5           = 3.0
     *   Duda = Ana 2.0 (bye nao soma)        = 2.0
     * Sonneborn-Berger (vitorias valem os pontos do adversario; empates, metade):
     *   Ana  = Caio 1.5 (v) + Duda 1.0 (v)            = 2.50
     *   Beto = Ana 2.0 (v) + Edu 1.0/2 (e)            = 2.50
     *   Caio = Edu 1.0/2 (e) + Beto 1.5 (v)           = 2.00
     *   Edu  = Caio 1.5/2 (e) + Beto 1.5/2 (e)        = 1.50
     *   Duda = (derrota)                              = 0.00
     * </pre>
     */
    private static Torneio torneioDeCinco() {
        Torneio t = torneioCom(
                jogador(1, "Ana", 2000, 2.0, 2, 1),
                jogador(2, "Beto", 1900, 1.5, 1, 2),
                jogador(3, "Caio", 1800, 1.5, 1, 2),
                jogador(4, "Duda", 1700, 1.0, 0, 0));
        t.jogadores.add(jogador(5, "Edu", 1600, 1.0, 2, 0));
        rodada(t, 1,
                new Mesa(1, 5L, 3L) {{ resultado = RegrasSuico.EMPATE; }},
                new Mesa(2, 1L, 2L) {{ resultado = RegrasSuico.PRETAS; }},
                new Mesa(3, 4L, null)); // bye da Duda (1 ponto ja contado nos pontos)
        rodada(t, 2,
                new Mesa(1, 5L, 2L) {{ resultado = RegrasSuico.EMPATE; }},
                new Mesa(2, 1L, 3L) {{ resultado = RegrasSuico.BRANCAS; }});
        rodada(t, 3,
                new Mesa(1, 4L, 1L) {{ resultado = RegrasSuico.PRETAS; }},
                new Mesa(2, 2L, 3L) {{ resultado = RegrasSuico.PRETAS; }});
        return t;
    }

    @Test
    @DisplayName("Buchholz e Sonneborn-Berger com valores calculados a mao (torneio de 5 jogadores)")
    void buchholzESonnebornFeitosAMao() {
        List<LinhaClassificacao> linhas = Classificacao.calcular(torneioDeCinco());

        assertEquals(List.of("Ana", "Beto", "Caio", "Edu", "Duda"), nomes(linhas));

        LinhaClassificacao ana = porNome(linhas, "Ana");
        assertEquals(1, ana.posicao());
        assertEquals(2.0, ana.pontos());
        assertEquals(4.0, ana.buchholz(), 1e-9);
        assertEquals(2.5, ana.sonnebornBerger(), 1e-9);
        assertEquals(2, ana.vitorias());

        LinhaClassificacao beto = porNome(linhas, "Beto");
        assertEquals(2, beto.posicao());
        assertEquals(1.5, beto.pontos());
        assertEquals(4.5, beto.buchholz(), 1e-9);
        assertEquals(2.5, beto.sonnebornBerger(), 1e-9);
        assertEquals(1, beto.vitorias());

        LinhaClassificacao caio = porNome(linhas, "Caio");
        assertEquals(3, caio.posicao());
        assertEquals(1.5, caio.pontos());
        assertEquals(4.5, caio.buchholz(), 1e-9);
        assertEquals(2.0, caio.sonnebornBerger(), 1e-9);
        assertEquals(1, caio.vitorias());

        LinhaClassificacao edu = porNome(linhas, "Edu");
        assertEquals(4, edu.posicao());
        assertEquals(1.0, edu.pontos());
        assertEquals(3.0, edu.buchholz(), 1e-9);
        assertEquals(1.5, edu.sonnebornBerger(), 1e-9);
        assertEquals(0, edu.vitorias());

        LinhaClassificacao duda = porNome(linhas, "Duda");
        assertEquals(5, duda.posicao());
        assertEquals(1.0, duda.pontos());
        assertEquals(2.0, duda.buchholz(), 1e-9);
        assertEquals(0.0, duda.sonnebornBerger(), 1e-9);
        assertEquals(0, duda.vitorias());
    }

    @Test
    @DisplayName("Sonneborn-Berger desempata Beto x Caio: mesmos pontos e mesmo Buchholz (4,5), SB 2,5 x 2,0")
    void sonnebornBergerDesempata() {
        List<LinhaClassificacao> linhas = Classificacao.calcular(torneioDeCinco());
        LinhaClassificacao beto = porNome(linhas, "Beto");
        LinhaClassificacao caio = porNome(linhas, "Caio");

        assertEquals(beto.pontos(), caio.pontos());
        assertEquals(beto.buchholz(), caio.buchholz());
        assertTrue(beto.sonnebornBerger() > caio.sonnebornBerger());
        assertTrue(beto.posicao() < caio.posicao(), "Beto deve ficar a frente de Caio");
    }

    @Test
    @DisplayName("pontos vem antes de qualquer desempate; Buchholz desempata Edu x Duda com 1 ponto cada")
    void pontosAntesEDepoisBuchholz() {
        Torneio t = torneioCom(
                jogador(1, "X", 2000, 1.0, 0, 0),
                jogador(2, "Y", 1900, 1.5, 0, 0));
        rodada(t, 1, new Mesa(1, 1L, 2L) {{ resultado = RegrasSuico.PRETAS; }});
        // X perdeu para Y (1.5): BH(X) = 1.5, SB(X) = 0
        // Y venceu X (1.0): BH(Y) = 1.0, SB(Y) = 1.0
        List<LinhaClassificacao> linhas = Classificacao.calcular(t);
        assertEquals(List.of("Y", "X"), nomes(linhas), "mais pontos vence mesmo com Buchholz menor");
        assertEquals(1.0, porNome(linhas, "Y").buchholz(), 1e-9);
        assertEquals(1.5, porNome(linhas, "X").buchholz(), 1e-9);

        List<LinhaClassificacao> cinco = Classificacao.calcular(torneioDeCinco());
        // Edu e Duda: 1.0 ponto cada; Buchholz 3.0 x 2.0 => Edu na frente
        assertEquals(1.0, porNome(cinco, "Edu").pontos());
        assertEquals(1.0, porNome(cinco, "Duda").pontos());
        assertTrue(porNome(cinco, "Edu").posicao() < porNome(cinco, "Duda").posicao());
    }

    /**
     * Torneio de 6 jogadores, 3 rodadas, todos os pares distintos:
     * R1: P5 x P3 = pretas | P4 x P2 = empate | P1 x P6 = pretas
     * R2: P1 x P5 = brancas | P4 x P6 = empate | P3 x P2 = pretas
     * R3: P5 x P6 = brancas | P3 x P4 = pretas | P2 x P1 = pretas
     *
     * Pontos: P1 2.0 | P4 2.0 | P6 1.5 | P2 1.5 | P5 1.0 | P3 1.0
     * BH:  P1 4.0 | P4 4.0 | P6 5.0 | P2 5.0 | P5 4.5 | P3 4.5
     * SB:  P1 2.5 | P4 2.5 | P6 3.0 | P2 2.0 | P5 1.5 | P3 1.0
     * Vitorias: P1 2 | P4 1 | P6 1 | P2 1 | P5 1 | P3 1
     */
    private static Torneio torneioDeSeis() {
        Torneio t = torneioCom(
                jogador(1, "P1", 2200, 2.0, 1, 2),
                jogador(2, "P2", 2100, 1.5, 2, 1),
                jogador(3, "P3", 2000, 1.0, 1, 2),
                jogador(4, "P4", 1900, 2.0, 1, 2),
                jogador(5, "P5", 1800, 1.0, 2, 1));
        t.jogadores.add(jogador(6, "P6", 1700, 1.5, 2, 1));
        rodada(t, 1,
                new Mesa(1, 5L, 3L) {{ resultado = RegrasSuico.PRETAS; }},
                new Mesa(2, 4L, 2L) {{ resultado = RegrasSuico.EMPATE; }},
                new Mesa(3, 1L, 6L) {{ resultado = RegrasSuico.PRETAS; }});
        rodada(t, 2,
                new Mesa(1, 1L, 5L) {{ resultado = RegrasSuico.BRANCAS; }},
                new Mesa(2, 4L, 6L) {{ resultado = RegrasSuico.EMPATE; }},
                new Mesa(3, 3L, 2L) {{ resultado = RegrasSuico.PRETAS; }});
        rodada(t, 3,
                new Mesa(1, 5L, 6L) {{ resultado = RegrasSuico.BRANCAS; }},
                new Mesa(2, 3L, 4L) {{ resultado = RegrasSuico.PRETAS; }},
                new Mesa(3, 2L, 1L) {{ resultado = RegrasSuico.PRETAS; }});
        return t;
    }

    @Test
    @DisplayName("vitorias desempatam quando pontos, Buchholz e SB sao identicos (P1 2 vitorias x P4 1 vitoria)")
    void vitoriasDesempata() {
        List<LinhaClassificacao> linhas = Classificacao.calcular(torneioDeSeis());

        LinhaClassificacao p1 = porNome(linhas, "P1");
        LinhaClassificacao p4 = porNome(linhas, "P4");
        assertEquals(p1.pontos(), p4.pontos());
        assertEquals(p1.buchholz(), p4.buchholz());
        assertEquals(p1.sonnebornBerger(), p4.sonnebornBerger());
        assertEquals(2, p1.vitorias());
        assertEquals(1, p4.vitorias());
        assertEquals(1, p1.posicao());
        assertEquals(2, p4.posicao());

        // ordem completa: P1, P4 (vitorias) | P6, P2 (SB) | P5, P3 (SB)
        assertEquals(List.of("P1", "P4", "P6", "P2", "P5", "P3"), nomes(linhas));
        assertEquals(5.0, porNome(linhas, "P6").buchholz(), 1e-9);
        assertEquals(3.0, porNome(linhas, "P6").sonnebornBerger(), 1e-9);
        assertEquals(5.0, porNome(linhas, "P2").buchholz(), 1e-9);
        assertEquals(2.0, porNome(linhas, "P2").sonnebornBerger(), 1e-9);
        assertEquals(4.5, porNome(linhas, "P5").buchholz(), 1e-9);
        assertEquals(1.5, porNome(linhas, "P5").sonnebornBerger(), 1e-9);
        assertEquals(4.5, porNome(linhas, "P3").buchholz(), 1e-9);
        assertEquals(1.0, porNome(linhas, "P3").sonnebornBerger(), 1e-9);
    }

    @Test
    @DisplayName("rating e o ultimo desempate: empate deixa tudo igual e o maior rating fica na frente")
    void ratingDesempata() {
        Torneio t = torneioCom(
                jogador(1, "MenorRating", 1500, 0.5, 1, 0),
                jogador(2, "MaiorRating", 2200, 0.5, 0, 1));
        rodada(t, 1, new Mesa(1, 1L, 2L) {{ resultado = RegrasSuico.EMPATE; }});

        List<LinhaClassificacao> linhas = Classificacao.calcular(t);
        assertEquals(List.of("MaiorRating", "MenorRating"), nomes(linhas));
        LinhaClassificacao maior = porNome(linhas, "MaiorRating");
        LinhaClassificacao menor = porNome(linhas, "MenorRating");
        assertEquals(0.25, maior.sonnebornBerger(), 1e-9);
        assertEquals(0.25, menor.sonnebornBerger(), 1e-9);
        assertEquals(maior.buchholz(), menor.buchholz());
    }

    @Test
    @DisplayName("bye: da 1 ponto, mas nao entra no Buchholz, nao soma SB e nao conta como vitoria")
    void byeNaoEntraNoBuchholzNemComoVitoria() {
        Torneio t = torneioCom(
                jogador(1, "Presente1", 2000, 0.5, 1, 0),
                jogador(2, "Presente2", 1800, 0.5, 0, 1),
                jogador(3, "Bye", 1600, 1.0, 0, 0));
        rodada(t, 1,
                new Mesa(1, 1L, 2L) {{ resultado = RegrasSuico.EMPATE; }},
                new Mesa(2, 3L, null));

        List<LinhaClassificacao> linhas = Classificacao.calcular(t);
        assertEquals(List.of("Bye", "Presente1", "Presente2"), nomes(linhas));
        LinhaClassificacao bye = porNome(linhas, "Bye");
        assertEquals(1.0, bye.pontos());
        assertEquals(0.0, bye.buchholz(), 1e-9);
        assertEquals(0.0, bye.sonnebornBerger(), 1e-9);
        assertEquals(0, bye.vitorias());
        assertEquals(0.5, porNome(linhas, "Presente1").buchholz(), 1e-9);
    }

    @Test
    @DisplayName("jogador sem partidas aparece com zeros; mesa ainda sem resultado nao entra nos desempates")
    void jogadorSemPartidasEMesasSemResultado() {
        Torneio t = torneioCom(
                jogador(1, "ComJogo", 2000, 0.0, 0, 0),
                jogador(2, "Adversario", 1900, 0.0, 0, 0),
                jogador(3, "SemJogo", 1800, 0.0, 0, 0));
        rodada(t, 1,
                new Mesa(1, 1L, 2L), // resultado ainda null
                new Mesa(2, 3L, null)); // bye sem ponto contado (estado inconsistente proposital)

        List<LinhaClassificacao> linhas = Classificacao.calcular(t);
        assertEquals(3, linhas.size());
        for (LinhaClassificacao l : linhas) {
            assertEquals(0.0, l.buchholz(), 1e-9);
            assertEquals(0.0, l.sonnebornBerger(), 1e-9);
            assertEquals(0, l.vitorias());
        }
        // todos com 0 pontos e mesmos desempates => rating decide
        assertEquals(List.of("ComJogo", "Adversario", "SemJogo"), nomes(linhas));
        // posicoes sequenciais 1..3
        List<Integer> posicoes = new ArrayList<>();
        for (LinhaClassificacao l : linhas) {
            posicoes.add(l.posicao());
        }
        assertEquals(List.of(1, 2, 3), posicoes);
        assertTrue(linhas.get(0).posicao() < linhas.get(1).posicao());
    }
}
