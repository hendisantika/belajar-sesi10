package id.autochem.hacktiv8.discovery;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class EurekaServerApplicationTests {

    @Value("${local.server.port}")
    int port;

    @Test
    void registryEndpointIsUp() {
        String apps = RestClient.create("http://localhost:" + port)
                .get().uri("/eureka/apps")
                .accept(MediaType.APPLICATION_JSON)
                .retrieve().body(String.class);

        assertThat(apps).contains("applications");
    }

    /**
     * Regresi issue #10: spring-cloud-netflix-eureka-server 5.1.0 merilis wro.js 2 byte ("\n?") dan wro.css
     * tanpa Bootstrap, sehingga dashboard error "Unexpected token '?'" dan berantakan. Bundle yang benar
     * di-override dari src/main/resources/static/eureka.
     */
    @Test
    void dashboardAssetsAreValidBundles() {
        RestClient client = RestClient.create("http://localhost:" + port);
        String js = client.get().uri("/eureka/js/wro.js").retrieve().body(String.class);
        String css = client.get().uri("/eureka/css/wro.css").retrieve().body(String.class);

        assertThat(js).hasSizeGreaterThan(50_000).contains(".bootstrap=");
        assertThat(css).hasSizeGreaterThan(100_000).contains("Bootstrap v5");
    }
}
