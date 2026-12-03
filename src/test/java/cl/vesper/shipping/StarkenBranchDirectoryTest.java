package cl.vesper.shipping;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import cl.vesper.exception.ApiException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class StarkenBranchDirectoryTest {
    private static final URI ENDPOINT = URI.create("https://example.test/agencies");

    @Test
    void listsOnlyPickupPointsInTheSelectedCityAndReusesTheDirectory() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var directory = new StarkenBranchDirectory(new ObjectMapper(), ENDPOINT, "test-token", builder.build());
        server.expect(requestTo(ENDPOINT)).andExpect(header("Authorization", "test-token"))
                .andRespond(withSuccess("""
                        [
                          {"name":"Centro","address":"Calle de prueba 1","code_dls":123,"delivery":true,"status":"ACTIVE",
                           "comuna":{"name":"Comuna A","city":{"code_dls":1}}},
                          {"name":"Solo envíos","address":"Calle de prueba 2","code_dls":124,"delivery":false,"status":"ACTIVE",
                           "comuna":{"name":"Comuna A","city":{"code_dls":1}}},
                          {"name":"Inactiva","address":"Calle de prueba 3","code_dls":125,"delivery":true,"status":"INACTIVE",
                           "comuna":{"name":"Comuna A","city":{"code_dls":1}}},
                          {"name":"Norte","address":"Calle de prueba 4","code_dls":126,"delivery":true,"status":"ACTIVE",
                           "comuna":{"name":"Comuna B","city":{"code_dls":2}}}
                        ]
                        """, MediaType.APPLICATION_JSON));

        assertThat(directory.inCity(1)).containsExactly(
                new StarkenBranchDirectory.Branch(123, "Centro", "Calle de prueba 1", "Comuna A"));
        assertThat(directory.inCity(2)).extracting(StarkenBranchDirectory.Branch::code).containsExactly(126L);
        server.verify();
    }

    @Test
    void distinguishesDisabledDirectoryFromACityWithoutBranches() {
        var directory = new StarkenBranchDirectory(new ObjectMapper(), ENDPOINT, "", RestClient.create());

        assertThatExceptionOfType(ApiException.class).isThrownBy(() -> directory.inCity(1))
                .satisfies(exception -> assertThat(exception.status()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }
}
