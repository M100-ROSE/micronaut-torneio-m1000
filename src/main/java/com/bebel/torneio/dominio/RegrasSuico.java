package com.bebel.torneio.dominio;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Regras puras do sistema suico. Nenhuma dependencia de HTTP, banco ou framework:
 * tudo aqui e testavel com objetos em memoria.
 *
 * <p>Decisoes documentadas no README:</p>
 * <ul>
 *   <li>bye vale 1 ponto e e creditado no momento em que a rodada e gerada (a mesa nao espera resultado);</li>
 *   <li>bye nao conta como vitoria e nao entra no Buchholz (nao tem adversario);</li>
 *   <li>cada jogador recebe no maximo um bye; se todos ja tiveram, o bye cai no ultimo colocado mesmo assim.</li>
 * </ul>
 */
public final class RegrasSuico {

    public static final String BRANCAS = "brancas";
    public static final String PRETAS = "pretas";
    public static final String EMPATE = "empate";

    private static final Set<String> RESULTADOS_VALIDOS = Set.of(BRANCAS, PRETAS, EMPATE);

    private RegrasSuico() {
    }

    // ------------------------------------------------------------------ emparceiramento

    /**
     * Gera a proxima rodada do torneio (mutando jogadores/rodadas).
     *
     * @throws ErroRegra 409 se o torneio estiver encerrado, se todas as rodadas ja foram geradas,
     *                   se a rodada anterior tiver mesa sem resultado ou se o emparelhamento
     *                   sem repeticao for impossivel; 409 tambem com menos de 2 jogadores.
     */
    public static Rodada gerarRodada(Torneio torneio) {
        if (Torneio.ENCERRADO.equals(torneio.status)) {
            throw ErroRegra.conflito("torneio encerrado: nao e possivel gerar novas rodadas");
        }
        if (torneio.rodadas.size() >= torneio.rodadasPrevistas) {
            throw ErroRegra.conflito("as " + torneio.rodadasPrevistas
                    + " rodadas previstas ja foram geradas");
        }
        Rodada anterior = torneio.ultimaRodada();
        if (anterior != null && !rodadaCompleta(anterior)) {
            throw ErroRegra.conflito("rodada " + anterior.numero
                    + " ainda tem mesas sem resultado registrado");
        }
        if (torneio.jogadores.size() < 2) {
            throw ErroRegra.conflito("sao necessarios ao menos 2 jogadores para gerar a rodada");
        }

        List<Jogador> ordenados = ordenarParaEmparceirar(torneio.jogadores);
        Jogador bye = null;
        if (ordenados.size() % 2 != 0) {
            bye = escolherBye(ordenados);
            ordenados.remove(bye);
        }

        Set<String> confrontos = confrontosJaOcorridos(torneio);
        List<int[]> pares = new ArrayList<>();
        if (!emparelhar(ordenados, new boolean[ordenados.size()], new ArrayList<>(), confrontos, pares)) {
            throw ErroRegra.conflito("nao foi possivel emparelhar sem repetir um confronto ja ocorrido");
        }

        int numero = torneio.rodadas.size() + 1;
        Rodada rodada = new Rodada(numero);
        int mesa = 1;
        for (int[] par : pares) {
            Jogador a = ordenados.get(par[0]);
            Jogador b = ordenados.get(par[1]);
            boolean aComBrancas = decidirBrancas(torneio, a, b);
            rodada.mesas.add(new Mesa(mesa++,
                    aComBrancas ? a.id : b.id,
                    aComBrancas ? b.id : a.id));
        }
        if (bye != null) {
            // bye: ponto creditado na hora, sem cor e sem resultado a registrar
            bye.pontos += 1;
            bye.teveBye = true;
            rodada.mesas.add(new Mesa(mesa, bye.id, null));
        }

        torneio.rodadas.add(rodada);
        if (Torneio.INSCRICOES.equals(torneio.status)) {
            torneio.status = Torneio.EM_ANDAMENTO;
        }
        return rodada;
    }

    /** Ordenacao do suico: pontos desc, rating desc, id asc (desempate estavel). */
    public static List<Jogador> ordenarParaEmparceirar(List<Jogador> jogadores) {
        List<Jogador> copia = new ArrayList<>(jogadores);
        copia.sort(Comparator
                .comparingDouble((Jogador j) -> -j.pontos)
                .thenComparing(Comparator.comparingInt((Jogador j) -> -j.rating))
                .thenComparingLong(j -> j.id));
        return copia;
    }

    /**
     * Bye para o jogador de menor pontuacao que ainda nao teve bye. Se todos ja tiveram,
     * o ultimo colocado recebe de novo (situacao inevitavel, so ocorre apos muitas rodadas).
     */
    private static Jogador escolherBye(List<Jogador> ordenados) {
        for (int i = ordenados.size() - 1; i >= 0; i--) {
            if (!ordenados.get(i).teveBye) {
                return ordenados.get(i);
            }
        }
        return ordenados.get(ordenados.size() - 1);
    }

    /**
     * Backtracking sobre a lista ordenada: sempre tenta casar o primeiro jogador ainda livre com
     * o primeiro adversario valido (nunca repetido). Se um ramo falha, volta e tenta outro.
     */
    private static boolean emparelhar(List<Jogador> lista, boolean[] usado, List<int[]> parcial,
                                      Set<String> confrontos, List<int[]> saida) {
        int i = -1;
        for (int k = 0; k < lista.size(); k++) {
            if (!usado[k]) {
                i = k;
                break;
            }
        }
        if (i < 0) {
            saida.addAll(parcial);
            return true;
        }
        usado[i] = true;
        for (int j = i + 1; j < lista.size(); j++) {
            if (usado[j]) {
                continue;
            }
            if (confrontos.contains(chave(lista.get(i).id, lista.get(j).id))) {
                continue;
            }
            usado[j] = true;
            parcial.add(new int[]{i, j});
            if (emparelhar(lista, usado, parcial, confrontos, saida)) {
                return true;
            }
            parcial.remove(parcial.size() - 1);
            usado[j] = false;
        }
        usado[i] = false;
        return false;
    }

    /**
     * Decide quem joga de brancas minimizando penalidades:
     * 1) repetir a mesma cor pela terceira vez seguida (peso alto);
     * 2) desequilibrar a diferenca entre brancas e pretas.
     * Empate: quem tem menos brancas joga de brancas; depois quem jogou menos partidas;
     * por fim o melhor ranqueado (a, que vem primeiro na ordenacao).
     */
    static boolean decidirBrancas(Torneio torneio, Jogador a, Jogador b) {
        Map<Long, List<String>> cores = historicoDeCores(torneio);
        int opcaoABrancas = penalidade(a, cores.getOrDefault(a.id, List.of()), true)
                + penalidade(b, cores.getOrDefault(b.id, List.of()), false);
        int opcaoBBrancas = penalidade(a, cores.getOrDefault(a.id, List.of()), false)
                + penalidade(b, cores.getOrDefault(b.id, List.of()), true);

        if (opcaoABrancas != opcaoBBrancas) {
            return opcaoABrancas < opcaoBBrancas;
        }
        if (a.coresBrancas != b.coresBrancas) {
            return a.coresBrancas < b.coresBrancas;
        }
        int jogosA = a.coresBrancas + a.coresPretas;
        int jogosB = b.coresBrancas + b.coresPretas;
        if (jogosA != jogosB) {
            return jogosA < jogosB;
        }
        return true;
    }

    private static int penalidade(Jogador j, List<String> cores, boolean brancas) {
        int saldo = j.coresBrancas - j.coresPretas + (brancas ? 1 : -1);
        int total = Math.abs(saldo);
        String cor = brancas ? BRANCAS : PRETAS;
        if (terminaComDuas(cores, cor)) {
            total += 10; // evita 3x seguidas da mesma cor quando ha alternativa
        }
        return total;
    }

    private static boolean terminaComDuas(List<String> cores, String cor) {
        int n = cores.size();
        return n >= 2 && cor.equals(cores.get(n - 1)) && cor.equals(cores.get(n - 2));
    }

    /** Cores jogadas por jogador, na ordem das rodadas (so mesas com adversario e resultado). */
    public static Map<Long, List<String>> historicoDeCores(Torneio torneio) {
        Map<Long, List<String>> cores = new HashMap<>();
        for (Rodada r : torneio.rodadas) {
            for (Mesa m : r.mesas) {
                if (m.ehBye() || m.resultado == null) {
                    continue;
                }
                cores.computeIfAbsent(m.brancasId, k -> new ArrayList<>()).add(BRANCAS);
                cores.computeIfAbsent(m.pretasId, k -> new ArrayList<>()).add(PRETAS);
            }
        }
        return cores;
    }

    private static Set<String> confrontosJaOcorridos(Torneio torneio) {
        Set<String> confrontos = new HashSet<>();
        for (Rodada r : torneio.rodadas) {
            for (Mesa m : r.mesas) {
                if (!m.ehBye()) {
                    confrontos.add(chave(m.brancasId, m.pretasId));
                }
            }
        }
        return confrontos;
    }

    private static String chave(long a, long b) {
        return Math.min(a, b) + ":" + Math.max(a, b);
    }

    // ------------------------------------------------------------------ resultados

    /** Aplica o resultado de uma mesa, atualizando pontos e contagem de cores. */
    public static void aplicarResultado(Torneio torneio, int numeroRodada, int numeroMesa, String resultado) {
        if (Torneio.ENCERRADO.equals(torneio.status)) {
            throw ErroRegra.conflito("torneio encerrado: nao aceita novos resultados");
        }
        if (resultado == null || !RESULTADOS_VALIDOS.contains(resultado)) {
            throw ErroRegra.invalido("resultado invalido: use \"brancas\", \"pretas\" ou \"empate\"");
        }
        Rodada rodada = torneio.rodada(numeroRodada);
        if (rodada == null) {
            throw ErroRegra.naoEncontrado("rodada " + numeroRodada + " nao encontrada");
        }
        Mesa mesa = rodada.mesa(numeroMesa);
        if (mesa == null) {
            throw ErroRegra.naoEncontrado("mesa " + numeroMesa + " nao encontrada na rodada " + numeroRodada);
        }
        if (mesa.ehBye()) {
            throw ErroRegra.conflito("mesa " + numeroMesa + " e um bye: nao aceita resultado");
        }
        if (mesa.resultado != null) {
            throw ErroRegra.conflito("resultado da mesa " + numeroMesa + " da rodada "
                    + numeroRodada + " ja foi registrado");
        }

        Jogador brancas = torneio.jogador(mesa.brancasId);
        Jogador pretas = torneio.jogador(mesa.pretasId);
        switch (resultado) {
            case BRANCAS -> brancas.pontos += 1;
            case PRETAS -> pretas.pontos += 1;
            default -> {
                brancas.pontos += 0.5;
                pretas.pontos += 0.5;
            }
        }
        brancas.coresBrancas++;
        pretas.coresPretas++;
        mesa.resultado = resultado;
    }

    /** Rodada completa = todas as mesas com adversario tem resultado (bye ja e auto-completo). */
    public static boolean rodadaCompleta(Rodada rodada) {
        for (Mesa m : rodada.mesas) {
            if (!m.ehBye() && m.resultado == null) {
                return false;
            }
        }
        return true;
    }

    public static boolean torneioCompleto(Torneio torneio) {
        if (torneio.rodadas.size() < torneio.rodadasPrevistas) {
            return false;
        }
        for (Rodada r : torneio.rodadas) {
            if (!rodadaCompleta(r)) {
                return false;
            }
        }
        return true;
    }

    /** Encerra o torneio exigindo todas as rodadas previstas jogadas. */
    public static void encerrar(Torneio torneio) {
        if (Torneio.ENCERRADO.equals(torneio.status)) {
            throw ErroRegra.conflito("torneio ja esta encerrado");
        }
        if (torneio.rodadas.size() < torneio.rodadasPrevistas) {
            throw ErroRegra.conflito("faltam rodadas: " + torneio.rodadas.size() + " de "
                    + torneio.rodadasPrevistas + " jogadas");
        }
        for (Rodada r : torneio.rodadas) {
            if (!rodadaCompleta(r)) {
                throw ErroRegra.conflito("rodada " + r.numero + " ainda tem mesas sem resultado");
            }
        }
        if (torneio.jogadores.isEmpty()) {
            throw ErroRegra.conflito("torneio sem jogadores nao pode ser encerrado");
        }
        torneio.status = Torneio.ENCERRADO;
    }
}
