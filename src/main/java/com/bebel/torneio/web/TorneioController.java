package com.bebel.torneio.web;

import com.bebel.torneio.dominio.ErroRegra;
import com.bebel.torneio.dominio.Jogador;
import com.bebel.torneio.dominio.LinhaClassificacao;
import com.bebel.torneio.dominio.Rodada;
import com.bebel.torneio.dominio.Torneio;
import com.bebel.torneio.servico.NovoJogador;
import com.bebel.torneio.servico.ResultadoAplicado;
import com.bebel.torneio.servico.TorneioServico;
import com.fasterxml.jackson.databind.JsonNode;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.annotation.Body;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.core.annotation.Nullable;
import io.micronaut.http.annotation.PathVariable;
import io.micronaut.http.annotation.Post;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Camada HTTP: so traduz JSON <-> chamadas de {@link TorneioServico}.
 * Erros de regra viram HTTP pelo {@link TratadorDeErros}; aqui nao existe regra de negocio.
 */
@Controller("/")
public class TorneioController {

    private final TorneioServico servico;

    public TorneioController(TorneioServico servico) {
        this.servico = servico;
    }

    @Get("/saude")
    public Map<String, String> saude() {
        return Map.of("status", "ok");
    }

    @Post("/torneios")
    public HttpResponse<Torneio> criarTorneio(@Body @Nullable JsonNode corpo) {
        JsonNode obj = exigirObjeto(corpo);
        String nome = texto(obj, "nome");
        Integer rodadas = inteiro(obj, "rodadasPrevistas");
        return HttpResponse.status(HttpStatus.CREATED).body(servico.criarTorneio(nome, rodadas));
    }

    @Post("/torneios/{id}/jogadores")
    public HttpResponse<Map<String, Object>> adicionarJogadores(@PathVariable long id,
                                                                 @Body @Nullable JsonNode corpo) {
        List<NovoJogador> entradas = lerJogadores(corpo);
        List<Jogador> criados = servico.adicionarJogadores(id, entradas);
        Map<String, Object> resposta = new LinkedHashMap<>();
        resposta.put("quantidade", criados.size());
        resposta.put("jogadores", criados);
        return HttpResponse.status(HttpStatus.CREATED).body(resposta);
    }

    @Post("/torneios/{id}/rodadas")
    public HttpResponse<Rodada> gerarRodada(@PathVariable long id) {
        return HttpResponse.status(HttpStatus.CREATED).body(servico.gerarRodada(id));
    }

    @Post("/torneios/{id}/resultados")
    public ResultadoAplicado registrarResultado(@PathVariable long id, @Body @Nullable JsonNode corpo) {
        JsonNode obj = exigirObjeto(corpo);
        Integer rodada = inteiro(obj, "rodada");
        Integer mesa = inteiro(obj, "mesa");
        String resultado = texto(obj, "resultado");
        return servico.aplicarResultado(id, rodada, mesa, resultado);
    }

    @Get("/torneios/{id}/rodadas")
    public Map<String, Object> listarRodadas(@PathVariable long id) {
        Torneio torneio = servico.buscarTorneio(id);
        List<Rodada> rodadas = servico.listarRodadas(id);
        Map<String, Object> resposta = new LinkedHashMap<>();
        resposta.put("torneioId", torneio.id);
        resposta.put("rodadasPrevistas", torneio.rodadasPrevistas);
        resposta.put("totalRodadas", rodadas.size());
        resposta.put("rodadas", rodadas);
        return resposta;
    }

    @Get("/torneios/{id}/classificacao")
    public Map<String, Object> classificacao(@PathVariable long id) {
        Torneio torneio = servico.buscarTorneio(id);
        List<LinhaClassificacao> linhas = servico.classificacao(id);
        Map<String, Object> resposta = new LinkedHashMap<>();
        resposta.put("torneioId", torneio.id);
        resposta.put("status", torneio.status);
        resposta.put("classificacao", linhas);
        return resposta;
    }

    @Post("/torneios/{id}/encerrar")
    public Map<String, Object> encerrar(@PathVariable long id) {
        Torneio torneio = servico.encerrar(id);
        Map<String, Object> resposta = new LinkedHashMap<>();
        resposta.put("id", torneio.id);
        resposta.put("nome", torneio.nome);
        resposta.put("status", torneio.status);
        resposta.put("rodadasJogadas", torneio.rodadas.size());
        return resposta;
    }

    @Get("/resumo")
    public Map<String, Object> resumo() {
        return servico.resumo();
    }

    // ------------------------------------------------------------------ parsing/validacao de forma

    private static JsonNode exigirObjeto(JsonNode corpo) {
        if (corpo == null || corpo.isNull() || corpo.isMissingNode()) {
            throw ErroRegra.invalido("corpo JSON e obrigatorio");
        }
        if (!corpo.isObject()) {
            throw ErroRegra.invalido("corpo JSON deve ser um objeto");
        }
        return corpo;
    }

    private static List<NovoJogador> lerJogadores(JsonNode corpo) {
        if (corpo == null || corpo.isNull() || corpo.isMissingNode()) {
            throw ErroRegra.invalido("corpo JSON e obrigatorio: envie uma lista de jogadores");
        }
        JsonNode lista = corpo;
        if (corpo.isObject()) {
            lista = corpo.get("jogadores");
            if (lista == null || !lista.isArray()) {
                throw ErroRegra.invalido("envie um array de jogadores (ou {\"jogadores\":[...]})");
            }
        }
        if (!lista.isArray()) {
            throw ErroRegra.invalido("corpo deve ser um array de jogadores");
        }
        List<NovoJogador> entradas = new ArrayList<>();
        for (int i = 0; i < lista.size(); i++) {
            JsonNode item = lista.get(i);
            if (item == null || !item.isObject()) {
                throw ErroRegra.invalido("jogador na posicao " + i + " deve ser um objeto");
            }
            entradas.add(new NovoJogador(texto(item, "nome"), inteiro(item, "rating")));
        }
        return entradas;
    }

    private static String texto(JsonNode obj, String campo) {
        JsonNode valor = obj.get(campo);
        if (valor == null || valor.isNull()) {
            return null;
        }
        if (!valor.isTextual()) {
            throw ErroRegra.invalido(campo + " deve ser um texto");
        }
        return valor.asText();
    }

    private static Integer inteiro(JsonNode obj, String campo) {
        JsonNode valor = obj.get(campo);
        if (valor == null || valor.isNull()) {
            return null;
        }
        if (!valor.isIntegralNumber() || !valor.canConvertToInt()) {
            throw ErroRegra.invalido(campo + " deve ser um numero inteiro");
        }
        return valor.intValue();
    }
}
