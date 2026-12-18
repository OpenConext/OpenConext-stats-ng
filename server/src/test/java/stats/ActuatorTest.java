package stats;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

@SuppressWarnings("unchecked")
class ActuatorTest extends AbstractTest {

    @Test
    void health() throws Exception {
        Map<String, Object> json = (Map<String, Object>) perform(get("/internal/health"), 200);
        assertEquals("UP", json.get("status"));
        // no details of the database and disk
        assertFalse(json.containsKey("components"), json.toString());
    }

    @Test
    void info() throws Exception {
        Map<String, Object> json = (Map<String, Object>) perform(get("/internal/info"), 200);
        assertTrue(json.containsKey("git"), json.toString());
        assertTrue(json.containsKey("build"), json.toString());
    }

    @Test
    void onlyHealthAndInfoExposed() throws Exception {
        perform(get("/internal/env"), 404);
        perform(get("/internal/beans"), 404);
    }
}
