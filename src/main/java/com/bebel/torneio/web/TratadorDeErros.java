package com.bebel.torneio.web;

import com.bebel.torneio.dominio.ErroRegra;
import io.micronaut.http.HttpRequest;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.server.exceptions.ExceptionHandler;
import jakarta.inject.Singleton;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;

/**
 * Erros de regra de negocio saem no contrato unico {"erro":"..."} com o status
 * que o proprio {@link ErroRegra} carrega (400/404/409).
 */
@Singleton
public class TratadorDeErros implements ExceptionHandler<ErroRegra, HttpResponse<?>> {

    private static final Logger LOG = LoggerFactory.getLogger(TratadorDeErros.class);

    @Override
    public HttpResponse<?> handle(HttpRequest request, ErroRegra erro) {
        LOG.debug("erro de regra {} em {} {}: {}", erro.status(), request.getMethod(), request.getPath(), erro.getMessage());
        return HttpResponse.status(HttpStatus.valueOf(erro.status()))
                .body(Map.of("erro", erro.getMessage()));
    }
}
