package com.bebel.torneio.servico;

import com.bebel.torneio.armazenamento.ArmazenamentoJson;
import com.bebel.torneio.armazenamento.ArmazenamentoJson.Estado;
import com.bebel.torneio.dominio.Classificacao;
import com.bebel.torneio.dominio.ErroRegra;
import com.bebel.torneio.dominio.Jogador;
import com.bebel.torneio.dominio.LinhaClassificacao;
import com.bebel.torneio.dominio.Mesa;
import com.bebel.torneio.dominio.RegrasSuico;
import com.bebel.torneio.dominio.Rodada;
import com.bebel.torneio.dominio.Torneio;
import jakarta.inject.Singleton;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Orquestracao: valida entrada, abre transacao no {@link ArmazenamentoJson}, delega as regras
 * para o pacote {@code dominio} e devolve o resultado. Nenhuma regra de xadrez mora aqui.
 */
@Singleton
public class TorneioServico {

    private static final int MAX_NOME_TORNEIO = 100;
    private static final int MAX_NOME_JOGADOR = 80;
    private static final int MAX_RATING = 4000;

    private final ArmazenamentoJson armazenamento;

    public TorneioServico(ArmazenamentoJson armazenamento) {
        this.armazenamento = armazenamento;
    }

    public Torneio criarTorneio(String nome, Integer rodadasPrevistas) {
        String nomeLimpo = nome == null ? "" : nome.trim();
        if (nomeLimpo.isEmpty()) {
            throw ErroRegra.invalido("nome do torneio e obrigatorio");
        }
        if (nomeLimpo.length() > MAX_NOME_TORNEIO) {
            throw ErroRegra.invalido("nome do torneio deve ter no maximo " + MAX_NOME_TORNEIO + " caracteres");
        }
        if (rodadasPrevistas == null) {
            throw ErroRegra.invalido("rodadasPrevistas e obrigatorio (1 a 15)");
        }
        if (rodadasPrevistas < 1 || rodadasPrevistas > 15) {
            throw ErroRegra.invalido("rodadasPrevistas deve estar entre 1 e 15");
        }
        return armazenamento.mutar(estado -> {
            Torneio torneio = new Torneio(estado.proximoIdTorneio++, nomeLimpo, rodadasPrevistas);
            estado.torneios.add(torneio);
            return torneio;
        });
    }

    public List<Torneio> listarTorneios() {
        return armazenamento.ler(estado -> List.copyOf(estado.torneios));
    }

    public Torneio buscarTorneio(long torneioId) {
        return armazenamento.ler(estado -> buscar(estado, torneioId));
    }

    public List<Jogador> adicionarJogadores(long torneioId, List<NovoJogador> entradas) {
        if (entradas == null || entradas.isEmpty()) {
            throw ErroRegra.invalido("informe ao menos um jogador em uma lista nao vazia");
        }
        return armazenamento.mutar(estado -> {
            Torneio torneio = buscar(estado, torneioId);
            if (!Torneio.INSCRICOES.equals(torneio.status)) {
                throw ErroRegra.conflito("torneio ja iniciou (status " + torneio.status
                        + "): inscricoes estao encerradas");
            }
            List<String> nomesNovos = new ArrayList<>();
            List<Integer> ratingsNovos = new ArrayList<>();
            for (int i = 0; i < entradas.size(); i++) {
                NovoJogador entrada = entradas.get(i);
                if (entrada == null) {
                    throw ErroRegra.invalido("jogador na posicao " + i + " esta vazio");
                }
                String nome = entrada.nome() == null ? "" : entrada.nome().trim();
                if (nome.isEmpty()) {
                    throw ErroRegra.invalido("nome do jogador na posicao " + i + " e obrigatorio");
                }
                if (nome.length() > MAX_NOME_JOGADOR) {
                    throw ErroRegra.invalido("nome do jogador na posicao " + i + " deve ter no maximo "
                            + MAX_NOME_JOGADOR + " caracteres");
                }
                int rating = entrada.rating() == null ? 0 : entrada.rating();
                if (rating < 0 || rating > MAX_RATING) {
                    throw ErroRegra.invalido("rating de " + nome + " deve estar entre 0 e " + MAX_RATING);
                }
                for (Jogador existente : torneio.jogadores) {
                    if (existente.nome.equalsIgnoreCase(nome)) {
                        throw ErroRegra.conflito("ja existe jogador com o nome \"" + nome + "\" neste torneio");
                    }
                }
                for (String jaNaLista : nomesNovos) {
                    if (jaNaLista.equalsIgnoreCase(nome)) {
                        throw ErroRegra.conflito("nome repetido na requisicao: \"" + nome + "\"");
                    }
                }
                nomesNovos.add(nome);
                ratingsNovos.add(rating);
            }
            List<Jogador> criados = new ArrayList<>(nomesNovos.size());
            for (int i = 0; i < nomesNovos.size(); i++) {
                Jogador jogador = new Jogador(estado.proximoIdJogador++, torneio.id, nomesNovos.get(i), ratingsNovos.get(i));
                torneio.jogadores.add(jogador);
                criados.add(jogador);
            }
            return criados;
        });
    }

    public Rodada gerarRodada(long torneioId) {
        return armazenamento.mutar(estado -> RegrasSuico.gerarRodada(buscar(estado, torneioId)));
    }

    public ResultadoAplicado aplicarResultado(long torneioId, Integer rodada, Integer mesa, String resultado) {
        if (rodada == null || mesa == null) {
            throw ErroRegra.invalido("rodada e mesa sao obrigatorios");
        }
        return armazenamento.mutar(estado -> {
            Torneio torneio = buscar(estado, torneioId);
            RegrasSuico.aplicarResultado(torneio, rodada, mesa, resultado);
            Mesa aplicada = torneio.rodada(rodada).mesa(mesa);
            return new ResultadoAplicado(rodada, mesa, aplicada.resultado,
                    torneio.jogador(aplicada.brancasId), torneio.jogador(aplicada.pretasId));
        });
    }

    public List<Rodada> listarRodadas(long torneioId) {
        return armazenamento.ler(estado -> List.copyOf(buscar(estado, torneioId).rodadas));
    }

    public List<LinhaClassificacao> classificacao(long torneioId) {
        return armazenamento.ler(estado -> Classificacao.calcular(buscar(estado, torneioId)));
    }

    public Torneio encerrar(long torneioId) {
        return armazenamento.mutar(estado -> {
            Torneio torneio = buscar(estado, torneioId);
            RegrasSuico.encerrar(torneio);
            return torneio;
        });
    }

    public Map<String, Object> resumo() {
        return armazenamento.ler(estado -> {
            Map<String, Object> resumo = new LinkedHashMap<>();
            resumo.put("torneios", (long) estado.torneios.size());
            resumo.put("jogadores", estado.totalJogadores());
            resumo.put("rodadasGeradas", estado.totalRodadas());
            return resumo;
        });
    }

    private static Torneio buscar(Estado estado, long torneioId) {
        for (Torneio torneio : estado.torneios) {
            if (torneio.id == torneioId) {
                return torneio;
            }
        }
        throw ErroRegra.naoEncontrado("torneio " + torneioId + " nao encontrado");
    }
}
