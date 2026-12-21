package stats.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The configuration of the statistics, the former config.yml of the Python server.
 *
 * @param product                the product name, returned by /api/users/me
 * @param supportedLanguageCodes comma separated, every language gets a name_{code} in the provider metadata
 * @param baseUrl                returned by /api/users/me
 * @param refreshAsync           whether the admin endpoints refresh the continuous aggregates in the background
 * @param maxRange               the longest range of the statistics that are counted on the raw logins
 * @param feature                feature toggles
 * @param apiUsers               the HTTP Basic users of the API
 * @param manage                 where the metadata of the providers comes from
 */
@ConfigurationProperties(prefix = "stats")
public record StatsProperties(
        @DefaultValue("OpenConext") String product,
        @DefaultValue("en,nl") String supportedLanguageCodes,
        @DefaultValue("http://localhost:8080/") String baseUrl,
        @DefaultValue("true") boolean refreshAsync,
        @DefaultValue MaxRange maxRange,
        @DefaultValue Feature feature,
        List<ApiUser> apiUsers,
        @DefaultValue Manage manage) {

    public StatsProperties {
        apiUsers = apiUsers == null ? List.of() : List.copyOf(apiUsers);
    }

    public List<String> languages() {
        return Arrays.stream(supportedLanguageCodes.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    /** The longest range (to - from) of login_time_frame per scale, the other scales have no limit */
    public record MaxRange(@DefaultValue("7d") Duration minute, @DefaultValue("31d") Duration hour) {
    }

    public record Feature(@DefaultValue("true") boolean highScores) {
    }

    /**
     * @param scope comma separated: read, or read and write; write gives access to /api/stats/admin/**
     */
    public record ApiUser(String name, String password, @DefaultValue("read") String scope) {

        public Set<String> scopes() {
            return Arrays.stream(scope.split(",")).map(String::trim).collect(Collectors.toSet());
        }
    }

    /**
     * @param mock         read the providers from the JSON files in mockLocation instead of calling Manage
     * @param mockLocation the location of the {entity type}.json files
     */
    public record Manage(@DefaultValue("https://manage.test2.surfconext.nl") String url,
                         @DefaultValue("sysadmin") String user,
                         @DefaultValue("secret") String password,
                         @DefaultValue("false") boolean mock,
                         @DefaultValue("classpath:manage/") String mockLocation) {
    }
}
