package com.bebel.torneio.web;

import com.fasterxml.jackson.databind.JsonNode;
import io.micronaut.context.annotation.Property;
import io.micronaut.core.type.Argument;
import io.micronaut.http.HttpRequest;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.MediaType;
import io.micronaut.http.MutableHttpRequest;
import io.micronaut.http.client.HttpClient;
import io.micronaut.http.client.annotation.Client;
import io.micronaut.http.client.exceptions.HttpClientResponseException;
import io.micronaut.test.extensions.junit5.annotation.MicronautTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Testes HTTP de ponta a ponta: sobem o servidor Netty do Micronaut e conversam pela rede
 * com o {@link HttpClient}. O arquivo JSON e isolado em target/dados-teste.
 */
@MicronautTest
@Property(name = "DADOS_JSON", value = "target/dados-teste/api-dados.json")
class TorneioApiTest {

    private static final Path ARQUIVO_DADOS = Path.of("target/dados-teste/api-dados.json");

    @Inject
    @Client("/")
    HttpClient client;

    @BeforeAll
    static void limparDados() throws IOException {
        Files.deleteIfExists(ARQUIVO_DADOS);
    }

    // ------------------------------------------------------------------ helpers

    @SuppressWarnings({"unchecked", "rawtypes"})
    private HttpResponse<JsonNode> trocar(MutableHttpRequest<?> req) {
        try {
            return client.toBlocking().exchange(req, Argument.of(JsonNode.class));
        } catch (HttpClientResponseException e) {
            // em 4xx/5xx o Micronaut lanca a excecao e nao decodifica o corpo do erro;
            // decodificamos manualmente para conseguir inspecionar {"erro":"..."}.
            JsonNode corpo = e.getResponse().getBody(Argument.of(JsonNode.class)).orElse(null);
            return (HttpResponse) HttpResponse.status(e.getStatus()).body(corpo);
        }
    }

    private HttpResponse<JsonNode> postJson(String caminho, String json) {
        return trocar(HttpRequest.POST(caminho, json).contentType(MediaType.APPLICATION_JSON_TYPE));
    }

    private HttpResponse<JsonNode> postSemCorpo(String caminho) {
        return trocar(HttpRequest.POST(caminho, ""));
    }

    private HttpResponse<JsonNode> get(String caminho) {
        return trocar(HttpRequest.GET(caminho));
    }

    private long criarTorneio(String nome, int rodadas) {
        HttpResponse<JsonNode> r = postJson("/torneios",
                "{\"nome\":\"" + nome + "\",\"rodadasPrevistas\":" + rodadas + "}");
        assertEquals(201, r.getStatus().getCode(), "criar torneio: " + r.body());
        return r.body().get("id").asLong();
    }

    private JsonNode adicionarJogadores(long torneioId, String... nomes) {
        StringBuilder corpo = new StringBuilder("[");
        for (int i = 0; i < nomes.length; i++) {
            if (i > 0) {
                corpo.append(',');
            }
            corpo.append("{\"nome\":\"").append(nomes[i]).append("\",\"rating\":").append(2000 - i * 100).append('}');
        }
        corpo.append(']');
        HttpResponse<JsonNode> r = postJson("/torneios/" + torneioId + "/jogadores", corpo.toString());
        assertEquals(201, r.getStatus().getCode(), "adicionar jogadores: " + r.body());
        return r.body();
    }

    private HttpResponse<JsonNode> registrarResultado(long torneioId, int rodada, int mesa, String resultado) {
        return postJson("/torneios/" + torneioId + "/resultados",
                "{\"rodada\":" + rodada + ",\"mesa\":" + mesa + ",\"resultado\":\"" + resultado + "\"}");
    }

    private static void assertErro(HttpResponse<JsonNode> r, int status, String trecho) {
        assertEquals(status, r.getStatus().getCode(), "status HTTP; corpo=" + r.body());
        assertNotNull(r.body(), "erro sempre tem corpo JSON");
        assertTrue(r.body().hasNonNull("erro"), "erro sempre no formato {\"erro\":\"...\"}: " + r.body());
        if (trecho != null) {
            assertTrue(r.body().get("erro").asText().toLowerCase().contains(trecho.toLowerCase()),
                    "mensagem de erro deveria conter '" + trecho + "': " + r.body().get("erro").asText());
        }
    }

    // ------------------------------------------------------------------ saude e resumo

    @Test
    @DisplayName("GET /saude => 200 {status: ok}")
    void saudeRespondeOk() {
        HttpResponse<JsonNode> r = get("/saude");
        assertEquals(200, r.getStatus().getCode());
        assertEquals("ok", r.body().get("status").asText());
    }

    @Test
    @DisplayName("GET /resumo => contadores de torneios, jogadores e rodadas geradas")
    void resumoRetornaContadores() {
        long t1 = criarTorneio("Resumo A", 2);
        adicionarJogadores(t1, "Ana", "Beto", "Caio"); // 3 jogadores
        postSemCorpo("/torneios/" + t1 + "/rodadas");
        long t2 = criarTorneio("Resumo B", 1);
        adicionarJogadores(t2, "Duda", "Edu"); // 2 jogadores

        HttpResponse<JsonNode> r = get("/resumo");
        assertEquals(200, r.getStatus().getCode());
        JsonNode corpo = r.body();
        assertTrue(corpo.get("torneios").isIntegralNumber());
        assertTrue(corpo.get("jogadores").isIntegralNumber());
        assertTrue(corpo.get("rodadasGeradas").isIntegralNumber());
        assertTrue(corpo.get("torneios").asInt() >= 2);
        assertTrue(corpo.get("jogadores").asInt() >= 5);
        assertTrue(corpo.get("rodadasGeradas").asInt() >= 1);
    }

    // ------------------------------------------------------------------ torneios

    @Test
    @DisplayName("POST /torneios => 201 com id, status inscricoes e rodadasPrevistas")
    void criarTorneioRetorna201() {
        HttpResponse<JsonNode> r = postJson("/torneios", "{\"nome\":\"Aberto do Clube\",\"rodadasPrevistas\":4}");
        assertEquals(201, r.getStatus().getCode());
        JsonNode corpo = r.body();
        assertTrue(corpo.get("id").asLong() > 0);
        assertEquals("Aberto do Clube", corpo.get("nome").asText());
        assertEquals(4, corpo.get("rodadasPrevistas").asInt());
        assertEquals("inscricoes", corpo.get("status").asText());
        assertTrue(corpo.get("jogadores").isArray());
        assertEquals(0, corpo.get("jogadores").size());
    }

    @Test
    @DisplayName("POST /torneios valida nome e rodadasPrevistas (1..15) com 400")
    void criarTorneioValidaEntrada() {
        assertErro(postJson("/torneios", "{\"nome\":\"   \",\"rodadasPrevistas\":3}"), 400, "nome");
        assertErro(postJson("/torneios", "{\"rodadasPrevistas\":3}"), 400, "nome");
        assertErro(postJson("/torneios", "{\"nome\":\"Sem Rodadas\"}"), 400, "rodadasPrevistas");
        assertErro(postJson("/torneios", "{\"nome\":\"Zero\",\"rodadasPrevistas\":0}"), 400, "entre 1 e 15");
        assertErro(postJson("/torneios", "{\"nome\":\"Dezesseis\",\"rodadasPrevistas\":16}"), 400, "entre 1 e 15");
        assertErro(postJson("/torneios", "{\"nome\":\"Texto\",\"rodadasPrevistas\":\"tres\"}"), 400, "inteiro");
        assertErro(postJson("/torneios", "[]"), 400, "objeto");
    }

    @Test
    @DisplayName("JSON malformado responde 400 no contrato {\"erro\":\"...\"}")
    void corpoMalformadoRetorna400() {
        assertErro(postJson("/torneios", "{\"nome\": \"sem fechar\""), 400, null);
        assertErro(postSemCorpo("/torneios"), 400, "obrigatorio");
    }

    // ------------------------------------------------------------------ jogadores

    @Test
    @DisplayName("POST /torneios/{id}/jogadores => 201 com a lista criada e ids proprios")
    void adicionarJogadoresRetorna201() {
        long id = criarTorneio("Inscricoes", 3);
        JsonNode corpo = adicionarJogadores(id, "Ana", "Beto", "Caio", "Duda");

        assertEquals(4, corpo.get("quantidade").asInt());
        assertEquals(4, corpo.get("jogadores").size());
        JsonNode ana = corpo.get("jogadores").get(0);
        assertEquals("Ana", ana.get("nome").asText());
        assertEquals(2000, ana.get("rating").asInt());
        assertEquals(id, ana.get("torneioId").asLong());
        assertEquals(0.0, ana.get("pontos").asDouble());
        assertEquals(0, ana.get("coresBrancas").asInt());
        assertEquals(0, ana.get("coresPretas").asInt());
        // ids distintos e crescentes
        long anterior = 0;
        for (JsonNode j : corpo.get("jogadores")) {
            assertTrue(j.get("id").asLong() > anterior);
            anterior = j.get("id").asLong();
        }
    }

    @Test
    @DisplayName("nome repetido no mesmo torneio (inclusive mudando maiusculas) => 409")
    void nomeDuplicadoRetorna409() {
        long id = criarTorneio("Duplicados", 2);
        adicionarJogadores(id, "Ana");

        assertErro(postJson("/torneios/" + id + "/jogadores", "[{\"nome\":\"ana\",\"rating\":1500}]"),
                409, "ja existe");
        assertErro(postJson("/torneios/" + id + "/jogadores", "[{\"nome\":\"Beto\"},{\"nome\":\"Beto\"}]"),
                409, "repetido");

        // o mesmo nome em outro torneio e permitido
        long outro = criarTorneio("Outro Torneio", 2);
        adicionarJogadores(outro, "Ana");
    }

    @Test
    @DisplayName("entrada invalida de jogadores => 400 (lista vazia, sem nome, rating fora de faixa)")
    void jogadoresEntradaInvalida() {
        long id = criarTorneio("Entrada invalida", 2);
        assertErro(postJson("/torneios/" + id + "/jogadores", "[]"), 400, "ao menos um");
        assertErro(postJson("/torneios/" + id + "/jogadores", "[{\"rating\":1500}]"), 400, "nome");
        assertErro(postJson("/torneios/" + id + "/jogadores", "[{\"nome\":\"Ana\",\"rating\":\"alto\"}]"), 400, "inteiro");
        assertErro(postJson("/torneios/" + id + "/jogadores", "[{\"nome\":\"Ana\",\"rating\":-5}]"), 400, "rating");
        assertErro(postJson("/torneios/" + id + "/jogadores", "[{\"nome\":\"Ana\",\"rating\":9999}]"), 400, "rating");
        assertErro(postJson("/torneios/" + id + "/jogadores", "{\"outraChave\":[]}"), 400, "jogadores");
    }

    @Test
    @DisplayName("tambem aceita {\"jogadores\":[...]} e rating omitido vira 0")
    void aceitaObjetoComListaERatingOpcional() {
        long id = criarTorneio("Formato objeto", 1);
        HttpResponse<JsonNode> r = postJson("/torneios/" + id + "/jogadores",
                "{\"jogadores\":[{\"nome\":\"SemRating\"},{\"nome\":\"ComRating\",\"rating\":1800}]}");
        assertEquals(201, r.getStatus().getCode(), "corpo: " + r.body());
        assertEquals(2, r.body().get("quantidade").asInt());
        assertEquals(0, r.body().get("jogadores").get(0).get("rating").asInt());
        assertEquals(1800, r.body().get("jogadores").get(1).get("rating").asInt());
    }

    // ------------------------------------------------------------------ fluxo completo

    @Test
    @DisplayName("fluxo completo: criar => inscrever => 2 rodadas => resultados => classificar => encerrar")
    void fluxoCompletoDoTorneio() {
        long id = criarTorneio("Fluxo Completo", 2);
        adicionarJogadores(id, "Ana", "Beto", "Caio", "Duda");

        // rodada 1
        HttpResponse<JsonNode> r1 = postSemCorpo("/torneios/" + id + "/rodadas");
        assertEquals(201, r1.getStatus().getCode(), "gerar rodada 1: " + r1.body());
        assertEquals(1, r1.body().get("numero").asInt());
        JsonNode mesasR1 = r1.body().get("mesas");
        assertEquals(2, mesasR1.size());
        for (JsonNode m : mesasR1) {
            assertTrue(m.get("brancasId").asLong() > 0);
            assertTrue(m.get("pretasId").asLong() > 0);
            assertTrue(m.get("resultado").isNull());
        }

        // resultado invalido => 400; mesa 1 brancas => 200; duplicado => 409
        assertErro(registrarResultado(id, 1, 1, "vitoria"), 400, "invalido");
        HttpResponse<JsonNode> ok1 = registrarResultado(id, 1, 1, "brancas");
        assertEquals(200, ok1.getStatus().getCode(), "resultado mesa 1: " + ok1.body());
        assertEquals("brancas", ok1.body().get("resultado").asText());
        assertEquals(1.0, ok1.body().get("brancas").get("pontos").asDouble());
        assertEquals(0.0, ok1.body().get("pretas").get("pontos").asDouble());
        assertEquals(1, ok1.body().get("brancas").get("coresBrancas").asInt());
        assertEquals(1, ok1.body().get("pretas").get("coresPretas").asInt());
        assertErro(registrarResultado(id, 1, 1, "empate"), 409, "ja foi registrado");

        // rodada incompleta bloqueia a proxima e novas inscricoes
        assertErro(postSemCorpo("/torneios/" + id + "/rodadas"), 409, "sem resultado");
        assertErro(postJson("/torneios/" + id + "/jogadores", "[{\"nome\":\"Tarde\"}]"), 409, "inscricoes");
        assertErro(postSemCorpo("/torneios/" + id + "/encerrar"), 409, "faltam rodadas");

        // completa a rodada 1 com empate na mesa 2
        assertEquals(200, registrarResultado(id, 1, 2, "empate").getStatus().getCode());

        // rodada 2
        HttpResponse<JsonNode> r2 = postSemCorpo("/torneios/" + id + "/rodadas");
        assertEquals(201, r2.getStatus().getCode(), "gerar rodada 2: " + r2.body());
        assertEquals(2, r2.body().get("numero").asInt());
        assertEquals(2, r2.body().get("mesas").size());

        // encerrar com rodada 2 incompleta => 409
        assertErro(postSemCorpo("/torneios/" + id + "/encerrar"), 409, "sem resultado");

        assertEquals(200, registrarResultado(id, 2, 1, "brancas").getStatus().getCode());
        assertEquals(200, registrarResultado(id, 2, 2, "pretas").getStatus().getCode());
        assertErro(postSemCorpo("/torneios/" + id + "/rodadas"), 409, "previstas");

        // encerrar => 200
        HttpResponse<JsonNode> encerrado = postSemCorpo("/torneios/" + id + "/encerrar");
        assertEquals(200, encerrado.getStatus().getCode(), "encerrar: " + encerrado.body());
        assertEquals("encerrado", encerrado.body().get("status").asText());
        assertEquals(2, encerrado.body().get("rodadasJogadas").asInt());

        // depois de encerrado nada mais muda
        assertErro(postSemCorpo("/torneios/" + id + "/rodadas"), 409, "encerrado");
        assertErro(registrarResultado(id, 2, 1, "empate"), 409, "encerrado");
        assertErro(postSemCorpo("/torneios/" + id + "/encerrar"), 409, "encerrado");

        // classificacao: 4 jogadores, todas as colunas de desempate, 4 pontos distribuidos
        HttpResponse<JsonNode> classif = get("/torneios/" + id + "/classificacao");
        assertEquals(200, classif.getStatus().getCode());
        assertEquals("encerrado", classif.body().get("status").asText());
        JsonNode linhas = classif.body().get("classificacao");
        assertEquals(4, linhas.size());
        double somaPontos = 0;
        for (int i = 0; i < linhas.size(); i++) {
            JsonNode l = linhas.get(i);
            assertEquals(i + 1, l.get("posicao").asInt());
            assertTrue(l.has("id") && l.has("nome") && l.has("rating"));
            assertTrue(l.has("pontos") && l.has("buchholz") && l.has("sonnebornBerger") && l.has("vitorias"));
            assertTrue(l.has("coresBrancas") && l.has("coresPretas"));
            somaPontos += l.get("pontos").asDouble();
            if (i > 0) {
                assertTrue(linhas.get(i - 1).get("pontos").asDouble() >= l.get("pontos").asDouble(),
                        "classificacao ordenada por pontos desc");
            }
        }
        assertEquals(4.0, somaPontos, 1e-9, "4 partidas com resultado = 4 pontos distribuidos");

        // rodadas listadas
        HttpResponse<JsonNode> rodadas = get("/torneios/" + id + "/rodadas");
        assertEquals(200, rodadas.getStatus().getCode());
        assertEquals(2, rodadas.body().get("totalRodadas").asInt());
        assertEquals(2, rodadas.body().get("rodadas").size());
        assertEquals("brancas", rodadas.body().get("rodadas").get(0).get("mesas").get(0).get("resultado").asText());
        assertEquals("pretas", rodadas.body().get("rodadas").get(1).get("mesas").get(1).get("resultado").asText());
    }

    @Test
    @DisplayName("com numero impar de jogadores a rodada sai com bye e ele recusa resultado (409)")
    void rodadaComByeRecusaResultado() {
        long id = criarTorneio("Impar", 3);
        JsonNode criados = adicionarJogadores(id, "Ana", "Beto", "Caio");
        long idCaio = criados.get("jogadores").get(2).get("id").asLong(); // rating mais baixo dos tres

        HttpResponse<JsonNode> r1 = postSemCorpo("/torneios/" + id + "/rodadas");
        assertEquals(201, r1.getStatus().getCode(), "gerar rodada: " + r1.body());
        JsonNode mesas = r1.body().get("mesas");
        assertEquals(2, mesas.size());

        int mesaBye = -1;
        int mesasDeBye = 0;
        for (JsonNode m : mesas) {
            if (m.get("pretasId").isNull()) {
                mesaBye = m.get("mesa").asInt();
                mesasDeBye++;
                assertEquals(idCaio, m.get("brancasId").asLong(),
                        "bye deve ir para o jogador de menor rating (Caio)");
                assertTrue(m.get("resultado").isNull());
            }
        }
        assertEquals(1, mesasDeBye, "exatamente uma mesa de bye: " + r1.body());
        assertTrue(mesaBye > 0);

        assertErro(registrarResultado(id, 1, mesaBye, "brancas"), 409, "bye");

        // a rodada so fecha com a outra mesa jogada
        int mesaJogada = (mesaBye == 1) ? 2 : 1;
        assertEquals(200, registrarResultado(id, 1, mesaJogada, "empate").getStatus().getCode());
        assertEquals(201, postSemCorpo("/torneios/" + id + "/rodadas").getStatus().getCode());
    }

    @Test
    @DisplayName("encerrar exige todas as rodadas previstas jogadas")
    void encerrarExigeRodadasCompletas() {
        long id = criarTorneio("Encerrar cedo", 2);
        adicionarJogadores(id, "Ana", "Beto", "Caio", "Duda");

        assertErro(postSemCorpo("/torneios/" + id + "/encerrar"), 409, "faltam rodadas");
        assertEquals(201, postSemCorpo("/torneios/" + id + "/rodadas").getStatus().getCode());
        assertEquals(200, registrarResultado(id, 1, 1, "brancas").getStatus().getCode());
        assertEquals(200, registrarResultado(id, 1, 2, "brancas").getStatus().getCode());
        // rodada 1 completa, mas falta a rodada 2
        assertErro(postSemCorpo("/torneios/" + id + "/encerrar"), 409, "faltam rodadas");
    }

    @Test
    @DisplayName("torneio inexistente => 404 em todos os endpoints")
    void torneioInexistenteRetorna404() {
        long inexistente = 987654321L;
        assertErro(postJson("/torneios/" + inexistente + "/jogadores", "[{\"nome\":\"X\"}]"), 404, "nao encontrado");
        assertErro(postSemCorpo("/torneios/" + inexistente + "/rodadas"), 404, "nao encontrado");
        assertErro(registrarResultado(inexistente, 1, 1, "brancas"), 404, "nao encontrado");
        assertErro(get("/torneios/" + inexistente + "/rodadas"), 404, "nao encontrado");
        assertErro(get("/torneios/" + inexistente + "/classificacao"), 404, "nao encontrado");
        assertErro(postSemCorpo("/torneios/" + inexistente + "/encerrar"), 404, "nao encontrado");
    }

    @Test
    @DisplayName("resultado em rodada/mesa que nao existe => 404; campos faltando => 400")
    void resultadoComCoordenadasInvalidas() {
        long id = criarTorneio("Coordenadas", 1);
        adicionarJogadores(id, "Ana", "Beto");
        assertEquals(201, postSemCorpo("/torneios/" + id + "/rodadas").getStatus().getCode());

        assertErro(registrarResultado(id, 7, 1, "brancas"), 404, "rodada");
        assertErro(registrarResultado(id, 1, 7, "brancas"), 404, "mesa");
        assertErro(postJson("/torneios/" + id + "/resultados", "{\"rodada\":1,\"mesa\":1}"), 400, "invalido");
        assertErro(postJson("/torneios/" + id + "/resultados", "{\"mesa\":1,\"resultado\":\"empate\"}"), 400, "obrigatorios");
        assertErro(postJson("/torneios/" + id + "/resultados", "{\"rodada\":\"um\",\"mesa\":1,\"resultado\":\"empate\"}"),
                400, "inteiro");
        assertTrue(ARQUIVO_DADOS.toFile().length() > 0, "arquivo JSON deve ter conteudo gravado");
    }
}
