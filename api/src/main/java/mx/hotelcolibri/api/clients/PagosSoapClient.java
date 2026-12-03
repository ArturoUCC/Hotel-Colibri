package mx.hotelcolibri.api.clients;

import java.math.BigDecimal;
import jakarta.xml.bind.JAXBElement;
import mx.hotelcolibri.api.wsdl.pagos.*;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.ws.client.core.WebServiceTemplate;
import org.springframework.ws.soap.client.core.SoapActionCallback;

@Component
public class PagosSoapClient {
    private final WebServiceTemplate template;
    private final ObjectFactory factory = new ObjectFactory();

    public PagosSoapClient(@Qualifier("pagosWebServiceTemplate") WebServiceTemplate template) {
        this.template = template;
    }

    public String autorizar(String referencia, BigDecimal monto, String moneda, String token) {
        AutorizarPago request = factory.createAutorizarPago();
        request.setReferencia(referencia); request.setMonto(monto);
        request.setMoneda(moneda); request.setTokenTarjeta(token);
        AutorizarPagoResponse response = send(factory.createAutorizarPago(request),
                "autorizarPago", AutorizarPagoResponse.class);
        return value(response.getAutorizarPagoResult());
    }

    public String consultar(String folio) {
        ConsultarPago request = factory.createConsultarPago(); request.setFolioPago(folio);
        ConsultarPagoResponse response = send(factory.createConsultarPago(request),
                "consultarPago", ConsultarPagoResponse.class);
        return value(response.getConsultarPagoResult());
    }

    public String consultarPorReferencia(String referencia) {
        ConsultarPagoPorReferencia request = factory.createConsultarPagoPorReferencia();
        request.setReferencia(referencia);
        ConsultarPagoPorReferenciaResponse response = send(factory.createConsultarPagoPorReferencia(request),
                "consultarPagoPorReferencia", ConsultarPagoPorReferenciaResponse.class);
        return value(response.getConsultarPagoPorReferenciaResult());
    }

    public boolean reembolsar(String folio) {
        ReembolsarPago request = factory.createReembolsarPago(); request.setFolioPago(folio);
        ReembolsarPagoResponse response = send(factory.createReembolsarPago(request),
                "reembolsarPago", ReembolsarPagoResponse.class);
        return value(response.getReembolsarPagoResult());
    }

    public String facturar(String folio, String rfc, String razonSocial) {
        EmitirFactura request = factory.createEmitirFactura();
        request.setFolioPago(folio); request.setRfc(rfc); request.setRazonSocial(razonSocial);
        EmitirFacturaResponse response = send(factory.createEmitirFactura(request),
                "emitirFactura", EmitirFacturaResponse.class);
        return value(response.getEmitirFacturaResult());
    }

    public String consultarFactura(String folio) {
        ConsultarFacturaPorPago request = factory.createConsultarFacturaPorPago();
        request.setFolioPago(folio);
        ConsultarFacturaPorPagoResponse response = send(factory.createConsultarFacturaPorPago(request),
                "consultarFacturaPorPago", ConsultarFacturaPorPagoResponse.class);
        return value(response.getConsultarFacturaPorPagoResult());
    }

    private <T> T send(JAXBElement<?> request, String action, Class<T> type) {
        Object raw = template.marshalSendAndReceive(request, new SoapActionCallback(action));
        if (raw instanceof JAXBElement<?> element && type.isInstance(element.getValue())) {
            return type.cast(element.getValue());
        }
        throw new IllegalStateException("Respuesta SOAP de Pagos inesperada");
    }

    private static <T> T value(JAXBElement<T> element) {
        if (element == null || element.getValue() == null) {
            throw new IllegalStateException("Resultado SOAP de Pagos ausente");
        }
        return element.getValue();
    }
}
