package stats.security;

import oidc.security.CustomOidcUserService;
import oidc.security.LocalDevelopmentAuthenticationFilter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.security.web.savedrequest.NullRequestCache;
import stats.config.StatsProperties;

/**
 * Who may call what, as in the Python server:
 * <ul>
 *     <li>the health and info endpoints, the static GUI and the {@link #PUBLIC_ENDPOINTS}: anybody</li>
 *     <li>/api/stats/admin/**: API users (HTTP Basic) with the write scope only</li>
 *     <li>the rest of /api/**: API users and users logged in with OpenID Connect</li>
 * </ul>
 * The GUI starts the login with /oauth2/authorization/oidcng, the user is kept in the session. API users
 * authenticate with every request and get no session. Users are not provisioned.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfiguration {

    public static final String REGISTRATION_ID = "oidcng";

    static final String[] PUBLIC_ENDPOINTS = {
            "/api/users/me",
            "/api/stats/public/connected_identity_providers",
            "/api/stats/public/login_time_frame",
            "/api/stats/public/unique_login_count",
            // only in the local profile, see SystemController
            "/api/system/generate"};

    static final String ADMIN_ENDPOINTS = "/api/stats/admin/**";

    private static final Logger LOG = LoggerFactory.getLogger(SecurityConfiguration.class);

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, StatsProperties properties,
                                                   Environment environment) throws Exception {
        UnauthorizedHandler unauthorizedHandler = new UnauthorizedHandler();
        http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/internal/health", "/internal/info").permitAll()
                        .requestMatchers(PUBLIC_ENDPOINTS).permitAll()
                        .requestMatchers(ADMIN_ENDPOINTS).hasRole(ApiUserAuthenticationProvider.WRITE)
                        .requestMatchers("/api/**").authenticated()
                        // the static GUI
                        .anyRequest().permitAll())
                .authenticationProvider(new ApiUserAuthenticationProvider(properties.apiUsers()))
                .httpBasic(basic -> basic.authenticationEntryPoint(unauthorizedHandler))
                .oauth2Login(login -> login
                        // no generated login page, there is only one provider
                        .loginPage("/oauth2/authorization/" + REGISTRATION_ID)
                        .userInfoEndpoint(userInfo -> userInfo
                                .oidcUserService(new CustomOidcUserService(oidcUser -> {
                                    // stats does not provision users
                                })))
                        .defaultSuccessUrl("/", true)
                        .failureHandler((request, response, exception) -> {
                            LOG.warn("OpenID Connect login failed", exception);
                            response.sendRedirect("/");
                        }))
                // the GUI is a single page application: a 401 instead of a redirect to the OIDC provider
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(unauthorizedHandler)
                        .accessDeniedHandler(unauthorizedHandler))
                .requestCache(cache -> cache.requestCache(new NullRequestCache()))
                // API users send their credentials with every request and can not send a CSRF token. The only
                // changes a logged in user can make are the logout and logging a GUI error, and the session
                // cookie is SameSite=Lax, so cross-site requests do not carry it.
                .csrf(AbstractHttpConfigurer::disable);

        if (environment.acceptsProfiles(Profiles.of("local"))
                && environment.getProperty("stats.local-login", Boolean.class, false)) {
            // logged in as John Doe without an OIDC provider, like manage. Before the HTTP Basic filter, so an API
            // user (e.g. sysadmin for the admin endpoints) replaces John Doe.
            http.addFilterBefore(new LocalDevelopmentAuthenticationFilter(), BasicAuthenticationFilter.class);
        }
        return http.build();
    }
}
