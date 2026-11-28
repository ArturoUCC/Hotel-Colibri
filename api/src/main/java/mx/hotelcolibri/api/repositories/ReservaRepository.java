package mx.hotelcolibri.api.repositories;

import java.time.LocalDate;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import mx.hotelcolibri.api.models.EstadoReserva;
import mx.hotelcolibri.api.models.Reserva;

public interface ReservaRepository extends JpaRepository<Reserva, Long> {

    @Query("""
            select count(r) > 0 from Reserva r
            where r.habitacion.id = :habitacionId
              and r.estado <> :cancelada
              and r.fechaEntrada < :salida
              and r.fechaSalida > :entrada
            """)
    boolean existeTraslape(@Param("habitacionId") Long habitacionId,
            @Param("entrada") LocalDate entrada,
            @Param("salida") LocalDate salida,
            @Param("cancelada") EstadoReserva cancelada);

}
