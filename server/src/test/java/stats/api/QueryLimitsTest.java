package stats.api;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import stats.AbstractTest;
import stats.repository.LoginRepository.Login;

import javax.sql.DataSource;
import java.sql.Connection;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/** The limits that keep the (public) endpoints from counting all raw logins */
class QueryLimitsTest extends AbstractTest {

    @Autowired
    private DataSource dataSource;

    @Test
    void maximumRange() throws Exception {
        stats("public/login_time_frame", Map.of("from", "2018-05-01", "to", "2018-05-08", "scale", "minute"));
        stats("public/login_time_frame", Map.of("from", "2018-05-01", "to", "2018-06-01", "scale", "hour"));
        assertEquals(Map.of("message", "Invalid range. Must be at most 168 hours for scale minute"),
                stats("public/login_time_frame",
                        Map.of("from", "2018-05-01", "to", "2018-05-09", "scale", "minute"), 500));
        assertEquals(Map.of("message", "Invalid range. Must be at most 744 hours for scale hour"),
                stats("public/login_time_frame",
                        Map.of("from", "2018-05-01", "to", "2018-06-02", "scale", "hour"), 500));
        // without to (now), and anonymous
        perform(get("/api/stats/public/login_time_frame").queryParam("from", "2018-05-01")
                .queryParam("scale", "minute"), 500);
    }

    @Test
    void uniqueLoginCountOfExactPeriodIsAggregated() throws Exception {
        Map<String, String> year = Map.of("from", "2017-01-01", "to", "2018-01-01");
        Map<String, Object> expected = Map.of("count_user_id", 14, "distinct_count_user_id", 9,
                "time", "2017-01-01T00:00:00Z");
        assertEquals(List.of(expected), stats("public/unique_login_count", year));
        assertEquals(List.of(Map.of("count_user_id", 8, "distinct_count_user_id", 7, "time", "2017-01-01T00:00:00Z")),
                stats("public/unique_login_count",
                        Map.of("from", "2017-01-01", "to", "2018-01-01", "state", "prodaccepted")));
        assertEquals(List.of(Map.of("count_user_id", 2, "distinct_count_user_id", 2, "time", "2017-01-01T00:00:00Z")),
                stats("public/unique_login_count",
                        Map.of("from", "2017-01-01", "to", "2018-01-01", "sp_id", "https://sp/1")));

        // the aggregate does not have the new login until the next refresh, the raw logins do
        loginRepository.insert(List.of(login("2017-06-01T12:00:00Z")));
        assertEquals(List.of(expected), stats("public/unique_login_count", year));
        assertEquals(List.of(Map.of("count_user_id", 15, "distinct_count_user_id", 10,
                        "time", "2016-12-31T23:59:59Z")),
                stats("public/unique_login_count", Map.of("from", "1483228799", "to", "2018-01-01")));
    }

    @Test
    void uniqueLoginCountOfPeriodThatIsNotAggregatedYet() throws Exception {
        loginRepository.insert(List.of(login("2020-06-01T12:00:00Z")));
        assertEquals(List.of(Map.of("count_user_id", 1, "distinct_count_user_id", 1, "time", "2020-01-01T00:00:00Z")),
                stats("public/unique_login_count", Map.of("from", "2020-01-01", "to", "2021-01-01")));
    }

    @Test
    void queryTimeout() throws Exception {
        assertEquals(30, jdbcTemplate.getQueryTimeout());
        jdbcTemplate.setQueryTimeout(1);
        // a lock on the logins stands in for a slow query
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            connection.createStatement().execute("LOCK TABLE logins IN ACCESS EXCLUSIVE MODE");
            assertEquals(Map.of("message", "The query took too long. Try a shorter period"),
                    stats("public/unique_login_count", Map.of("from", "2017-01-01", "to", "2017-01-03"), 500));

            // refreshing an aggregate takes longer than the timeout as well, but waits
            CompletableFuture<Void> refresh = CompletableFuture.runAsync(
                    () -> loginRepository.refresh("total_users_year", true));
            assertThrows(java.util.concurrent.TimeoutException.class, () -> refresh.get(3, TimeUnit.SECONDS));
            connection.rollback();
            refresh.get(30, TimeUnit.SECONDS);
        } finally {
            jdbcTemplate.setQueryTimeout(30);
        }
    }

    private static Login login(String time) {
        return new Login(Instant.parse(time), "new_user", "https://sp/2", "https://idp/1", "prodaccepted");
    }
}
