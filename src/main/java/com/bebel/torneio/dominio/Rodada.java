package com.bebel.torneio.dominio;

import java.util.ArrayList;
import java.util.List;

public class Rodada {

    public int numero;
    public List<Mesa> mesas = new ArrayList<>();

    public Rodada() {
    }

    public Rodada(int numero) {
        this.numero = numero;
    }

    public Mesa mesa(int numeroMesa) {
        for (Mesa m : mesas) {
            if (m.mesa == numeroMesa) {
                return m;
            }
        }
        return null;
    }
}
