package es.uclm.esibuy.backend.dto;

import java.util.List;

import es.uclm.esibuy.backend.model.Alerta;

public record AlertasResponse(
        List<AlertaResponse> alertas,
        long noLeidas) {

    public static AlertasResponse de(List<Alerta> alertas) {
        List<AlertaResponse> respuestas = alertas.stream().map(AlertaResponse::de).toList();
        long sinLeer = respuestas.stream().filter(alerta -> !alerta.leida()).count();
        return new AlertasResponse(respuestas, sinLeer);
    }
}
