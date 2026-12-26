package com.bebel.torneio.armazenamento;

import com.bebel.torneio.dominio.Jogador;
import com.bebel.torneio.dominio.Mesa;
import com.bebel.torneio.dominio.Torneio;
import com.bebel.torneio.servico.NovoJogador;
import com.bebel.torneio.servico.TorneioServico;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Persistencia em JSON: gravacao a cada mutacao, recarga e ids que nunca sao reutilizados. */
class ArmazenamentoJsonTest {

    private static Path arquivoNovo() {
        return Path.of("target", "dados-teste", "persistencia-" + UUID.randomUUID() + ".json");
    }

    @Test
    @DisplayName("estado sobrevive a recarga do arquivo e os contadores de id continuam de onde pararam")
    void dadosSobrevivemAoReloadEIdsNaoSaoReutilizados() throws Exception {
        Path arquivo = arquivoNovo();
        assertFalse(Files.exists(arquivo));

        ArmazenamentoJson primeira = new ArmazenamentoJson(arquivo.toString(), new ObjectMapper());
        TorneioServico servico1 = new TorneioServico(primeira);

        Torneio t1 = servico1.criarTorneio("Aberto do Clube", 2);
        assertEquals(1L, t1.id);
        List<Jogador> criados = servico1.adicionarJogadores(1L, List.of(
                new NovoJogador("Ana", 2000), new NovoJogador("Beto", 1900), new NovoJogador("Caio", 1800)));
        assertEquals(List.of(1L, 2L, 3L), criados.stream().map(j -> j.id).toList());
        servico1.gerarRodada(1L);

        assertTrue(Files.exists(arquivo), "arquivo JSON deve ser gravado a cada mutacao");
        assertTrue(Files.size(arquivo) > 0);

        // "reinicia a aplicacao": nova instancia lendo o mesmo arquivo
        ArmazenamentoJson segunda = new ArmazenamentoJson(arquivo.toString(), new ObjectMapper());
        TorneioServico servico2 = new TorneioServico(segunda);

        Torneio lido = servico2.buscarTorneio(1L);
        assertEquals("Aberto do Clube", lido.nome);
        assertEquals(2, lido.rodadasPrevistas);
        assertEquals(Torneio.EM_ANDAMENTO, lido.status);
        assertEquals(3, lido.jogadores.size());
        assertEquals(1, lido.rodadas.size());
        assertEquals("Ana", lido.jogadores.get(0).nome);
        assertEquals(2000, lido.jogadores.get(0).rating);

        // ids nunca reutilizados depois do reload
        Torneio t2 = servico2.criarTorneio("Blitz", 1);
        assertEquals(2L, t2.id);
        List<Jogador> novos = servico2.adicionarJogadores(2L, List.of(new NovoJogador("Duda", 1700)));
        assertEquals(4L, novos.get(0).id, "id de jogador continua de onde parou, nao volta ao 1");
    }

    @Test
    @DisplayName("bye, pontos e cores persistem no JSON")
    void byeEPontosPersistidos() {
        Path arquivo = arquivoNovo();
        TorneioServico servico1 = new TorneioServico(new ArmazenamentoJson(arquivo.toString(), new ObjectMapper()));
        servico1.criarTorneio("Impar", 3);
        servico1.adicionarJogadores(1L, List.of(
                new NovoJogador("Ana", 2000), new NovoJogador("Beto", 1900), new NovoJogador("Caio", 1600)));
        servico1.gerarRodada(1L);

        Torneio lido = new TorneioServico(new ArmazenamentoJson(arquivo.toString(), new ObjectMapper())).buscarTorneio(1L);
        Jogador caio = lido.jogador(3L);
        assertEquals(1.0, caio.pontos, "bye vale 1 ponto e precisa sobreviver ao reload");
        assertTrue(caio.teveBye, "controle de quem ja teve bye precisa sobreviver ao reload");

        Mesa bye = lido.rodada(1).mesas.stream().filter(Mesa::ehBye).findFirst().orElseThrow();
        assertEquals(3L, bye.brancasId);
        assertNull(bye.pretasId);
        assertNull(bye.resultado);
    }

    @Test
    @DisplayName("arquivo inexistente comeca vazio e o primeiro torneio recebe id 1")
    void arquivoInexistenteComecaVazio() {
        Path arquivo = arquivoNovo();
        ArmazenamentoJson armazenamento = new ArmazenamentoJson(arquivo.toString(), new ObjectMapper());
        assertEquals(0, armazenamento.ler(e -> e.torneios.size()).intValue());
        assertFalse(Files.exists(arquivo), "leitura nao cria arquivo");
    }
}
