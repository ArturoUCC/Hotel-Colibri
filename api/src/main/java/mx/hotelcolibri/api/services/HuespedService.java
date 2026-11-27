package mx.hotelcolibri.api.services;

import java.sql.SQLException;
import java.util.Locale;
import java.util.Set;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import mx.hotelcolibri.api.dto.HuespedRequest;
import mx.hotelcolibri.api.dto.HuespedResponse;
import mx.hotelcolibri.api.entities.Huesped;
import mx.hotelcolibri.api.errors.ReservaApiException;
import mx.hotelcolibri.api.repositories.HuespedRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class HuespedService {

    private final HuespedRepository repository;
    private final Validator validator;

    public HuespedService(HuespedRepository repository, Validator validator) {
        this.repository = repository;
        this.validator = validator;
    }

    @Transactional
    public HuespedResponse crear(HuespedRequest request) {
        Set<ConstraintViolation<HuespedRequest>> violations = validator.validate(request);
        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(violations);
        }
        String correo = request.correo().trim().toLowerCase(Locale.ROOT);
        if (repository.existsByCorreo(correo)) {
            throw correoDuplicado();
        }
        Huesped huesped = new Huesped();
        huesped.setNombre(request.nombre().trim());
        huesped.setCorreo(correo);
        huesped.setTelefono(request.telefono().trim());
        try {
            return HuespedResponse.from(repository.saveAndFlush(huesped));
        } catch (DataIntegrityViolationException exception) {
            for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
                if (cause instanceof SQLException sql && sql.getErrorCode() == 1062) {
                    throw correoDuplicado();
                }
            }
            throw exception;
        }
    }

    @Transactional(readOnly = true)
    public HuespedResponse consultar(Long id) {
        return repository.findById(id).map(HuespedResponse::from)
                .orElseThrow(() -> new ReservaApiException(HttpStatus.NOT_FOUND,
                        "Huésped no encontrado", "No existe el huésped solicitado."));
    }

    private ReservaApiException correoDuplicado() {
        return new ReservaApiException(HttpStatus.CONFLICT,
                "Correo duplicado", "Ya existe un huésped con ese correo.");
    }
}
