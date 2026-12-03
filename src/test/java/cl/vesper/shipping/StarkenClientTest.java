package cl.vesper.shipping;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import cl.vesper.exception.ApiException;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class StarkenClientTest {
    private static final String URL = "https://soapservices.starken.cl/StarkenServices/StarkenServices";
    private static final String SOAP_NS = "http://schemas.xmlsoap.org/soap/envelope/";
    private static final String STARKEN_NS = "http://ws.starkenservices_jpasb.egt.cl/";
    private static final StarkenQuoteRequest PACKAGE = new StarkenQuoteRequest(1L, 100L, new BigDecimal("1.250"),
            new BigDecimal("30.50"), new BigDecimal("20"), new BigDecimal("10"));

    private MockRestServiceServer server;
    private StarkenClient client;

    @BeforeEach
    void setup() {
        var builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new StarkenClient(builder.build());
    }

    @Test
    void loadsSeparateOriginAndDestinationCatalogsAndCachesThePair() {
        server.expect(requestTo(URL)).andExpect(method(HttpMethod.POST)).andExpect(header("SOAPAction", "\"\""))
                .andExpect(content().string(containsString("<st:listarCiudadesOrigen>")))
                .andRespond(withSuccess(response("listarCiudadesOrigen", """
                        <codigoRespuesta>1</codigoRespuesta>
                        <listaCiudadesOrigen><codigoCiudad>1</codigoCiudad><nombreCiudad>SANTIAGO   </nombreCiudad></listaCiudadesOrigen>
                        """), MediaType.TEXT_XML));
        server.expect(requestTo(URL))
                .andExpect(content().string(containsString("<st:listarCiudadesDestino>")))
                .andRespond(withSuccess(response("listarCiudadesDestino", """
                        <codigoRespuesta>1</codigoRespuesta>
                        <listaCiudadesDestino><codigoCiudad>100</codigoCiudad><nombreCiudad>VALPARAISO   </nombreCiudad></listaCiudadesDestino>
                        """), MediaType.TEXT_XML));

        var catalog = client.cities();
        assertThat(catalog.origins()).containsExactly(new StarkenClient.City(1L, "SANTIAGO"));
        assertThat(catalog.destinations()).containsExactly(new StarkenClient.City(100L, "VALPARAISO"));
        assertThat(client.cities()).isSameAs(catalog);
        server.verify();
    }

    @Test
    void quotesProviderDeliveryPricesAndDaysWithTheSpecifiedPackage() {
        server.expect(requestTo(URL)).andExpect(method(HttpMethod.POST)).andExpect(header("SOAPAction", "\"\""))
                .andExpect(content().xml("""
                        <soap:Envelope xmlns:soap="%s" xmlns:st="%s">
                          <soap:Body><st:consultarCobertura>
                            <codigoCiudadOrigen>1</codigoCiudadOrigen>
                            <codigoCiudadDestino>100</codigoCiudadDestino>
                            <alto>10</alto><ancho>20</ancho><largo>30.50</largo><kilos>1.250</kilos>
                          </st:consultarCobertura></soap:Body>
                        </soap:Envelope>
                        """.formatted(SOAP_NS, STARKEN_NS)))
                .andRespond(withSuccess(response("consultarCobertura", """
                        <codigoRespuesta>1</codigoRespuesta>
                        <listaTarifas>
                          <costoTotal>5550.0</costoTotal><diasEntrega>2</diasEntrega>
                          <tipoEntrega><descripcionTipoEntrega>AGENCIA</descripcionTipoEntrega></tipoEntrega>
                          <tipoServicio><descripcionTipoServicio>NORMAL</descripcionTipoServicio></tipoServicio>
                        </listaTarifas>
                        <listaTarifas>
                          <costoTotal>5850.0</costoTotal><diasEntrega>2</diasEntrega>
                          <tipoEntrega><descripcionTipoEntrega>DOMICILIO</descripcionTipoEntrega></tipoEntrega>
                          <tipoServicio><descripcionTipoServicio>NORMAL</descripcionTipoServicio></tipoServicio>
                        </listaTarifas>
                        """), MediaType.TEXT_XML));

        assertThat(client.quote(PACKAGE)).containsExactly(
                new StarkenClient.Quote("AGENCIA", "NORMAL", new BigDecimal("5550.0"), 2),
                new StarkenClient.Quote("DOMICILIO", "NORMAL", new BigDecimal("5850.0"), 2));
        server.verify();
    }

    @Test
    void explicitProviderStatusForNoTariffsReturnsEmptyAvailability() {
        server.expect(requestTo(URL))
                .andRespond(withSuccess(response("consultarCobertura", """
                        <codigoRespuesta>2</codigoRespuesta>
                        <mensajeRespuesta>No existen tarifas disponibles.</mensajeRespuesta>
                        """), MediaType.TEXT_XML));

        assertThat(client.quote(PACKAGE)).isEmpty();
        server.verify();
    }

    @Test
    void providerFailureIsDistinctFromEmptyCoverage() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        assertUnavailable();
        server.verify();
    }

    @Test
    void rejectsXmlWithDoctype() {
        server.expect(requestTo(URL))
                .andRespond(withSuccess("<!DOCTYPE Envelope>" + response("consultarCobertura",
                        "<codigoRespuesta>2</codigoRespuesta>"), MediaType.TEXT_XML));
        assertUnavailable();
        server.verify();
    }

    @Test
    void refusesAnOverlargeResponse() {
        server.expect(requestTo(URL))
                .andRespond(withSuccess(" ".repeat(512 * 1024 + 1), MediaType.TEXT_XML));
        assertUnavailable();
        server.verify();
    }

    private void assertUnavailable() {
        assertThatThrownBy(() -> client.quote(PACKAGE)).isInstanceOfSatisfying(ApiException.class,
                error -> assertThat(error.status()).isEqualTo(HttpStatus.BAD_GATEWAY));
    }

    private static String response(String operation, String fields) {
        return """
                <soap:Envelope xmlns:soap="%s" xmlns:st="%s">
                  <soap:Body><st:%sResponse><return>%s</return></st:%sResponse></soap:Body>
                </soap:Envelope>
                """.formatted(SOAP_NS, STARKEN_NS, operation, fields, operation);
    }
}
