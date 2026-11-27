package mx.hotelcolibri.api.errors;

public class HabitacionNoEncontradaException extends RuntimeException {

    public HabitacionNoEncontradaException(Long id) {
        super("No existe la habitacion con ID " + id);
    }
}
