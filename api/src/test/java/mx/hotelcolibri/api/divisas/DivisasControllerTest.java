package mx.hotelcolibri.api.divisas;

import java.math.BigDecimal;
import java.util.List;

import mx.hotelcolibri.api.clients.DivisasSoapClient;
import mx.hotelcolibri.api.controllers.DivisasController;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DivisasControllerTest {

    private DivisasSoapClient client;
    private MockMvc mvc;

    @BeforeEach
    void preparar() {
        client = mock(DivisasSoapClient.class);
        mvc = MockMvcBuilders.standaloneSetup(new DivisasController(client)).build();
    }

    @Test
    void listarMonedasDelegaAlClienteSoap() throws Exception {
        when(client.listarMonedas()).thenReturn(List.of("MXN", "USD", "EUR", "CAD"));
        mvc.perform(get("/api/v1/divisas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value("MXN"))
                .andExpect(jsonPath("$[3]").value("CAD"));
        verify(client).listarMonedas();
    }

    @Test
    void convertirDelegaAlClienteSoap() throws Exception {
        when(client.convertir(new BigDecimal("5400"), "MXN", "USD"))
                .thenReturn(new BigDecimal("300.00"));
        mvc.perform(get("/api/v1/divisas/convertir")
                        .param("monto", "5400")
                        .param("origen", "MXN")
                        .param("destino", "USD"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.montoConvertido").value(300.00));
        verify(client).convertir(new BigDecimal("5400"), "MXN", "USD");
    }
}
