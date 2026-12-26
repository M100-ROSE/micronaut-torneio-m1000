package com.bebel.torneio.web;

import io.micronaut.http.HttpRequest;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.codec.CodecException;
import io.micronaut.http.server.exceptions.ExceptionHandler;
import jakarta.inject.Singleton;

import java.util.Map;

/** JSON malformado no corpo da requisicao tambem responde no contrato {"erro":"..."} com 400. */
@Singleton
public class TratadorDeCorpoInvalido implements ExceptionHandler<CodecException, HttpResponse<?>> {

    @Override
    public HttpResponse<?> handle(HttpRequest request, CodecException erro) {
        return HttpResponse.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("erro", "corpo JSON invalido"));
    }
}
