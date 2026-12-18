package stats.api;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import stats.AbstractTest;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

@SuppressWarnings("unchecked")
class UserControllerTest extends AbstractTest {

    @Test
    void unauthorized() throws Exception {
        mockMvc.perform(get("/api/stats/first_login_time"))
                .andExpect(header().string("WWW-Authenticate", "Basic realm=\"Please login\""))
                .andExpect(header().string("x-session-alive", "true"));
        Map<String, Object> json = (Map<String, Object>) perform(get("/api/stats/service_providers")
                .header("Authorization", basic("dashboard", "nope")), 401);
        assertEquals("Invalid username or password", json.get("message"));
    }

    @Test
    void notFound() throws Exception {
        // anonymous callers do not learn which endpoints exist
        perform(get("/api/nope"), 401);
        Map<String, Object> json = (Map<String, Object>) perform(get("/api/nope")
                .header("Authorization", DASHBOARD), 404);
        assertEquals("http://localhost/api/nope not found", json.get("message"));
    }

    @Test
    void meAnonymous() throws Exception {
        Map<String, Object> json = (Map<String, Object>) perform(get("/api/users/me"), 200);
        assertEquals(true, json.get("guest"));
        assertEquals("anonymous", json.get("uid"));
        assertEquals("en,nl,pt", json.get("supported_language_codes"));
        assertEquals(false, json.get("local"));
    }

    @Test
    void meOidcUser() throws Exception {
        Map<String, Object> json = (Map<String, Object>) perform(get("/api/users/me")
                .with(oidcLogin().idToken(token -> token.subject("urn:collab:person:example.com:jdoe")
                        .claim("name", "Jane Doe"))), 200);
        assertEquals(false, json.get("guest"));
        assertEquals("urn:collab:person:example.com:jdoe", json.get("uid"));
        assertEquals("Jane Doe", json.get("display_name"));
    }

    @Test
    void oidcUserMayCallTheApi() throws Exception {
        perform(get("/api/stats/service_providers").with(oidcLogin()), 200);
        perform(get("/api/stats/service_providers"), 401);
        perform(delete("/api/users/logout").with(oidcLogin()), 200);
        perform(post("/api/users/error").with(oidcLogin()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"error\": true}"), 201);
    }

    @Test
    void loginRedirectsToTheOidcProvider() throws Exception {
        String location = mockMvc.perform(get("/oauth2/authorization/oidcng")).andReturn().getResponse()
                .getHeader("Location");
        assertTrue(location.startsWith("https://connect.test2.surfconext.nl/oidc/authorize?"), location);
        assertTrue(location.contains("client_id=playground_client"), location);
        // the redirect URI follows the host of the request
        assertTrue(location.contains("redirect_uri=http://localhost/login/oauth2/code/oidcng"), location);
    }

    @Test
    void apiUserGetsNoSession() throws Exception {
        MockHttpServletResponse response = mockMvc.perform(get("/api/stats/service_providers")
                .header("Authorization", DASHBOARD)).andReturn().getResponse();
        assertEquals(200, response.getStatus());
        assertNull(response.getCookie("JSESSIONID"));
    }

    @Test
    void wrongPasswordOnPublicEndpoint() throws Exception {
        Map<String, Object> json = (Map<String, Object>) perform(get("/api/stats/public/connected_identity_providers")
                .header("Authorization", basic("dashboard", "nope")), 401);
        assertEquals("Invalid username or password", json.get("message"));
    }

    @Test
    void generateNotAllowedOutsideLocal() throws Exception {
        Map<String, Object> json = (Map<String, Object>) perform(put("/api/system/generate"), 401);
        assertEquals("Generate not allowed in non-local mode", json.get("message"));
    }
}
