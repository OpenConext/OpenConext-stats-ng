package stats.service;

import org.springframework.stereotype.Service;
import stats.api.InvalidInputException;
import stats.config.StatsProperties;
import stats.manage.Manage;
import stats.repository.Filter;
import stats.repository.Grouping;
import stats.repository.LoginRepository;
import stats.repository.LoginRepository.AggregateRow;
import stats.repository.LoginRepository.ProviderDay;
import stats.time.Epoch;
import stats.time.Periods;
import stats.time.Scale;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The statistics in the response format of the Python / InfluxDB server.
 * <p>
 * The aggregated rows are first the login counts ({"time", "count_user_id"} plus the entity ids of the grouping),
 * sorted on time, then the unique user counts ({"time", "distinct_count_user_id"} plus the entity ids). Days are the
 * exception: a day has both counts in one row, like the day measurements of InfluxDB had.
 */
@Service
public class StatsService {

    public static final String COUNT = "count_user_id";
    public static final String DISTINCT_COUNT = "distinct_count_user_id";

    private final LoginRepository repository;
    private final Manage manage;
    private final StatsProperties properties;

    public StatsService(LoginRepository repository, Manage manage, StatsProperties properties) {
        this.repository = repository;
        this.manage = manage;
        this.properties = properties;
    }

    /** /api/stats/public/login_time_frame */
    public List<Map<String, Object>> loginTimeFrame(Instant from, Instant to, Scale scale, Filter filter,
                                                    String institutionType, boolean includeUnique, Epoch epoch) {
        validateRange(scale, from, to);
        Filter effective = filter;
        if (institutionType != null) {
            Set<String> idps = manage.identityProvidersByInstitutionType(institutionType).stream()
                    .map(idp -> (String) idp.get("id"))
                    .collect(Collectors.toSet());
            if (idps.isEmpty()) {
                return List.of();
            }
            effective = new Filter(filter.spEntityId(), filter.idpEntityId(), idps, filter.state());
        }
        if (!scale.aggregated()) {
            return repository.loginsPerBucket(scale, effective, from, to).stream()
                    .map(row -> {
                        Map<String, Object> result = new LinkedHashMap<>();
                        result.put(COUNT, row.count());
                        result.put("time", epoch.format(row.time()));
                        return result;
                    })
                    .toList();
        }
        boolean sp = filter.spEntityId() != null;
        boolean idp = filter.idpEntityId() != null || institutionType != null;
        // the logins of an institution type are summed over its identity providers
        boolean sumPerBucket = institutionType != null && filter.idpEntityId() == null;
        Grouping grouping = Grouping.of(sp, idp);
        List<AggregateRow> rows = repository.aggregates(scale, grouping, effective, from, to, sumPerBucket);
        return toResponse(rows, scale, includeUnique, epoch);
    }

    /** /api/stats/public/login_aggregated */
    public List<Map<String, Object>> loginAggregated(String period, Filter filter, Set<String> groupBy,
                                                     Scale groupByPeriod, boolean includeUnique, Epoch epoch) {
        Scale periodScale = Periods.scale(period);
        Periods.Range range = Periods.range(period);
        Scale scale = groupByPeriod != null ? groupByPeriod : periodScale;
        boolean sp = filter.spEntityId() != null || groupBy.contains(Grouping.SP_ENTITY_ID);
        boolean idp = filter.idpEntityId() != null || groupBy.contains(Grouping.IDP_ENTITY_ID);
        List<AggregateRow> rows = repository.aggregates(scale, Grouping.of(sp, idp), filter, range.from(),
                range.to(), false);
        return toResponse(rows, scale, includeUnique, epoch);
    }

    /**
     * /api/stats/public/unique_login_count: one row with the time of from, or none without logins.
     * <p>
     * A range that is exactly one day, week, month, quarter or year comes from the continuous aggregate, as recent as
     * its last refresh. Any other range is counted on the raw logins.
     */
    public List<Map<String, Object>> uniqueLoginCount(Instant from, Instant to, Filter filter, Epoch epoch) {
        LoginRepository.Counts counts = Periods.exactScale(from, to)
                .flatMap(scale -> aggregatedCounts(scale, from, to, filter))
                // also when the aggregate does not have the period (yet)
                .orElseGet(() -> repository.counts(filter, from, to));
        if (counts.count() == 0) {
            return List.of();
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put(COUNT, counts.count());
        result.put(DISTINCT_COUNT, counts.distinctCount());
        result.put("time", epoch.format(from));
        return List.of(result);
    }

    private Optional<LoginRepository.Counts> aggregatedCounts(Scale scale, Instant from, Instant to, Filter filter) {
        Grouping grouping = Grouping.of(filter.spEntityId() != null, filter.idpEntityId() != null);
        return repository.aggregates(scale, grouping, filter, from, to, false).stream()
                .findFirst()
                .map(row -> new LoginRepository.Counts(row.count(), row.distinctCount()));
    }

    /** Minutes and hours are counted on the raw logins, a long range would read all of them */
    private void validateRange(Scale scale, Instant from, Instant to) {
        Duration max = switch (scale) {
            case MINUTE -> properties.maxRange().minute();
            case HOUR -> properties.maxRange().hour();
            default -> null;
        };
        if (max != null && Duration.between(from, to).compareTo(max) > 0) {
            throw new InvalidInputException(String.format("Invalid range. Must be at most %s hours for scale %s",
                    max.toHours(), scale.lowerCase()));
        }
    }

    /** /api/stats/first_login_time: the providers known in Manage with a first login in [from, to) */
    public List<Map<String, Object>> firstLogins(String provider, Instant from, Instant to) {
        Grouping grouping = providerGrouping(provider);
        return providerDays(provider, repository.firstLogins(grouping, from, to));
    }

    /** /api/stats/last_login_time: the providers known in Manage without logins since before */
    public List<Map<String, Object>> lastLogins(String provider, Instant before) {
        Grouping grouping = providerGrouping(provider);
        return providerDays(provider, repository.lastLogins(grouping, before));
    }

    /** /api/stats/service_providers and identity_providers: all providers with logins, with the Manage metadata */
    public List<Map<String, Object>> providers(String provider) {
        List<Map<String, Object>> manageProviders = "sp".equals(provider) ? manage.serviceProviders() :
                manage.identityProviders();
        Map<Object, Map<String, Object>> byId = new LinkedHashMap<>();
        manageProviders.forEach(p -> byId.putIfAbsent(p.get("id"), p));
        List<String> languages = manage.languages();
        return repository.providers(providerGrouping(provider)).stream()
                .map(entityId -> {
                    Map<String, Object> known = byId.get(entityId);
                    if (known != null) {
                        return known;
                    }
                    Map<String, Object> unknown = new LinkedHashMap<>();
                    unknown.put("id", entityId);
                    unknown.put("state", null);
                    unknown.put("present_in_manage", false);
                    languages.forEach(lang -> unknown.put("name_" + lang, entityId));
                    return unknown;
                })
                .toList();
    }

    private List<Map<String, Object>> providerDays(String provider, List<ProviderDay> days) {
        List<Map<String, Object>> manageProviders = "sp".equals(provider) ? manage.serviceProviders() :
                manage.identityProviders();
        Set<Object> known = manageProviders.stream().map(p -> p.get("id")).collect(Collectors.toSet());
        String column = "sp".equals(provider) ? Grouping.SP_ENTITY_ID : Grouping.IDP_ENTITY_ID;
        return days.stream()
                .filter(day -> known.contains(day.entityId()))
                .map(day -> {
                    ZonedDateTime time = day.time().atZone(ZoneOffset.UTC);
                    Map<String, Object> result = new LinkedHashMap<>();
                    result.put(COUNT, day.count());
                    result.put(DISTINCT_COUNT, day.distinctCount());
                    result.put(column, day.entityId());
                    result.put("month", String.format("%02d", time.getMonthValue()));
                    result.put("quarter", String.valueOf((time.getMonthValue() - 1) / 3 + 1));
                    result.put("time", day.time().toEpochMilli());
                    result.put("year", String.valueOf(time.getYear()));
                    return result;
                })
                .toList();
    }

    private static Grouping providerGrouping(String provider) {
        return "sp".equals(provider) ? Grouping.SP : Grouping.IDP;
    }

    private static List<Map<String, Object>> toResponse(List<AggregateRow> rows, Scale scale, boolean includeUnique,
                                                        Epoch epoch) {
        if (scale == Scale.DAY) {
            return rows.stream().map(row -> {
                Map<String, Object> result = row(row, epoch);
                result.put(COUNT, row.count());
                result.put(DISTINCT_COUNT, row.distinctCount());
                return result;
            }).toList();
        }
        List<Map<String, Object>> result = new ArrayList<>();
        rows.forEach(row -> {
            Map<String, Object> count = row(row, epoch);
            count.put(COUNT, row.count());
            result.add(count);
        });
        if (includeUnique) {
            rows.forEach(row -> {
                Map<String, Object> distinct = row(row, epoch);
                distinct.put(DISTINCT_COUNT, row.distinctCount());
                result.add(distinct);
            });
        }
        return result;
    }

    private static Map<String, Object> row(AggregateRow row, Epoch epoch) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (row.spEntityId() != null) {
            result.put(Grouping.SP_ENTITY_ID, row.spEntityId());
        }
        if (row.idpEntityId() != null) {
            result.put(Grouping.IDP_ENTITY_ID, row.idpEntityId());
        }
        result.put("time", epoch.format(Objects.requireNonNull(row.time())));
        return result;
    }
}
