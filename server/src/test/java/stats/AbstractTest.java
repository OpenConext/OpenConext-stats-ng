package stats;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import stats.repository.LoginRepository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * Runs against a real TimescaleDB (Testcontainers, so Docker is needed), seeded with the logins of the Python
 * tests (seed.json, 30 logins in 2016 - 2018). The expected results of the Python tests still hold.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class AbstractTest {

    public static final String TIMESCALEDB_IMAGE = "timescale/timescaledb:2.32.3-pg17";

    /** One database for all tests, started once */
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse(TIMESCALEDB_IMAGE).asCompatibleSubstituteFor("postgres"));

    static {
        POSTGRES.start();
    }

    protected static final String DASHBOARD = basic("dashboard", "secret");
    protected static final String SYSADMIN = basic("sysadmin", "secret");

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    protected LoginRepository loginRepository;

    @BeforeEach
    void seed() throws Exception {
        Long count = jdbcTemplate.queryForObject("SELECT count(*) FROM logins", Long.class);
        if (count != null && count == 30) {
            return;
        }
        jdbcTemplate.execute("TRUNCATE logins");
        List<Map<String, Object>> points;
        try (InputStream inputStream = new ClassPathResource("seed.json").getInputStream()) {
            points = objectMapper.readValue(inputStream, new TypeReference<>() {
            });
        }
        loginRepository.insert(points.stream().map(AbstractTest::login).toList());
        for (String view : LoginRepository.views()) {
            loginRepository.refresh(view, true);
        }
    }

    /** A point of the InfluxDB seed of the Python tests */
    @SuppressWarnings("unchecked")
    private static LoginRepository.Login login(Map<String, Object> point) {
        Map<String, String> tags = (Map<String, String>) point.get("tags");
        Map<String, String> fields = (Map<String, String>) point.get("fields");
        long nanos = ((Number) point.get("time")).longValue();
        return new LoginRepository.Login(Instant.ofEpochSecond(nanos / 1_000_000_000L), fields.get("user_id"),
                tags.get("sp_entity_id"), tags.get("idp_entity_id"), tags.get("state"));
    }

    protected static String basic(String user, String password) {
        return "Basic " + Base64.getEncoder().encodeToString((user + ":" + password).getBytes(StandardCharsets.UTF_8));
    }

    /** GET /api/stats/{path} as the dashboard API user, expecting the status, the parsed JSON */
    protected Object stats(String path, Map<String, String> params, int status) throws Exception {
        MockHttpServletRequestBuilder request = get("/api/stats/" + path).header(HttpHeaders.AUTHORIZATION, DASHBOARD);
        params.forEach(request::queryParam);
        return perform(request, status);
    }

    protected Object stats(String path, Map<String, String> params) throws Exception {
        return stats(path, params, 200);
    }

    protected Object perform(MockHttpServletRequestBuilder request, int status) throws Exception {
        MockHttpServletResponse response = mockMvc.perform(request).andReturn().getResponse();
        String body = response.getContentAsString(StandardCharsets.UTF_8);
        assertEquals(status, response.getStatus(), body);
        return body.isEmpty() ? null : objectMapper.readValue(body, Object.class);
    }
}
