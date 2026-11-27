package mx.hotelcolibri.api.errors;

import jakarta.validation.ConstraintViolationException;
import mx.hotelcolibri.api.controllers.HabitacionController;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice(assignableTypes = HabitacionController.class)
public class HabitacionRestExceptionHandler {

    @ExceptionHandler(HabitacionNoEncontradaException.class)
    public ProblemDetail noEncontrada(HabitacionNoEncontradaException exception) {
        return problema(HttpStatus.NOT_FOUND, "Habitación no encontrada", exception.getMessage());
    }

    @ExceptionHandler(NumeroHabitacionDuplicadoException.class)
    public ProblemDetail numeroDuplicado(NumeroHabitacionDuplicadoException exception) {
        return problema(HttpStatus.CONFLICT, "Número duplicado", exception.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail datosInvalidos(MethodArgumentNotValidException exception) {
        String campos = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField()).distinct().sorted().toList().toString();
        return problema(HttpStatus.BAD_REQUEST, "Datos inválidos", "Campos inválidos: " + campos);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ProblemDetail restriccionInvalida() {
        return problema(HttpStatus.BAD_REQUEST, "Datos inválidos", "Revise los datos de la habitación.");
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail cuerpoInvalido() {
        return problema(HttpStatus.BAD_REQUEST, "JSON inválido",
                "El cuerpo JSON es inválido o contiene un tipo de habitación no admitido.");
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ProblemDetail identificadorInvalido() {
        return problema(HttpStatus.BAD_REQUEST, "ID inválido", "El ID de la habitación debe ser numérico.");
    }

    private ProblemDetail problema(HttpStatus status, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatus(status);
        problem.setTitle(title);
        problem.setDetail(detail);
        return problem;
    }
}
