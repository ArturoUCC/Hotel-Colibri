package mx.hotelcolibri.api.errors;

import jakarta.validation.ConstraintViolationException;
import mx.hotelcolibri.api.controllers.DisponibilidadController;
import mx.hotelcolibri.api.controllers.PagoController;
import mx.hotelcolibri.api.controllers.HuespedController;
import mx.hotelcolibri.api.controllers.ReservaController;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice(assignableTypes = {
        ReservaController.class, HuespedController.class, DisponibilidadController.class,
        PagoController.class
})
public class ReservaRestExceptionHandler {

    @ExceptionHandler(ReservaApiException.class)
    public ProblemDetail problemaDeNegocio(ReservaApiException exception) {
        return problema(exception.getStatus(), exception.getTitle(), exception.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail datosInvalidos(MethodArgumentNotValidException exception) {
        String campos = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField()).distinct().sorted().toList().toString();
        return problema(HttpStatus.BAD_REQUEST, "Datos inválidos", "Campos inválidos: " + campos);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class,
            ConstraintViolationException.class})
    public ProblemDetail solicitudInvalida() {
        return problema(HttpStatus.BAD_REQUEST, "Solicitud inválida",
                "Revise el JSON, los identificadores, fechas y parámetros obligatorios.");
    }

    private ProblemDetail problema(HttpStatus status, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatus(status);
        problem.setTitle(title);
        problem.setDetail(detail);
        return problem;
    }
}
