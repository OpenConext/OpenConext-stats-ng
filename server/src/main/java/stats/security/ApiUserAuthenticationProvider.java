package stats.security;

import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import stats.config.StatsProperties;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Locale;

/**
 * The API users of stats.api-users (HTTP Basic). The passwords are configured in plain text, as before, and compared
 * in constant time. Every scope becomes a role: read gives ROLE_READ, write ROLE_WRITE.
 */
public class ApiUserAuthenticationProvider implements AuthenticationProvider {

    public static final String READ = "READ";
    public static final String WRITE = "WRITE";

    private final List<StatsProperties.ApiUser> apiUsers;

    public ApiUserAuthenticationProvider(List<StatsProperties.ApiUser> apiUsers) {
        this.apiUsers = apiUsers == null ? List.of() : List.copyOf(apiUsers);
    }

    @Override
    public Authentication authenticate(Authentication authentication) {
        String name = authentication.getName();
        String password = authentication.getCredentials() == null ? "" : authentication.getCredentials().toString();
        // check every user, so the time does not tell whether a name exists
        StatsProperties.ApiUser match = null;
        for (StatsProperties.ApiUser user : apiUsers) {
            if (constantTimeEquals(user.name(), name) & constantTimeEquals(user.password(), password)) {
                match = user;
            }
        }
        if (match == null) {
            throw new BadCredentialsException("Invalid username or password");
        }
        List<SimpleGrantedAuthority> authorities = match.scopes().stream()
                .filter(scope -> !scope.isEmpty())
                .map(scope -> new SimpleGrantedAuthority("ROLE_" + scope.toUpperCase(Locale.ROOT)))
                .toList();
        return UsernamePasswordAuthenticationToken.authenticated(match.name(), null, authorities);
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return UsernamePasswordAuthenticationToken.class.isAssignableFrom(authentication);
    }

    private static boolean constantTimeEquals(String expected, String actual) {
        return expected != null && MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8), actual.getBytes(StandardCharsets.UTF_8));
    }
}
