package stats.repository;

import org.junit.jupiter.api.Test;
import stats.AbstractTest;
import stats.repository.LoginRepository.Login;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The job of V3__nightly_quarter_and_year_refresh.sql */
class NightlyRefreshTest extends AbstractTest {

    private static final String JOB = "refresh_quarter_and_year_aggregates";

    @Test
    void schedule() {
        // the policies of the day, week and month aggregates are left
        assertEquals(12, jdbcTemplate.queryForObject("SELECT count(*) FROM timescaledb_information.jobs " +
                "WHERE proc_name = 'policy_refresh_continuous_aggregate'", Integer.class));
        Map<String, Object> job = jdbcTemplate.queryForMap("SELECT schedule_interval = INTERVAL '1 day' AS daily, " +
                "fixed_schedule, to_char(initial_start AT TIME ZONE 'UTC', 'HH24:MI') AS start " +
                "FROM timescaledb_information.jobs WHERE proc_name = ?", JOB);
        assertEquals(Map.of("daily", true, "fixed_schedule", true, "start", "01:00"), job);
    }

    @Test
    void refreshesAllQuarterAndYearAggregates() {
        loginRepository.insert(List.of(new Login(Instant.parse("2018-05-24T12:00:00Z"), "new_user", "https://sp/1",
                "https://idp/1", "prodaccepted")));
        List<String> views = LoginRepository.views().stream()
                .filter(view -> view.endsWith("_quarter") || view.endsWith("_year"))
                .toList();
        assertEquals(8, views.size());
        views.forEach(view -> assertEquals(30, logins(view), view));

        Integer jobId = jdbcTemplate.queryForObject(
                "SELECT job_id FROM timescaledb_information.jobs WHERE proc_name = ?", Integer.class, JOB);
        jdbcTemplate.execute("CALL run_job(" + jobId + ")");

        views.forEach(view -> assertEquals(31, logins(view), view));
    }

    private Integer logins(String view) {
        return jdbcTemplate.queryForObject("SELECT sum(count_user_id) FROM " + view, Integer.class);
    }
}
