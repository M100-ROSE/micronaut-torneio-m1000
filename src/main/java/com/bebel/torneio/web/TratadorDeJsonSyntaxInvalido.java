package com.bebel.torneio.web;

import io.micronaut.context.annotation.Replaces;
import io.micronaut.http.HttpRequest;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.server.exceptions.ExceptionHandler;
import io.micronaut.http.server.exceptions.JsonExceptionHandler;
import io.micronaut.json.JsonSyntaxException;
import jakarta.inject.Singleton;

import java.util.Map;

/**
 * No Micronaut 4 o codec JSON converte erros de leitura em JsonSyntaxException antes de
 * chegar ao handler do Jackson. Substitui o handler padrao para manter o contrato unico
 * {"erro":"..."} tambem no caso de JSON malformado.
 */
@Singleton
@Replaces(JsonExceptionHandler.class)
public class TratadorDeJsonSyntaxInvalido implements ExceptionHandler<JsonSyntaxException, HttpResponse<?>> {

    @Override
    public HttpResponse<?> handle(HttpRequest request, JsonSyntaxException erro) {
        return HttpResponse.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("erro", "corpo JSON invalido"));
    }
}
