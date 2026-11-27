package mx.hotelcolibri.api.controllers;

import java.math.BigDecimal;
import java.util.List;

import mx.hotelcolibri.api.clients.DivisasSoapClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/divisas")
public class DivisasController {

    private final DivisasSoapClient divisasSoapClient;

    public DivisasController(DivisasSoapClient divisasSoapClient) {
        this.divisasSoapClient = divisasSoapClient;
    }

    @GetMapping
    public List<String> listarMonedas() {
        return divisasSoapClient.listarMonedas();
    }

    @GetMapping("/convertir")
    public ConversionResponse convertir(
            @RequestParam BigDecimal monto,
            @RequestParam String origen,
            @RequestParam String destino) {
        BigDecimal montoConvertido = divisasSoapClient.convertir(monto, origen, destino);
        return new ConversionResponse(monto, origen, destino, montoConvertido);
    }

    public record ConversionResponse(
            BigDecimal montoOriginal,
            String monedaOrigen,
            String monedaDestino,
            BigDecimal montoConvertido) {
    }
}
