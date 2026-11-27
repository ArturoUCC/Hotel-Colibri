package mx.hotelcolibri.api.services;

import java.sql.SQLException;
import java.util.List;
import java.util.Set;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import mx.hotelcolibri.api.dto.EstadoHabitacionRequest;
import mx.hotelcolibri.api.dto.HabitacionRequest;
import mx.hotelcolibri.api.dto.HabitacionResponse;
import mx.hotelcolibri.api.entities.Habitacion;
import mx.hotelcolibri.api.errors.HabitacionNoEncontradaException;
import mx.hotelcolibri.api.errors.NumeroHabitacionDuplicadoException;
import mx.hotelcolibri.api.repositories.HabitacionRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class HabitacionService {

    private final HabitacionRepository repository;
    private final Validator validator;

    public HabitacionService(HabitacionRepository repository, Validator validator) {
        this.repository = repository;
        this.validator = validator;
    }

    @Transactional(readOnly = true)
    public List<HabitacionResponse> listar() {
        return repository.findAll(Sort.by("numero")).stream().map(HabitacionResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public HabitacionResponse consultar(Long id) {
        return HabitacionResponse.from(buscar(id));
    }

    @Transactional(readOnly = true)
    public List<HabitacionResponse> listarActivas() {
        return repository.findByActivaTrueOrderByNumeroAsc().stream()
                .map(HabitacionResponse::from).toList();
    }

    @Transactional
    public HabitacionResponse crear(HabitacionRequest request) {
        validar(request);
        verificarNumeroDisponible(request.numero());
        Habitacion habitacion = new Habitacion();
        aplicarDatos(habitacion, request);
        habitacion.setActiva(true);
        return HabitacionResponse.from(guardar(habitacion));
    }

    @Transactional
    public HabitacionResponse actualizar(Long id, HabitacionRequest request) {
        validar(request);
        Habitacion habitacion = buscar(id);
        if (!habitacion.getNumero().equals(request.numero())) {
            verificarNumeroDisponible(request.numero());
        }
        aplicarDatos(habitacion, request);
        return HabitacionResponse.from(guardar(habitacion));
    }

    @Transactional
    public HabitacionResponse cambiarEstado(Long id, EstadoHabitacionRequest request) {
        validar(request);
        Habitacion habitacion = buscar(id);
        habitacion.setActiva(request.activa());
        return HabitacionResponse.from(repository.saveAndFlush(habitacion));
    }

    private Habitacion buscar(Long id) {
        return repository.findById(id).orElseThrow(() -> new HabitacionNoEncontradaException(id));
    }

    private void verificarNumeroDisponible(String numero) {
        if (repository.existsByNumero(numero)) {
            throw new NumeroHabitacionDuplicadoException(numero);
        }
    }

    private void aplicarDatos(Habitacion habitacion, HabitacionRequest request) {
        habitacion.setNumero(request.numero());
        habitacion.setTipo(request.tipo());
        habitacion.setCapacidad(request.capacidad());
        habitacion.setPrecioNoche(request.precioNoche());
    }

    private Habitacion guardar(Habitacion habitacion) {
        try {
            return repository.saveAndFlush(habitacion);
        } catch (DataIntegrityViolationException exception) {
            for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
                if (cause instanceof SQLException sql && sql.getErrorCode() == 1062) {
                    throw new NumeroHabitacionDuplicadoException(habitacion.getNumero());
                }
            }
            throw exception;
        }
    }

    private void validar(Object request) {
        Set<ConstraintViolation<Object>> violations = validator.validate(request);
        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(violations);
        }
    }
}
