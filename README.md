# micronaut-torneio-m1000

API REST de torneio de xadrez pelo **sistema suíço**, feita em **Java 17+ com Micronaut 4 e Maven**. O projeto cobre inscrição de jogadores, geração de rodadas com emparceiramento sem repetição de confrontos, registro de resultados, classificação com critérios de desempate e persistência em um único arquivo JSON.

## Tecnologias

- Java 17+ (testado neste ambiente com JDK 26)
- Micronaut 4.10.x (`micronaut-http-server-netty`, `micronaut-jackson-databind`)
- Maven 3.9+
- JUnit 5 + `micronaut-test-junit5` + `micronaut-http-client`
- Persistência local em JSON, sem banco de dados

## Como rodar

Pré-requisitos: JDK 17 ou superior e Maven 3.9 ou superior.

```bash
# rodar os testes
mvn test

# gerar o JAR executável (fat JAR com maven-shade-plugin)
mvn package

# subir a API na porta 8080
java -jar target/micronaut-torneio-m1000-1.0.0.jar
```

Configuração em `src/main/resources/application.properties`:

- `micronaut.server.port=8080` (sobrescreva com `MICRONAUT_SERVER_PORT` se precisar)
- `jackson.serialization-inclusion=ALWAYS` — mantém no JSON campos nulos e listas vazias que fazem parte do contrato da API
- `DADOS_JSON` (variável de ambiente, opcional) — caminho do arquivo de persistência; padrão `dados.json` no diretório de execução

Exemplo:

```bash
DADOS_JSON=./dados-torneio.json java -jar target/micronaut-torneio-m1000-1.0.0.jar
```

No PowerShell:

```powershell
$env:DADOS_JSON = ".\dados-torneio.json"
java -jar target/micronaut-torneio-m1000-1.0.0.jar
```

## Endpoints

Base: `http://localhost:8080`. Todos os erros de regra seguem o formato `{"erro":"mensagem"}` com status HTTP 400 (dado inválido), 404 (não encontrado) ou 409 (conflito de estado). JSON malformado também retorna 400 com `{"erro":"corpo JSON invalido"}`.

| Método | Rota | Corpo | Resposta |
|---|---|---|---|
| GET | `/saude` | — | `{"status":"ok"}` |
| GET | `/resumo` | — | totais de torneios, jogadores e rodadas geradas |
| POST | `/torneios` | `{"nome":"...","rodadasPrevistas":3}` | 201 com o torneio criado |
| POST | `/torneios/{id}/jogadores` | `[{"nome":"...","rating":1800}]` ou `{"jogadores":[...]}` | 201 com `{"quantidade":n,"jogadores":[...]}` |
| POST | `/torneios/{id}/rodadas` | — | 201 com a rodada gerada |
| POST | `/torneios/{id}/resultados` | `{"rodada":1,"mesa":1,"resultado":"brancas"}` | resultado aplicado e jogadores atualizados |
| GET | `/torneios/{id}/rodadas` | — | `{"torneioId", "rodadasPrevistas", "totalRodadas", "rodadas"}` |
| GET | `/torneios/{id}/classificacao` | — | `{"torneioId", "status", "classificacao"}` |
| POST | `/torneios/{id}/encerrar` | — | `{"id", "nome", "status", "rodadasJogadas"}` |

Detalhes de entrada:

- `torneios`: `nome` obrigatório (até 100 caracteres); `rodadasPrevistas` obrigatório, inteiro de 1 a 15.
- `jogadores`: lista não vazia; `nome` obrigatório (até 80 caracteres, único sem diferenciar maiúsculas/minúsculas no torneio e na requisição); `rating` opcional, inteiro de 0 a 4000 (padrão 0). Só é aceito enquanto o torneio está em `inscricoes`.
- `resultados`: `rodada` e `mesa` obrigatórios; `resultado` deve ser `"brancas"`, `"pretas"` ou `"empate"`. Bye não aceita resultado e um resultado já registrado não pode ser sobrescrito.

Exemplo rápido com `curl`:

```bash
curl -X POST http://localhost:8080/torneios \
  -H "Content-Type: application/json" \
  -d '{"nome":"Copa Interna","rodadasPrevistas":3}'

curl -X POST http://localhost:8080/torneios/1/jogadores \
  -H "Content-Type: application/json" \
  -d '[{"nome":"Ana","rating":1900},{"nome":"Bruno","rating":1800},{"nome":"Carla","rating":1750}]'

curl -X POST http://localhost:8080/torneios/1/rodadas
curl -X POST http://localhost:8080/torneios/1/resultados \
  -H "Content-Type: application/json" \
  -d '{"rodada":1,"mesa":1,"resultado":"brancas"}'
curl http://localhost:8080/torneios/1/classificacao
```

## Regras implementadas

- **Estado do torneio:** `inscricoes` → `emAndamento` (ao gerar a primeira rodada) → `encerrado` (somente após todas as rodadas previstas e sem mesas pendentes).
- **Emparceiramento suíço:** jogadores ordenados por pontos (desc), rating (desc) e id (asc); backtracking escolhe pares sem repetir confrontos já ocorridos.
- **Bye:** com número ímpar de jogadores, o jogador de menor pontuação que ainda não teve bye recebe 1 ponto na hora da geração da rodada, sem cor e sem mesa de resultado (`pretasId = null`). Cada jogador recebe no máximo um bye; se todos já tiveram, o último colocado recebe novamente.
- **Cores:** busca evitar três cores seguidas e equilibrar brancas/pretas; em empate, quem tem menos brancas joga de brancas, depois quem jogou menos partidas, depois o melhor ranqueado.
- **Resultados:** vitória das brancas ou das pretas vale 1 ponto; empate vale 0,5 para cada.
- **Classificação:** pontos (desc), Buchholz (desc, soma dos pontos atuais dos adversários; bye não entra), Sonneborn-Berger (desc, pontos dos adversários vencidos + metade dos empatados), vitórias (desc; bye não conta como vitória), rating (desc) e nome (asc).
- **Persistência:** cada alteração grava o estado em JSON (arquivo temporário + move atômico, com fallback sem `ATOMIC_MOVE`). Os contadores de id ficam no próprio JSON e ids nunca são reutilizados após reiniciar.

## Estrutura

```text
src/main/java/com/bebel/torneio/
  Application.java              # entrada Micronaut
  dominio/                      # regras puras: Torneio, Jogador, Rodada, Mesa, RegrasSuico, Classificacao, ErroRegra
  servico/                      # TorneioServico (orquestração) e DTOs NovoJogador/ResultadoAplicado
  armazenamento/                # ArmazenamentoJson (persistência local com lock e escrita atômica)
  web/                          # TorneioController e handlers JSON: {"erro":"..."}
src/main/resources/
  application.properties        # porta, nome da aplicação e inclusão ALWAYS do Jackson
src/test/java/com/bebel/torneio/
  armazenamento/ArmazenamentoJsonTest.java   # 3 testes
  dominio/ClassificacaoTest.java             # 7 testes
  dominio/RegrasSuicoTest.java               # 18 testes
  web/TorneioApiTest.java                    # 14 testes de integração HTTP
```

## Testes

```bash
mvn test
```

Resultado verificado neste ambiente: **42 testes, 0 falhas, 0 erros** (`ArmazenamentoJsonTest` 3, `ClassificacaoTest` 7, `RegrasSuicoTest` 18, `TorneioApiTest` 14). Os testes de API sobem o Micronaut em porta aleatória e gravam em `target/dados-teste/`.

## Problemas e soluções

- **JDK 26 (class file 70) e Micronaut 4.10.x:** o `pom.xml` usa `micronaut-platform` 4.10.26 e fixa o annotation processor `micronaut-inject-java` em 4.10.38, versão da linha 4.x que reconhece o class file 70 do JDK 26.
- **`application.yml` ignorado:** o projeto não incluía parser YAML no classpath, então as configurações do YAML não eram carregadas (inclusive `serialization-inclusion`). A configuração foi convertida para `application.properties`, sem adicionar dependência desnecessária.
- **JSON inválido fora do contrato:** no Micronaut 4 o codec JSON converte erros de leitura em `JsonSyntaxException` antes do handler do Jackson. Foram adicionados handlers que substituem `JsonExceptionHandler` e `JacksonExceptionHandler`, mantendo o erro no formato único `{"erro":"..."}`.
