package cl.vesper.shipping;

import cl.vesper.exception.ApiException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Service
public class StarkenBranchDirectory {
    private static final int MAX_DIRECTORY_BYTES = 4 * 1024 * 1024;
    private static final Duration CACHE_DURATION = Duration.ofMinutes(10);

    private final RestClient client;
    private final ObjectMapper json;
    private final URI endpoint;
    private final String authorization;
    private List<Location> locations = List.of();
    private Instant refreshAt = Instant.EPOCH;

    @Autowired
    public StarkenBranchDirectory(ObjectMapper json,
            @Value("${STARKEN_AGENCY_URL:https://apiga.starkenpro.cl/integration/integracion/agency/agency}") URI endpoint,
            @Value("${STARKEN_AGENCY_AUTHORIZATION:}") String authorization) {
        this(json, endpoint, authorization, client());
    }

    StarkenBranchDirectory(ObjectMapper json, URI endpoint, String authorization, RestClient client) {
        this.json = json;
        this.endpoint = endpoint;
        this.authorization = authorization.strip();
        this.client = client;
    }

    private static RestClient client() {
        var requests = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build());
        requests.setReadTimeout(Duration.ofSeconds(6));
        return RestClient.builder().requestFactory(requests).build();
    }

    List<Branch> inCity(long cityCode) {
        return locations().stream()
                .filter(location -> location.cityCode() == cityCode)
                .map(Location::branch)
                .distinct()
                .sorted(Comparator.comparing(Branch::commune, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(Branch::name, String.CASE_INSENSITIVE_ORDER)
                        .thenComparingLong(Branch::code))
                .toList();
    }

    private synchronized List<Location> locations() {
        if (Instant.now().isBefore(refreshAt)) return locations;
        if (authorization.isEmpty()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "El listado de sucursales no está habilitado. Consulta la red oficial de Starken.");
        }
        if (!"https".equalsIgnoreCase(endpoint.getScheme()) || endpoint.getHost() == null
                || endpoint.getUserInfo() != null) {
            throw unavailable();
        }

        try {
            locations = client.get().uri(endpoint)
                    .accept(MediaType.APPLICATION_JSON)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .exchange((request, response) -> {
                        if (!response.getStatusCode().is2xxSuccessful()) throw unavailable();
                        return parse(response.getBody().readNBytes(MAX_DIRECTORY_BYTES + 1));
                    });
        } catch (RestClientException exception) {
            throw unavailable();
        }
        refreshAt = Instant.now().plus(CACHE_DURATION);
        return locations;
    }

    private List<Location> parse(byte[] body) throws IOException {
        if (body.length > MAX_DIRECTORY_BYTES) throw unavailable();
        JsonNode entries = json.readTree(body);
        if (entries == null || !entries.isArray()) throw unavailable();

        var result = new ArrayList<Location>();
        for (JsonNode entry : entries) {
            if (!"ACTIVE".equals(entry.path("status").asText()) || !entry.path("delivery").asBoolean()) continue;
            JsonNode commune = entry.path("comuna");
            long cityCode = commune.path("city").path("code_dls").asLong();
            long branchCode = entry.path("code_dls").asLong();
            String name = entry.path("name").asText("").strip();
            String address = entry.path("address").asText("").strip();
            String communeName = commune.path("name").asText("").strip();
            if (cityCode > 0 && branchCode > 0 && !name.isBlank() && !address.isBlank() && !communeName.isBlank()) {
                result.add(new Location(cityCode, new Branch(branchCode, name, address, communeName)));
            }
        }
        return List.copyOf(result);
    }

    private static ApiException unavailable() {
        return new ApiException(HttpStatus.BAD_GATEWAY,
                "Starken no pudo entregar el listado de sucursales. Consulta la red oficial de Starken.");
    }

    private record Location(long cityCode, Branch branch) {}

    public record Branch(long code, String name, String address, String commune) {}
}
