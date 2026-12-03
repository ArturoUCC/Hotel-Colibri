package mx.hotelcolibri.api.clients;

import java.math.BigDecimal;
import java.util.List;

import jakarta.xml.bind.JAXBElement;
import mx.hotelcolibri.api.wsdl.divisas.Convertir;
import mx.hotelcolibri.api.wsdl.divisas.ConvertirResponse;
import mx.hotelcolibri.api.wsdl.divisas.ListarMonedas;
import mx.hotelcolibri.api.wsdl.divisas.ListarMonedasResponse;
import mx.hotelcolibri.api.wsdl.divisas.ObjectFactory;
import mx.hotelcolibri.api.wsdl.divisas.ObtenerTipoCambio;
import mx.hotelcolibri.api.wsdl.divisas.ObtenerTipoCambioResponse;
import mx.hotelcolibri.api.wsdl.divisas.StringArray;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.ws.client.core.WebServiceTemplate;
import org.springframework.ws.soap.client.core.SoapActionCallback;

@Component
public class DivisasSoapClient {

    private final WebServiceTemplate template;
    private final ObjectFactory factory = new ObjectFactory();

    public DivisasSoapClient(@Qualifier("divisasWebServiceTemplate") WebServiceTemplate divisasWebServiceTemplate) {
        this.template = divisasWebServiceTemplate;
    }

    public List<String> listarMonedas() {
        ListarMonedas request = factory.createListarMonedas();
        Object rawResponse = template.marshalSendAndReceive(
                factory.createListarMonedas(request), new SoapActionCallback("listarMonedas"));
        ListarMonedasResponse response = unwrap(rawResponse, ListarMonedasResponse.class);
        JAXBElement<StringArray> result = response.getListarMonedasResult();
        if (result == null || result.getValue() == null) {
            throw new IllegalStateException("La respuesta SOAP de listarMonedas no contiene resultado");
        }
        return List.copyOf(result.getValue().getString());
    }

    public BigDecimal obtenerTipoCambio(String origen, String destino) {
        ObtenerTipoCambio request = factory.createObtenerTipoCambio();
        request.setOrigen(origen);
        request.setDestino(destino);
        Object rawResponse = template.marshalSendAndReceive(
                factory.createObtenerTipoCambio(request), new SoapActionCallback("obtenerTipoCambio"));
        ObtenerTipoCambioResponse response = unwrap(rawResponse, ObtenerTipoCambioResponse.class);
        JAXBElement<BigDecimal> result = response.getObtenerTipoCambioResult();
        if (result == null || result.getValue() == null) {
            throw new IllegalStateException("La respuesta SOAP de obtenerTipoCambio no contiene resultado");
        }
        return result.getValue();
    }

    public BigDecimal convertir(BigDecimal monto, String origen, String destino) {
        Convertir request = factory.createConvertir();
        request.setMonto(monto);
        request.setOrigen(origen);
        request.setDestino(destino);
        Object rawResponse = template.marshalSendAndReceive(
                factory.createConvertir(request), new SoapActionCallback("convertir"));
        ConvertirResponse response = unwrap(rawResponse, ConvertirResponse.class);
        JAXBElement<BigDecimal> result = response.getConvertirResult();
        if (result == null || result.getValue() == null) {
            throw new IllegalStateException("La respuesta SOAP de convertir no contiene resultado");
        }
        return result.getValue();
    }

    private static <T> T unwrap(Object rawResponse, Class<T> responseType) {
        if (rawResponse instanceof JAXBElement<?> element && responseType.isInstance(element.getValue())) {
            return responseType.cast(element.getValue());
        }
        throw new IllegalStateException("Respuesta SOAP inesperada: "
                + (rawResponse == null ? "null" : rawResponse.getClass().getName()));
    }
}
