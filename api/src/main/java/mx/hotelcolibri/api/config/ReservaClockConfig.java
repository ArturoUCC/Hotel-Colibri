package mx.hotelcolibri.api.config;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ReservaClockConfig {

    @Bean
    public Clock reservaClock() {
        return Clock.system(ZoneId.of("America/Mexico_City"));
    }
}
