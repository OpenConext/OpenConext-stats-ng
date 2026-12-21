package stats.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import stats.time.Scale;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * The queries on the logins hypertable and its continuous aggregates. Identifiers (view and column names) only come
 * from the {@link Grouping} and {@link Scale} enums; every value of a client is a bind parameter.
 */
@Repository
public class LoginRepository {

    /** One bucket of a continuous aggregate; sp and idp are null when not in the grouping */
    public record AggregateRow(Instant time, String spEntityId, String idpEntityId, long count, long distinctCount) {
    }

    public record TimeCount(Instant time, long count) {
    }

    public record Counts(long count, long distinctCount) {
    }

    /** The logins of one provider on one day */
    public record ProviderDay(String entityId, Instant time, long count, long distinctCount) {
    }

    public record Login(Instant time, String userId, String spEntityId, String idpEntityId, String state) {
    }

    private final JdbcTemplate jdbcTemplate;
    private final NamedParameterJdbcTemplate namedJdbcTemplate;
    /** Without the query timeout of the API (spring.jdbc.template.query-timeout): a refresh can take hours */
    private final JdbcTemplate refreshJdbcTemplate;

    public LoginRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
        this.namedJdbcTemplate = new NamedParameterJdbcTemplate(jdbcTemplate);
        this.refreshJdbcTemplate = new JdbcTemplate(Objects.requireNonNull(jdbcTemplate.getDataSource()));
    }

    /**
     * The buckets of the continuous aggregate of the scale and grouping that start in [from, to).
     *
     * @param sumPerBucket sum the counts of all providers per bucket (an institution type); the unique users are then
     *                     the sum of the unique users per provider, like the Python server did
     */
    public List<AggregateRow> aggregates(Scale scale, Grouping grouping, Filter filter, Instant from, Instant to,
                                         boolean sumPerBucket) {
        if (filter.idpEntityIds() != null && filter.idpEntityIds().isEmpty()) {
            return List.of();
        }
        String suffix = filter.state().columnSuffix();
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("from", timestamp(from))
                .addValue("to", timestamp(to));
        StringBuilder sql = new StringBuilder();
        List<String> columns = sumPerBucket ? List.of() : grouping.columns();
        if (sumPerBucket) {
            sql.append("SELECT bucket, sum(count_user_id").append(suffix).append(") AS c, ")
                    .append("sum(distinct_count_user_id").append(suffix).append(") AS d");
        } else {
            sql.append("SELECT bucket, ");
            columns.forEach(column -> sql.append(column).append(", "));
            sql.append("count_user_id").append(suffix).append(" AS c, ")
                    .append("distinct_count_user_id").append(suffix).append(" AS d");
        }
        sql.append(" FROM ").append(grouping.view(scale))
                .append(" WHERE bucket >= :from AND bucket < :to AND count_user_id").append(suffix).append(" > 0");
        appendProviderFilter(sql, params, filter);
        if (sumPerBucket) {
            sql.append(" GROUP BY bucket");
        }
        sql.append(" ORDER BY ").append(String.join(", ", Stream.concat(Stream.of("bucket"), columns.stream())
                .toList()));
        return namedJdbcTemplate.query(sql.toString(), params, (rs, i) -> new AggregateRow(
                instant(rs, "bucket"),
                columns.contains(Grouping.SP_ENTITY_ID) ? rs.getString(Grouping.SP_ENTITY_ID) : null,
                columns.contains(Grouping.IDP_ENTITY_ID) ? rs.getString(Grouping.IDP_ENTITY_ID) : null,
                rs.getLong("c"),
                rs.getLong("d")));
    }

    /** The number of logins per minute or hour in [from, to) on the raw logins, every bucket included */
    public List<TimeCount> loginsPerBucket(Scale scale, Filter filter, Instant from, Instant to) {
        if (scale.aggregated()) {
            throw new IllegalArgumentException("Use the continuous aggregates for " + scale);
        }
        if (filter.idpEntityIds() != null && filter.idpEntityIds().isEmpty()) {
            return List.of();
        }
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("from", timestamp(from))
                .addValue("to", timestamp(to));
        StringBuilder sql = new StringBuilder("SELECT time_bucket_gapfill(INTERVAL '").append(scale.interval())
                .append("', time, CAST(:from AS timestamptz), CAST(:to AS timestamptz)) AS bucket, count(*) AS c")
                .append(" FROM logins WHERE time >= :from AND time < :to");
        appendProviderFilter(sql, params, filter);
        appendStateFilter(sql, params, filter);
        sql.append(" GROUP BY bucket ORDER BY bucket");
        // the count of a filled gap is null, getLong makes it 0
        return namedJdbcTemplate.query(sql.toString(), params,
                (rs, i) -> new TimeCount(instant(rs, "bucket"), rs.getLong("c")));
    }

    /** The number of logins and unique users in [from, to) on the raw logins */
    public Counts counts(Filter filter, Instant from, Instant to) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("from", timestamp(from))
                .addValue("to", timestamp(to));
        StringBuilder sql = new StringBuilder(
                "SELECT count(*) AS c, count(DISTINCT user_id) AS d FROM logins WHERE time >= :from AND time < :to");
        appendProviderFilter(sql, params, filter);
        appendStateFilter(sql, params, filter);
        return namedJdbcTemplate.queryForObject(sql.toString(), params,
                (rs, i) -> new Counts(rs.getLong("c"), rs.getLong("d")));
    }

    /** Per provider the first day with logins, if that day is in [from, to) */
    public List<ProviderDay> firstLogins(Grouping grouping, Instant from, Instant to) {
        String column = providerColumn(grouping);
        String sql = "SELECT * FROM (SELECT DISTINCT ON (" + column + ") bucket, " + column + ", count_user_id, " +
                "distinct_count_user_id FROM " + grouping.view(Scale.DAY) + " ORDER BY " + column + ", bucket ASC) f " +
                "WHERE bucket >= :from AND bucket < :to ORDER BY bucket, " + column;
        return namedJdbcTemplate.query(sql, new MapSqlParameterSource()
                        .addValue("from", timestamp(from))
                        .addValue("to", timestamp(to)),
                (rs, i) -> providerDay(rs, column));
    }

    /** Per provider the last day with logins, if that day is before the given time */
    public List<ProviderDay> lastLogins(Grouping grouping, Instant before) {
        String column = providerColumn(grouping);
        String sql = "SELECT * FROM (SELECT DISTINCT ON (" + column + ") bucket, " + column + ", count_user_id, " +
                "distinct_count_user_id FROM " + grouping.view(Scale.DAY) + " ORDER BY " + column + ", bucket DESC) f " +
                "WHERE bucket < :before ORDER BY bucket, " + column;
        return namedJdbcTemplate.query(sql, new MapSqlParameterSource("before", timestamp(before)),
                (rs, i) -> providerDay(rs, column));
    }

    /** The entity ids of all providers with logins, sorted */
    public List<String> providers(Grouping grouping) {
        String column = providerColumn(grouping);
        return jdbcTemplate.queryForList("SELECT DISTINCT " + column + " FROM " + grouping.view(Scale.YEAR) +
                " ORDER BY " + column, String.class);
    }

    public void insert(List<Login> logins) {
        jdbcTemplate.batchUpdate(
                "INSERT INTO logins (time, user_id, sp_entity_id, idp_entity_id, state) VALUES (?, ?, ?, ?, ?)",
                logins, 1_000, (ps, login) -> {
                    ps.setObject(1, timestamp(login.time()));
                    ps.setString(2, login.userId());
                    ps.setString(3, login.spEntityId());
                    ps.setString(4, login.idpEntityId());
                    ps.setString(5, login.state());
                });
    }

    /** All continuous aggregates, the smallest periods first: these are refreshed first as well */
    public static List<String> views() {
        List<String> views = new ArrayList<>();
        Arrays.stream(Scale.values()).filter(Scale::aggregated).forEach(scale ->
                Arrays.stream(Grouping.values()).forEach(grouping -> views.add(grouping.view(scale))));
        return views;
    }

    /**
     * Refresh (materialize) a continuous aggregate. Without force only the buckets with changed logins are
     * recomputed, with force every bucket. Can not run in a transaction.
     */
    public void refresh(String view, boolean force) {
        if (!views().contains(view)) {
            throw new IllegalArgumentException("Unknown continuous aggregate " + view);
        }
        refreshJdbcTemplate.execute("CALL refresh_continuous_aggregate('" + view + "', NULL, NULL, force => " + force + ")");
    }

    /** The (approximate for the hypertable) number of rows of the logins and every continuous aggregate */
    public List<RelationCount> relationCounts() {
        List<RelationCount> result = new ArrayList<>();
        result.add(new RelationCount("logins",
                jdbcTemplate.queryForObject("SELECT approximate_row_count('logins')", Long.class)));
        views().forEach(view -> result.add(
                new RelationCount(view, jdbcTemplate.queryForObject("SELECT count(*) FROM " + view, Long.class))));
        return result;
    }

    public record RelationCount(String name, long count) {
    }

    public String databaseName() {
        return jdbcTemplate.queryForObject("SELECT current_database()", String.class);
    }

    private static void appendProviderFilter(StringBuilder sql, MapSqlParameterSource params, Filter filter) {
        if (filter.spEntityId() != null) {
            sql.append(" AND sp_entity_id = :sp");
            params.addValue("sp", filter.spEntityId());
        }
        if (filter.idpEntityId() != null) {
            sql.append(" AND idp_entity_id = :idp");
            params.addValue("idp", filter.idpEntityId());
        }
        if (filter.idpEntityIds() != null) {
            // expanded to one bind parameter per identity provider
            sql.append(" AND idp_entity_id IN (:idps)");
            params.addValue("idps", List.copyOf(filter.idpEntityIds()));
        }
    }

    private static void appendStateFilter(StringBuilder sql, MapSqlParameterSource params, Filter filter) {
        if (filter.state().value() != null) {
            sql.append(" AND state = :state");
            params.addValue("state", filter.state().value());
        }
    }

    private static String providerColumn(Grouping grouping) {
        return switch (grouping) {
            case SP -> Grouping.SP_ENTITY_ID;
            case IDP -> Grouping.IDP_ENTITY_ID;
            default -> throw new IllegalArgumentException("Not a single provider grouping " + grouping);
        };
    }

    private static ProviderDay providerDay(ResultSet rs, String column) throws SQLException {
        return new ProviderDay(rs.getString(column), instant(rs, "bucket"), rs.getLong("count_user_id"),
                rs.getLong("distinct_count_user_id"));
    }

    private static OffsetDateTime timestamp(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp timestamp = rs.getTimestamp(column);
        return timestamp.toInstant();
    }
}
