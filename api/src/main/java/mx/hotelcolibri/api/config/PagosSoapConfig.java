package mx.hotelcolibri.api.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.oxm.jaxb.Jaxb2Marshaller;
import org.springframework.ws.client.core.WebServiceTemplate;

@Configuration
public class PagosSoapConfig {
    @Bean
    public Jaxb2Marshaller pagosMarshaller() {
        Jaxb2Marshaller marshaller = new Jaxb2Marshaller();
        marshaller.setContextPath("mx.hotelcolibri.api.wsdl.pagos");
        return marshaller;
    }

    @Bean
    public WebServiceTemplate pagosWebServiceTemplate(@Qualifier("pagosMarshaller") Jaxb2Marshaller pagosMarshaller,
            @Value("${hotel.pagos.url}") String url) {
        WebServiceTemplate template = new WebServiceTemplate(pagosMarshaller);
        template.setDefaultUri(url);
        return template;
    }
}
