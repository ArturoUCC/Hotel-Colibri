package mx.hotelcolibri.api.divisas;

import java.math.BigDecimal;
import mx.hotelcolibri.api.clients.DivisasSoapClient;
import mx.hotelcolibri.api.clients.PagosSoapClient;
import org.junit.jupiter.api.Test;
import org.springframework.oxm.jaxb.Jaxb2Marshaller;
import org.springframework.ws.client.core.WebServiceTemplate;
import org.springframework.ws.test.client.MockWebServiceServer;
import org.springframework.ws.soap.SoapMessage;
import org.springframework.xml.transform.StringSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.ws.test.client.ResponseCreators.withPayload;

class SoapJaxbClientTest {
    @Test
    void pagosSerializaPeticionYLeeFolio() throws Exception {
        WebServiceTemplate template = template("mx.hotelcolibri.api.wsdl.pagos");
        MockWebServiceServer server = MockWebServiceServer.createServer(template);
        server.expect((uri, request) -> assertEquals("\"autorizarPago\"", ((SoapMessage) request).getSoapAction()))
                .andRespond(withPayload(new StringSource(
                "<p:autorizarPagoResponse xmlns:p='http://hotelcolibri.mx/pagos'>"
                + "<p:autorizarPagoResult>PAG-000001</p:autorizarPagoResult>"
                + "</p:autorizarPagoResponse>")));
        assertEquals("PAG-000001", new PagosSoapClient(template).autorizar(
                "RES-9", new BigDecimal("5400.00"), "MXN", "tok_aprobada"));
        server.verify();
    }

    @Test
    void divisasDeserializaConversion() throws Exception {
        WebServiceTemplate template = template("mx.hotelcolibri.api.wsdl.divisas");
        MockWebServiceServer server = MockWebServiceServer.createServer(template);
        server.expect((uri, request) -> assertEquals("\"convertir\"", ((SoapMessage) request).getSoapAction()))
                .andRespond(withPayload(new StringSource(
                "<d:convertirResponse xmlns:d='http://hotelcolibri.mx/divisas'>"
                + "<d:convertirResult>300.00</d:convertirResult></d:convertirResponse>")));
        assertEquals(new BigDecimal("300.00"), new DivisasSoapClient(template).convertir(
                new BigDecimal("5400.00"), "MXN", "USD"));
        server.verify();
    }

    private WebServiceTemplate template(String contextPath) throws Exception {
        Jaxb2Marshaller marshaller = new Jaxb2Marshaller();
        marshaller.setContextPath(contextPath);
        marshaller.afterPropertiesSet();
        WebServiceTemplate template = new WebServiceTemplate(marshaller);
        template.setDefaultUri("http://localhost/unused");
        return template;
    }
}
