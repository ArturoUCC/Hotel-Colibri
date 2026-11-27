package mx.hotelcolibri.api.errors;

public class NumeroHabitacionDuplicadoException extends RuntimeException {

    public NumeroHabitacionDuplicadoException(String numero) {
        super("Ya existe una habitacion con el numero " + numero);
    }
}
