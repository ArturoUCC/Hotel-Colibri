package mx.hotelcolibri.api.errors;

import javax.xml.namespace.QName;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.ws.soap.client.SoapFaultClientException;
import org.springframework.ws.client.WebServiceClientException;

@RestControllerAdvice
public class SoapFaultExceptionHandler {

    @ExceptionHandler(WebServiceClientException.class)
    public ProblemDetail handleSoapUnavailable() {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.SERVICE_UNAVAILABLE);
        problem.setTitle("Servicio SOAP no disponible");
        problem.setDetail("No se pudo contactar el servicio SOAP. Intente de nuevo más tarde.");
        return problem;
    }

    @ExceptionHandler(SoapFaultClientException.class)
    public ProblemDetail handleSoapFault(SoapFaultClientException exception) {
        QName faultCode = exception.getFaultCode();
        String code = faultCode == null ? "" : faultCode.getLocalPart();
        int prefixEnd = code.lastIndexOf(':');
        if (prefixEnd >= 0) {
            code = code.substring(prefixEnd + 1);
        }

        if ("Client.MonedaNoSoportada".equals(code)) {
            ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
            problem.setTitle("Moneda no soportada");
            problem.setDetail("El servicio de divisas no admite una de las monedas solicitadas.");
            return problem;
        }

        if ("Client.MontoInvalido".equals(code)) {
            ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
            problem.setTitle("Monto inválido");
            problem.setDetail("El monto debe ser mayor que cero.");
            return problem;
        }

        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.BAD_GATEWAY);
        problem.setTitle("Error del servicio de divisas");
        problem.setDetail("No fue posible completar la solicitud de divisas.");
        return problem;
    }
}
