package mx.hotelcolibri.api.repositories;

import mx.hotelcolibri.api.entities.Huesped;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HuespedRepository extends JpaRepository<Huesped, Long> {

    boolean existsByCorreo(String correo);
}
