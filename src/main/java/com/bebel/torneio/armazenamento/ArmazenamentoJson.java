package com.bebel.torneio.armazenamento;

import com.bebel.torneio.dominio.Jogador;
import com.bebel.torneio.dominio.Torneio;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micronaut.context.annotation.Value;
import jakarta.inject.Singleton;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Persistencia em um unico arquivo JSON (env {@code DADOS_JSON}, padrao {@code dados.json}).
 *
 * <p>Toda mutacao passa por {@link #mutar(Function)}: leitura/escrita sob o mesmo lock e gravacao
 * a cada mudanca (arquivo temporario + move atomico). Os contadores de id vivem no proprio JSON,
 * por isso ids nunca sao reutilizados, mesmo apos reiniciar a aplicacao.</p>
 */
@Singleton
public class ArmazenamentoJson {

    private static final Logger LOG = LoggerFactory.getLogger(ArmazenamentoJson.class);

    /** Raiz do JSON persistido. */
    public static class Estado {
        public List<Torneio> torneios = new ArrayList<>();
        public long proximoIdTorneio = 1;
        public long proximoIdJogador = 1;

        public long totalJogadores() {
            long total = 0;
            for (Torneio t : torneios) {
                total += t.jogadores.size();
            }
            return total;
        }

        public long totalRodadas() {
            long total = 0;
            for (Torneio t : torneios) {
                total += t.rodadas.size();
            }
            return total;
        }
    }

    private final Path arquivo;
    private final ObjectMapper mapper;
    private final Object trava = new Object();
    private Estado estado;

    public ArmazenamentoJson(@Value("${DADOS_JSON:dados.json}") String caminho, ObjectMapper mapper) {
        this.arquivo = Path.of(caminho).toAbsolutePath();
        this.mapper = mapper;
        LOG.info("Persistencia JSON em {}", this.arquivo);
    }

    /** Leitura consistente (sem gravar). */
    public <T> T ler(Function<Estado, T> operacao) {
        synchronized (trava) {
            return operacao.apply(estadoCarregado());
        }
    }

    /** Mutacao consistente + gravacao em disco antes de liberar o lock. */
    public <T> T mutar(Function<Estado, T> operacao) {
        synchronized (trava) {
            T resultado = operacao.apply(estadoCarregado());
            gravar();
            return resultado;
        }
    }

    public Path arquivo() {
        return arquivo;
    }

    private Estado estadoCarregado() {
        if (estado == null) {
            estado = carregarDoDisco();
        }
        return estado;
    }

    private Estado carregarDoDisco() {
        if (!Files.exists(arquivo)) {
            return new Estado();
        }
        try {
            Estado lido = mapper.readValue(arquivo.toFile(), Estado.class);
            if (lido.torneios == null) {
                lido.torneios = new ArrayList<>();
            }
            // protecao: contadores nunca podem ficar atras dos ids ja persistidos
            for (Torneio t : lido.torneios) {
                lido.proximoIdTorneio = Math.max(lido.proximoIdTorneio, t.id + 1);
                for (Jogador j : t.jogadores) {
                    lido.proximoIdJogador = Math.max(lido.proximoIdJogador, j.id + 1);
                }
            }
            return lido;
        } catch (IOException e) {
            throw new IllegalStateException("falha ao ler " + arquivo + ": " + e.getMessage(), e);
        }
    }

    private void gravar() {
        try {
            Path pai = arquivo.getParent();
            if (pai != null) {
                Files.createDirectories(pai);
            }
            Path temporario = arquivo.resolveSibling(arquivo.getFileName() + ".tmp");
            mapper.writerWithDefaultPrettyPrinter().writeValue(temporario.toFile(), estado);
            try {
                Files.move(temporario, arquivo, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException atomicMoveIndisponivel) {
                Files.move(temporario, arquivo, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new IllegalStateException("falha ao gravar " + arquivo + ": " + e.getMessage(), e);
        }
    }
}
