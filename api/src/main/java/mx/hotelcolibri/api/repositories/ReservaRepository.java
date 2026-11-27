package mx.hotelcolibri.api.repositories;

import java.time.LocalDate;
import java.util.List;

import mx.hotelcolibri.api.entities.EstadoReserva;
import mx.hotelcolibri.api.entities.Habitacion;
import mx.hotelcolibri.api.entities.Reserva;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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

    @Query("""
            select h from Habitacion h
            where h.activa = true
              and h.capacidad >= :huespedes
              and not exists (
                  select r.id from Reserva r
                  where r.habitacion = h
                    and r.estado <> :cancelada
                    and r.fechaEntrada < :salida
                    and r.fechaSalida > :entrada
              )
            order by h.numero
            """)
    List<Habitacion> encontrarHabitacionesDisponibles(
            @Param("entrada") LocalDate entrada,
            @Param("salida") LocalDate salida,
            @Param("huespedes") int huespedes,
            @Param("cancelada") EstadoReserva cancelada);
}
