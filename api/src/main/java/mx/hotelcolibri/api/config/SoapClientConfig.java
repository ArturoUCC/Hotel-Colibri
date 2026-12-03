package mx.hotelcolibri.api.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.oxm.jaxb.Jaxb2Marshaller;
import org.springframework.ws.client.core.WebServiceTemplate;

@Configuration
public class SoapClientConfig {

    @Bean
    public Jaxb2Marshaller divisasMarshaller() {
        Jaxb2Marshaller marshaller = new Jaxb2Marshaller();
        marshaller.setContextPath("mx.hotelcolibri.api.wsdl.divisas");
        return marshaller;
    }

    @Bean
    public WebServiceTemplate divisasWebServiceTemplate(
            @Qualifier("divisasMarshaller") Jaxb2Marshaller divisasMarshaller,
            @Value("${hotel.divisas.url}") String divisasUrl) {
        WebServiceTemplate template = new WebServiceTemplate(divisasMarshaller);
        template.setDefaultUri(divisasUrl);
        return template;
    }
}
