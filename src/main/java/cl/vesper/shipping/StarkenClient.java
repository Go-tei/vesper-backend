package cl.vesper.shipping;

import cl.vesper.exception.ApiException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.w3c.dom.Element;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;
import org.xml.sax.helpers.DefaultHandler;

@Component
class StarkenClient {
    private static final URI ENDPOINT = URI.create("https://soapservices.starken.cl/StarkenServices/StarkenServices");
    private static final String SOAP_NS = "http://schemas.xmlsoap.org/soap/envelope/";
    private static final String STARKEN_NS = "http://ws.starkenservices_jpasb.egt.cl/";
    private static final MediaType SOAP_XML = new MediaType("text", "xml", StandardCharsets.UTF_8);
    private static final Duration CITY_CACHE_TTL = Duration.ofMinutes(10);
    private static final int MAX_RESPONSE_BYTES = 512 * 1024;

    private final RestClient http;
    private volatile CachedCities cachedCities;

    @Autowired
    StarkenClient(RestClient.Builder builder) {
        var requests = new SimpleClientHttpRequestFactory();
        requests.setConnectTimeout(Duration.ofSeconds(3));
        requests.setReadTimeout(Duration.ofSeconds(6));
        this.http = builder.requestFactory(requests).build();
    }

    StarkenClient(RestClient http) {
        this.http = http;
    }

    Cities cities() {
        var cached = cachedCities;
        return cached != null && cached.expiresAt().isAfter(Instant.now()) ? cached.cities() : refreshCities();
    }

    private synchronized Cities refreshCities() {
        var cached = cachedCities;
        if (cached != null && cached.expiresAt().isAfter(Instant.now())) {
            return cached.cities();
        }

        var cities = new Cities(cityList("Origen"), cityList("Destino"));
        cachedCities = new CachedCities(cities, Instant.now().plus(CITY_CACHE_TTL));
        return cities;
    }

    private List<City> cityList(String direction) {
        Element result = call("listarCiudades" + direction, "");
        if (responseCode(result) != 1) throw unavailable();

        var cities = new LinkedHashMap<Long, City>();
        for (Element row : rows(result, "listaCiudades" + direction)) {
            long code = positiveLong(text(row, "codigoCiudad"));
            cities.putIfAbsent(code, new City(code, text(row, "nombreCiudad")));
        }
        return List.copyOf(cities.values());
    }

    List<Quote> quote(StarkenQuoteRequest request) {
        String elements = """
                <codigoCiudadOrigen>%s</codigoCiudadOrigen>
                <codigoCiudadDestino>%s</codigoCiudadDestino>
                <alto>%s</alto>
                <ancho>%s</ancho>
                <largo>%s</largo>
                <kilos>%s</kilos>
                """.formatted(request.originCode(), request.destinationCode(), request.heightCm().toPlainString(),
                request.widthCm().toPlainString(), request.lengthCm().toPlainString(), request.weightKg().toPlainString());
        Element result = call("consultarCobertura", elements);
        int code = responseCode(result);
        if (code == 2) return List.of();
        if (code != 1) throw unavailable();

        var quotes = new ArrayList<Quote>();
        for (Element row : rows(result, "listaTarifas")) {
            String delivery = text(child(row, null, "tipoEntrega"), "descripcionTipoEntrega");
            String service = text(child(row, null, "tipoServicio"), "descripcionTipoServicio");
            BigDecimal price = price(text(row, "costoTotal"));
            int days = nonNegativeInt(text(row, "diasEntrega"));
            quotes.add(new Quote(delivery, service, price, days));
        }
        return List.copyOf(quotes);
    }

    private Element call(String operation, String arguments) {
        String envelope = """
                <soap:Envelope xmlns:soap="%s" xmlns:st="%s">
                  <soap:Body><st:%s>%s</st:%s></soap:Body>
                </soap:Envelope>
                """.formatted(SOAP_NS, STARKEN_NS, operation, arguments, operation);

        try {
            return http.post()
                    .uri(ENDPOINT)
                    .contentType(SOAP_XML)
                    .header("SOAPAction", "\"\"")
                    .body(envelope)
                    .exchange((request, response) -> {
                        if (!response.getStatusCode().is2xxSuccessful()) throw unavailable();
                        byte[] bytes = response.getBody().readNBytes(MAX_RESPONSE_BYTES + 1);
                        if (bytes.length > MAX_RESPONSE_BYTES) throw unavailable();
                        return parseResponse(bytes, operation);
                    });
        } catch (RestClientException e) {
            throw unavailable();
        }
    }

    private static Element parseResponse(byte[] bytes, String operation) {
        try {
            var factory = DocumentBuilderFactory.newDefaultNSInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            factory.setAttribute("jdk.xml.maxElementDepth", 32);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            var parser = factory.newDocumentBuilder();
            parser.setErrorHandler(new DefaultHandler() {
                @Override
                public void fatalError(SAXParseException error) throws SAXException {
                    throw error;
                }
            });

            Element envelope = parser.parse(new ByteArrayInputStream(bytes)).getDocumentElement();
            if (!"Envelope".equals(envelope.getLocalName()) || !SOAP_NS.equals(envelope.getNamespaceURI())) {
                throw unavailable();
            }
            Element body = child(envelope, SOAP_NS, "Body");
            Element payload = child(body, STARKEN_NS, operation + "Response");
            return child(payload, null, "return");
        } catch (ParserConfigurationException | SAXException | IOException e) {
            throw unavailable();
        }
    }

    private static Element child(Element parent, String namespace, String name) {
        for (var node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element element
                    && name.equals(element.getLocalName())
                    && Objects.equals(namespace, element.getNamespaceURI())) {
                return element;
            }
        }
        throw unavailable();
    }

    private static List<Element> rows(Element parent, String name) {
        var entries = new ArrayList<Element>();
        for (var node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element element && name.equals(element.getLocalName())
                    && element.getNamespaceURI() == null) {
                String nil = element.getAttributeNS(XMLConstants.W3C_XML_SCHEMA_INSTANCE_NS_URI, "nil");
                if (!"true".equals(nil) && !"1".equals(nil)) entries.add(element);
            }
        }
        return entries;
    }

    private static String text(Element parent, String name) {
        String value = child(parent, null, name).getTextContent().strip();
        if (value.isEmpty()) throw unavailable();
        return value;
    }

    private static int responseCode(Element result) {
        return nonNegativeInt(text(result, "codigoRespuesta"));
    }

    private static int nonNegativeInt(String value) {
        try {
            int parsed = Integer.parseInt(value);
            if (parsed < 0) throw unavailable();
            return parsed;
        } catch (NumberFormatException e) {
            throw unavailable();
        }
    }

    private static long positiveLong(String value) {
        try {
            long parsed = Long.parseLong(value);
            if (parsed <= 0) throw unavailable();
            return parsed;
        } catch (NumberFormatException e) {
            throw unavailable();
        }
    }

    private static BigDecimal price(String value) {
        try {
            var amount = new BigDecimal(value);
            if (amount.signum() < 0 || amount.compareTo(BigDecimal.valueOf(100_000_000)) > 0
                    || amount.scale() > 6) {
                throw unavailable();
            }
            return amount;
        } catch (NumberFormatException e) {
            throw unavailable();
        }
    }

    private static ApiException unavailable() {
        return new ApiException(HttpStatus.BAD_GATEWAY,
                "No se pudo consultar Starken en este momento. Intenta nuevamente.");
    }

    record City(long code, String name) {}
    record Cities(List<City> origins, List<City> destinations) {}
    record Quote(String delivery, String service, BigDecimal price, int days) {}
    private record CachedCities(Cities cities, Instant expiresAt) {}
}
