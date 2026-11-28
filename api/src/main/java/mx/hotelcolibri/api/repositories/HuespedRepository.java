package mx.hotelcolibri.api.repositories;

import org.springframework.data.jpa.repository.JpaRepository;

import mx.hotelcolibri.api.models.Huesped;

public interface HuespedRepository extends JpaRepository<Huesped, Long> {

    boolean existsByCorreo(String correo);
}
