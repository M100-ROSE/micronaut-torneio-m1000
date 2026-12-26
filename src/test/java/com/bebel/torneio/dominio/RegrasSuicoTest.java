package com.bebel.torneio.dominio;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Testes puros das regras do suico: sem HTTP, sem banco, sem framework. */
class RegrasSuicoTest {

    // ------------------------------------------------------------------ helpers

    /** Cria torneio com jogadores J1..Jn (id = indice+1) e os ratings informados. */
    private static Torneio torneio(int rodadasPrevistas, int... ratings) {
        Torneio t = new Torneio(1L, "Torneio de teste", rodadasPrevistas);
        for (int i = 0; i < ratings.length; i++) {
            t.jogadores.add(new Jogador(i + 1L, 1L, "J" + (i + 1), ratings[i]));
        }
        return t;
    }

    private static String confronto(Mesa m) {
        long a = Math.min(m.brancasId, m.pretasId);
        long b = Math.max(m.brancasId, m.pretasId);
        return a + "-" + b;
    }

    private static Mesa mesaDaDupla(Rodada r, long a, long b) {
        String alvo = Math.min(a, b) + "-" + Math.max(a, b);
        for (Mesa m : r.mesas) {
            if (!m.ehBye() && confronto(m).equals(alvo)) {
                return m;
            }
        }
        return null;
    }

    private static Mesa mesaDoBye(Rodada r) {
        for (Mesa m : r.mesas) {
            if (m.ehBye()) {
                return m;
            }
        }
        return null;
    }

    /** Aplica "brancas" em todas as mesas com adversario; devolve os ids dos vencedores. */
    private static List<Long> jogarBrancasVencem(Torneio t, Rodada r) {
        List<Long> vencedores = new ArrayList<>();
        for (Mesa m : r.mesas) {
            if (!m.ehBye()) {
                RegrasSuico.aplicarResultado(t, r.numero, m.mesa, RegrasSuico.BRANCAS);
                vencedores.add(m.brancasId);
            }
        }
        return vencedores;
    }

    private static void assertErro(int status, String trechoDaMensagem, Runnable acao) {
        ErroRegra erro = assertThrows(ErroRegra.class, acao::run);
        assertEquals(status, erro.status(), "status HTTP esperado");
        if (trechoDaMensagem != null) {
            assertTrue(erro.getMessage().toLowerCase().contains(trechoDaMensagem.toLowerCase()),
                    "mensagem deveria conter '" + trechoDaMensagem + "' mas era: " + erro.getMessage());
        }
    }

    // ------------------------------------------------------------------ emparceiramento

    @Test
    @DisplayName("1a rodada: ordena por rating e equilibra os pares (1o x 2o, 3o x 4o)")
    void primeiraRodadaOrdenaPorRating() {
        Torneio t = torneio(3, 1500, 2000, 1700, 1200); // J1=1500 J2=2000 J3=1700 J4=1200
        Rodada r = RegrasSuico.gerarRodada(t);

        assertEquals(1, r.numero);
        assertEquals(2, r.mesas.size());
        assertNotNull(mesaDaDupla(r, 2, 3)); // 2000 x 1700
        assertNotNull(mesaDaDupla(r, 1, 4)); // 1500 x 1200
        assertEquals(Torneio.EM_ANDAMENTO, t.status);
    }

    @Test
    @DisplayName("em 5 rodadas com 6 jogadores nenhum confronto se repete (round-robin completo = 15 jogos)")
    void naoRepeteConfronto() {
        Torneio t = torneio(5, 2000, 1900, 1800, 1700, 1600, 1500);
        Set<String> todosOsConfrontos = new HashSet<>();

        for (int rodada = 1; rodada <= 5; rodada++) {
            Rodada r = RegrasSuico.gerarRodada(t);
            assertEquals(rodada, r.numero);
            assertEquals(3, r.mesas.size(), "6 jogadores => 3 mesas por rodada");
            assertNull(mesaDoBye(r), "numero par nao tem bye");
            for (Mesa m : r.mesas) {
                String par = confronto(m);
                assertTrue(todosOsConfrontos.add(par), "confronto repetido: " + par);
            }
            jogarBrancasVencem(t, r);
        }
        assertEquals(15, todosOsConfrontos.size(), "C(6,2) = 15 confrontos distintos");
        assertEquals(5, t.rodadas.size());
    }

    @Test
    @DisplayName("2a rodada: quem pontuou fica no topo e o rating desempata dentro do mesmo grupo")
    void segundaRodadaEmparelhaPorPontuacaoERating() {
        Torneio t = torneio(3, 2000, 1800, 1600, 1400);
        Rodada r1 = RegrasSuico.gerarRodada(t);
        // J1 vence J2 e J3 vence J4
        RegrasSuico.aplicarResultado(t, 1, mesaDaDupla(r1, 1, 2).mesa, RegrasSuico.BRANCAS);
        RegrasSuico.aplicarResultado(t, 1, mesaDaDupla(r1, 3, 4).mesa, RegrasSuico.BRANCAS);

        assertEquals(1.0, t.jogador(1).pontos);
        assertEquals(0.0, t.jogador(2).pontos);

        Rodada r2 = RegrasSuico.gerarRodada(t);
        assertNotNull(mesaDaDupla(r2, 1, 3), "os dois lideres com 1 ponto devem se enfrentar");
        assertNotNull(mesaDaDupla(r2, 2, 4), "os dois com 0 ponto devem se enfrentar");
    }

    @Test
    @DisplayName("numero impar: bye para o de menor pontuacao que ainda nao teve bye, valendo 1 ponto na hora")
    void byeParaMenorPontuacaoSemBye() {
        Torneio t = torneio(3, 2000, 1800, 1600);
        Rodada r1 = RegrasSuico.gerarRodada(t);

        assertEquals(2, r1.mesas.size(), "3 jogadores => 1 mesa + 1 bye");
        assertNotNull(mesaDaDupla(r1, 1, 2));
        Mesa bye1 = mesaDoBye(r1);
        assertNotNull(bye1, "deve existir uma mesa de bye");
        assertEquals(3L, bye1.brancasId, "o de menor rating (J3=1600) recebe o bye da 1a rodada");
        assertNull(bye1.pretasId);
        assertNull(bye1.resultado, "bye nao espera resultado");
        assertEquals(2, bye1.mesa, "bye ocupa a ultima mesa");
        assertEquals(1.0, t.jogador(3).pontos, "bye vale 1 ponto creditado na geracao");
        assertTrue(t.jogador(3).teveBye);
        assertEquals(0, t.jogador(3).coresBrancas, "bye nao conta cor");

        // completa a mesa 1: vencedor fica com 1 ponto; os outros dois com 0 e 1 (bye)
        jogarBrancasVencem(t, r1);
        Rodada r2 = RegrasSuico.gerarRodada(t);
        Mesa bye2 = mesaDoBye(r2);
        assertNotNull(bye2);
        // J3 ja teve bye; entre os que restam, o de menor pontuacao e o perdedor da mesa 1 (0 ponto)
        long idBye2 = bye2.brancasId;
        assertTrue(idBye2 == 1L || idBye2 == 2L, "bye deve ir para um dos dois que jogaram a mesa 1");
        assertEquals(0.0, t.jogador(idBye2).pontos - 1.0, "quem entrou com 0 ponto agora tem 1");
        assertNotNull(mesaDaDupla(r2, 3, idBye2 == 1L ? 2L : 1L));
    }

    @Test
    @DisplayName("com 3 rodadas e 3 jogadores, cada um recebe bye exatamente uma vez")
    void byeNaoSeRepeteEnquantoHouverQuemNaoTeve() {
        Torneio t = torneio(3, 2000, 1800, 1600);
        Set<Long> byes = new HashSet<>();
        for (int i = 0; i < 3; i++) {
            Rodada r = RegrasSuico.gerarRodada(t);
            Mesa bye = mesaDoBye(r);
            assertNotNull(bye);
            assertTrue(byes.add(bye.brancasId), "jogador " + bye.brancasId + " recebeu bye duas vezes");
            jogarBrancasVencem(t, r);
        }
        assertEquals(Set.of(1L, 2L, 3L), byes);
    }

    @Test
    @DisplayName("equilibrio de cores: quem tem menos brancas joga de brancas; ninguem repete 3x a mesma cor")
    void equilibrioDeCores() {
        Torneio t = torneio(4, 2000, 1800, 1600, 1400);
        Rodada r1 = RegrasSuico.gerarRodada(t);
        jogarBrancasVencem(t, r1); // J1 e J3 venceram de brancas

        // R1: J1 brancas, J3 brancas => ambos 1W/0B
        assertEquals(1, t.jogador(1).coresBrancas);
        assertEquals(1, t.jogador(3).coresBrancas);

        Rodada r2 = RegrasSuico.gerarRodada(t);
        Mesa m13 = mesaDaDupla(r2, 1, 3);
        Mesa m24 = mesaDaDupla(r2, 2, 4);
        assertNotNull(m13);
        assertNotNull(m24);
        // J1 vs J3: saldos iguais, decisoes iguais => o melhor ranqueado (J1) fica de brancas
        assertEquals(1L, m13.brancasId);
        assertEquals(3L, m13.pretasId);
        // J2 vs J4: ambos 0W/1B => o melhor ranqueado (J2) fica de brancas
        assertEquals(2L, m24.brancasId);
        assertEquals(4L, m24.pretasId);
        jogarBrancasVencem(t, r2); // J1 (2W/0B) e J2 (1W/1B) vencem

        // 3a rodada: J1 ja enfrentou J2 (R1) e J3 (R2), sobram J4; J2 e J3 fecham a outra mesa
        Rodada r3 = RegrasSuico.gerarRodada(t);
        assertEquals(2, r3.mesas.size());
        Mesa m14 = mesaDaDupla(r3, 1, 4);
        Mesa m23 = mesaDaDupla(r3, 2, 3);
        // J1 tem 2 brancas seguidas e J4 tem 2 pretas seguidas: J4 fica de brancas, J1 de pretas
        assertEquals(4L, m14.brancasId, "J4 (0W/2B) fica de brancas");
        assertEquals(1L, m14.pretasId, "J1 (2W/0B) fica de pretas para nao emendar 3 brancas");
        // J2 e J3 tem 1W/1B cada: desempate por ranking deixa J2 (1800) de brancas
        assertEquals(2L, m23.brancasId, "J2 (1W/1B, rating 1800) fica de brancas");
        assertEquals(3L, m23.pretasId, "J3 (1W/1B, rating 1600) fica de pretas");

        // apos 3 rodadas equilibradas ninguem tem 3 cores iguais seguidas
        jogarBrancasVencem(t, r3);
        Map<Long, List<String>> cores = RegrasSuico.historicoDeCores(t);
        for (Map.Entry<Long, List<String>> e : cores.entrySet()) {
            assertTrue(semTresSeguidas(e.getValue()), "jogador " + e.getKey() + " emendou 3x: " + e.getValue());
        }
        // J1: brancas, brancas, pretas; J4: pretas, pretas, brancas; J2: pretas, brancas, brancas
        assertEquals(List.of("brancas", "brancas", "pretas"), cores.get(1L));
        assertEquals(List.of("pretas", "pretas", "brancas"), cores.get(4L));
        assertEquals(List.of("pretas", "brancas", "brancas"), cores.get(2L));
        assertEquals(List.of("brancas", "pretas", "pretas"), cores.get(3L));
    }

    private static boolean semTresSeguidas(List<String> cores) {
        for (int i = 2; i < cores.size(); i++) {
            if (cores.get(i).equals(cores.get(i - 1)) && cores.get(i).equals(cores.get(i - 2))) {
                return false;
            }
        }
        return true;
    }

    @Test
    @DisplayName("com 2 jogadores so existe 1 rodada possivel: a 2a rodada e 409 (nunca repete confronto)")
    void comDoisJogadoresSoDaUmaRodada() {
        Torneio t = torneio(5, 2000, 1900);
        Rodada r1 = RegrasSuico.gerarRodada(t);
        assertEquals(1, r1.mesas.size());
        RegrasSuico.aplicarResultado(t, 1, 1, RegrasSuico.EMPATE);

        assertErro(409, "sem repetir", () -> RegrasSuico.gerarRodada(t));
        assertEquals(1, t.rodadas.size());
    }

    // ------------------------------------------------------------------ erros de geracao

    @Test
    @DisplayName("torneio encerrado nao gera rodada (409)")
    void torneioEncerradoNaoGeraRodada() {
        Torneio t = torneio(1, 2000, 1900);
        Rodada r1 = RegrasSuico.gerarRodada(t);
        RegrasSuico.aplicarResultado(t, 1, 1, RegrasSuico.BRANCAS);
        RegrasSuico.encerrar(t);
        assertEquals(Torneio.ENCERRADO, t.status);
        assertErro(409, "encerrado", () -> RegrasSuico.gerarRodada(t));
        assertEquals(1, t.rodadas.size());
        assertNotNull(r1);
    }

    @Test
    @DisplayName("rodada anterior com mesa sem resultado bloqueia a proxima (409)")
    void rodadaIncompletaNaoGeraProxima() {
        Torneio t = torneio(3, 2000, 1800, 1600, 1400);
        Rodada r1 = RegrasSuico.gerarRodada(t);
        RegrasSuico.aplicarResultado(t, 1, 1, RegrasSuico.BRANCAS); // mesa 2 continua sem resultado

        assertErro(409, "sem resultado", () -> RegrasSuico.gerarRodada(t));
        assertEquals(1, t.rodadas.size());
        assertNull(r1.mesa(2).resultado);
    }

    @Test
    @DisplayName("nao gera alem das rodadas previstas (409)")
    void todasAsRodadasPrevistasJaGeradas() {
        Torneio t = torneio(1, 2000, 1900);
        RegrasSuico.gerarRodada(t);
        RegrasSuico.aplicarResultado(t, 1, 1, RegrasSuico.EMPATE);
        assertErro(409, "previstas", () -> RegrasSuico.gerarRodada(t));
    }

    @Test
    @DisplayName("sem emparelhamento possivel sem repetir confronto, retorna 409 em vez de repetir")
    void semEmparelhamentoSemRepetir() {
        Torneio t = torneio(2, 2000, 1900);
        RegrasSuico.gerarRodada(t);
        RegrasSuico.aplicarResultado(t, 1, 1, RegrasSuico.BRANCAS);
        assertErro(409, "sem repetir", () -> RegrasSuico.gerarRodada(t));
        assertEquals(1, t.rodadas.size());
    }

    @Test
    @DisplayName("menos de 2 jogadores nao gera rodada (409)")
    void precisaDeAoMenosDoisJogadores() {
        Torneio t = torneio(3, 2000);
        assertErro(409, "2 jogadores", () -> RegrasSuico.gerarRodada(t));
    }

    // ------------------------------------------------------------------ resultados

    @Test
    @DisplayName("resultado fora de brancas/pretas/empate e recusado (400) sem alterar estado")
    void resultadoInvalidoRecusado() {
        Torneio t = torneio(2, 2000, 1800, 1600, 1400);
        RegrasSuico.gerarRodada(t);

        assertErro(400, "invalido", () -> RegrasSuico.aplicarResultado(t, 1, 1, "vitoria"));
        assertErro(400, "invalido", () -> RegrasSuico.aplicarResultado(t, 1, 1, "BRANCAS"));
        assertErro(400, "invalido", () -> RegrasSuico.aplicarResultado(t, 1, 1, null));

        assertNull(t.rodada(1).mesa(1).resultado);
        assertEquals(0.0, t.jogador(1).pontos);
        assertEquals(0.0, t.jogador(2).pontos);
        assertEquals(0, t.jogador(1).coresBrancas + t.jogador(1).coresPretas);
    }

    @Test
    @DisplayName("resultado so pode ser registrado uma vez por mesa (409)")
    void resultadoDuplicadoRecusado() {
        Torneio t = torneio(2, 2000, 1800, 1600, 1400);
        RegrasSuico.gerarRodada(t);
        RegrasSuico.aplicarResultado(t, 1, 1, RegrasSuico.BRANCAS);
        double somaAntes = t.jogador(1).pontos + t.jogador(2).pontos + t.jogador(3).pontos + t.jogador(4).pontos;

        assertErro(409, "ja foi registrado", () -> RegrasSuico.aplicarResultado(t, 1, 1, RegrasSuico.PRETAS));

        double somaDepois = t.jogador(1).pontos + t.jogador(2).pontos + t.jogador(3).pontos + t.jogador(4).pontos;
        assertEquals(1.0, somaAntes);
        assertEquals(somaAntes, somaDepois, "tentativa recusada nao pode pontuar de novo");
        assertEquals(RegrasSuico.BRANCAS, t.rodada(1).mesa(1).resultado);
    }

    @Test
    @DisplayName("mesa de bye nao aceita resultado (409)")
    void resultadoEmMesaDeByeRecusado() {
        Torneio t = torneio(2, 2000, 1800, 1600);
        Rodada r1 = RegrasSuico.gerarRodada(t);
        Mesa bye = mesaDoBye(r1);
        assertNotNull(bye);
        assertErro(409, "bye", () -> RegrasSuico.aplicarResultado(t, 1, bye.mesa, RegrasSuico.BRANCAS));
        assertNull(bye.resultado);
    }

    @Test
    @DisplayName("rodada ou mesa inexistente retorna 404")
    void resultadoEmRodadaOuMesaInexistente() {
        Torneio t = torneio(2, 2000, 1800, 1600, 1400);
        RegrasSuico.gerarRodada(t);
        assertErro(404, "rodada", () -> RegrasSuico.aplicarResultado(t, 9, 1, RegrasSuico.BRANCAS));
        assertErro(404, "mesa", () -> RegrasSuico.aplicarResultado(t, 1, 9, RegrasSuico.BRANCAS));
    }

    @Test
    @DisplayName("aplicar resultado atualiza pontos (1/0/0,5) e a contagem de cores dos dois jogadores")
    void resultadoAtualizaPontosEContagemDeCores() {
        Torneio t = torneio(2, 2000, 1800, 1600, 1400);
        Rodada r1 = RegrasSuico.gerarRodada(t);
        Mesa m1 = r1.mesa(1);
        Mesa m2 = r1.mesa(2);

        RegrasSuico.aplicarResultado(t, 1, 1, RegrasSuico.EMPATE);
        assertEquals(0.5, t.jogador(m1.brancasId).pontos);
        assertEquals(0.5, t.jogador(m1.pretasId).pontos);
        assertEquals(1, t.jogador(m1.brancasId).coresBrancas);
        assertEquals(0, t.jogador(m1.brancasId).coresPretas);
        assertEquals(0, t.jogador(m1.pretasId).coresBrancas);
        assertEquals(1, t.jogador(m1.pretasId).coresPretas);

        RegrasSuico.aplicarResultado(t, 1, 2, RegrasSuico.PRETAS);
        assertEquals(0.0, t.jogador(m2.brancasId).pontos);
        assertEquals(1.0, t.jogador(m2.pretasId).pontos);
        assertEquals(1, t.jogador(m2.brancasId).coresBrancas);
        assertEquals(1, t.jogador(m2.pretasId).coresPretas);

        assertEquals(RegrasSuico.EMPATE, m1.resultado);
        assertEquals(RegrasSuico.PRETAS, m2.resultado);
        // total de pontos distribuidos = 2 (um empate + uma vitoria)
        double soma = t.jogadores.stream().mapToDouble(j -> j.pontos).sum();
        assertEquals(2.0, soma, 1e-9);
    }

    // ------------------------------------------------------------------ encerramento

    @Test
    @DisplayName("encerrar exige todas as rodadas previstas geradas e completas")
    void encerrarExigeRodadasCompletas() {
        Torneio t = torneio(2, 2000, 1800, 1600, 1400);

        assertErro(409, "faltam rodadas", () -> RegrasSuico.encerrar(t));

        Rodada r1 = RegrasSuico.gerarRodada(t);
        assertErro(409, "faltam rodadas", () -> RegrasSuico.encerrar(t));

        RegrasSuico.aplicarResultado(t, 1, 1, RegrasSuico.EMPATE); // r1 ainda incompleta
        assertErro(409, "faltam rodadas", () -> RegrasSuico.encerrar(t));
        assertEquals(Torneio.EM_ANDAMENTO, t.status);

        RegrasSuico.aplicarResultado(t, 1, 2, RegrasSuico.BRANCAS);
        assertErro(409, "faltam rodadas", () -> RegrasSuico.encerrar(t));

        Rodada r2 = RegrasSuico.gerarRodada(t);
        assertErro(409, "sem resultado", () -> RegrasSuico.encerrar(t));

        RegrasSuico.aplicarResultado(t, 2, 1, RegrasSuico.EMPATE);
        RegrasSuico.aplicarResultado(t, 2, 2, RegrasSuico.EMPATE);
        RegrasSuico.encerrar(t);
        assertEquals(Torneio.ENCERRADO, t.status);
        assertNotNull(r1);
        assertNotNull(r2);

        // encerrado: nao aceita mais resultado nem novo encerramento
        assertErro(409, "encerrado", () -> RegrasSuico.aplicarResultado(t, 2, 1, RegrasSuico.BRANCAS));
        assertErro(409, "encerrado", () -> RegrasSuico.encerrar(t));
    }
}
