package stats.api;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;
import stats.config.StatsProperties;
import stats.security.Authorization;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The user, logged in with OpenID Connect (see {@link stats.security.SecurityConfiguration}) or a guest. The response
 * is the one of the Python server.
 */
@RestController
@RequestMapping("/api/users")
public class UserController {

    private static final Logger LOG = LoggerFactory.getLogger(UserController.class);

    private final StatsProperties properties;
    private final boolean local;

    public UserController(StatsProperties properties, Environment environment) {
        this.properties = properties;
        this.local = environment.acceptsProfiles(Profiles.of("local"));
    }

    @GetMapping("/me")
    public Map<String, Object> me() {
        return Authorization.oidcUser()
                .map(user -> user(user.getSubject(), false, user.getFullName()))
                .orElseGet(() -> user("anonymous", true, null));
    }

    @RequestMapping(path = "/logout", method = {RequestMethod.GET, RequestMethod.DELETE})
    public Map<String, Object> logout(HttpServletRequest request, HttpServletResponse response,
                                      Authentication authentication) {
        new SecurityContextLogoutHandler().logout(request, response, authentication);
        return Map.of();
    }

    /** Errors of the GUI, logged */
    @PostMapping("/error")
    public ResponseEntity<Map<String, Object>> error(@RequestBody(required = false) Map<String, Object> error) {
        LOG.error("Error in the GUI: {}", error);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of());
    }

    private Map<String, Object> user(String uid, boolean guest, String displayName) {
        Map<String, Object> user = new LinkedHashMap<>();
        user.put("uid", uid);
        if (displayName != null) {
            user.put("display_name", displayName);
        }
        user.put("guest", guest);
        user.put("supported_language_codes", properties.supportedLanguageCodes());
        user.put("product", properties.product());
        user.put("manage_url", properties.manage().url());
        user.put("local", local);
        user.put("base_url", properties.baseUrl());
        user.put("feature_high_scores", properties.feature().highScores());
        return user;
    }
}
