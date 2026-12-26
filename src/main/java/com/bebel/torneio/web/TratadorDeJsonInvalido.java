package com.bebel.torneio.web;

import com.fasterxml.jackson.core.JacksonException;
import io.micronaut.context.annotation.Replaces;
import io.micronaut.http.HttpRequest;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.server.exceptions.ExceptionHandler;
import io.micronaut.http.server.exceptions.JacksonExceptionHandler;
import jakarta.inject.Singleton;

import java.util.Map;

/**
 * Substitui o handler padrao do Micronaut para erro de JSON (que respondia 400 com
 * {"message":"Invalid JSON","_embedded":{...}}): aqui JSON malformado tambem sai no
 * contrato unico {"erro":"..."}.
 */
@Singleton
@Replaces(JacksonExceptionHandler.class)
public class TratadorDeJsonInvalido implements ExceptionHandler<JacksonException, HttpResponse<?>> {

    @Override
    public HttpResponse<?> handle(HttpRequest request, JacksonException erro) {
        return HttpResponse.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("erro", "corpo JSON invalido"));
    }
}
