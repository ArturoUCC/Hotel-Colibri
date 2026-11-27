package mx.hotelcolibri.api.repositories;

import java.util.List;
import java.util.Optional;

import mx.hotelcolibri.api.entities.Habitacion;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HabitacionRepository extends JpaRepository<Habitacion, Long> {

    Optional<Habitacion> findByNumero(String numero);

    boolean existsByNumero(String numero);

    List<Habitacion> findByActivaTrueOrderByNumeroAsc();
}
