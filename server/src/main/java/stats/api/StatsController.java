package stats.api;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import stats.manage.Manage;
import stats.repository.Filter;
import stats.repository.Grouping;
import stats.repository.LoginRepository;
import stats.repository.ProviderState;
import stats.security.Authorization;
import stats.service.RefreshService;
import stats.service.StatsService;
import stats.time.Epoch;
import stats.time.Periods;
import stats.time.Scale;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The statistics API of the Python server, same paths, parameters and responses. An empty result is
 * ["no_results"]. The public endpoints may only filter or group on providers for logged in users and API users.
 */
@RestController
@RequestMapping("/api/stats")
public class StatsController {

    static final List<String> NO_RESULTS = List.of("no_results");
    private static final List<String> VALID_GROUP_BY = List.of("idp_id", "sp_id");
    private static final List<String> VALID_PROVIDER = List.of("sp", "idp");

    private final StatsService statsService;
    private final RefreshService refreshService;
    private final LoginRepository repository;
    private final Manage manage;

    public StatsController(StatsService statsService, RefreshService refreshService, LoginRepository repository,
                           Manage manage) {
        this.statsService = statsService;
        this.refreshService = refreshService;
        this.repository = repository;
        this.manage = manage;
    }

    @GetMapping("/public/login_time_frame")
    public ResponseEntity<Object> loginTimeFrame(HttpServletRequest request,
                                                 @RequestParam Map<String, String> params) {
        Instant from = Periods.parseDate("from", params.get("from"), true, null);
        Instant to = Periods.parseDate("to", params.get("to"), false, null);
        Scale scale = Scale.parse(params.getOrDefault("scale", "day"), Scale.TIME_FRAME_SCALES,
                "Invalid scale. Must be one of " + Scale.pythonList(Scale.TIME_FRAME_SCALES));
        Options options = options(request, params, false);
        return results(statsService.loginTimeFrame(from, to, scale, options.filter(), options.institutionType(),
                options.includeUnique(), options.epoch()));
    }

    @GetMapping("/public/unique_login_count")
    public ResponseEntity<Object> uniqueLoginCount(HttpServletRequest request,
                                                   @RequestParam Map<String, String> params) {
        Instant from = Periods.parseDate("from", params.get("from"), true, null);
        Instant to = Periods.parseDate("to", params.get("to"), false, null);
        Options options = options(request, params, false);
        return results(statsService.uniqueLoginCount(from, to, options.filter(), options.epoch()));
    }

    @GetMapping("/public/login_aggregated")
    public ResponseEntity<Object> loginAggregated(HttpServletRequest request,
                                                  @RequestParam Map<String, String> params) {
        String period = params.getOrDefault("period", "");
        Periods.validatePeriod(period);
        Options options = options(request, params, true);
        return results(statsService.loginAggregated(period, options.filter(), options.groupBy(),
                options.groupByPeriod(), options.includeUnique(), options.epoch()));
    }

    /** Mock data for the high scores animation of the old GUI, as in the Python server */
    @GetMapping("/public/login_animated")
    public List<Map<String, Object>> loginAnimated(@RequestParam(name = "group_by", required = false) String groupBy) {
        boolean idp = "idp_id".equals(groupBy);
        String key = idp ? Grouping.IDP_ENTITY_ID : Grouping.SP_ENTITY_ID;
        String providers = idp ? "identity providers" : "sp_entity_id";
        List<Map<String, Object>> result = new ArrayList<>();
        for (int i = 0; i < 25; i++) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put(key, "average name of " + providers + " is long " + i);
            row.put("count_user_id", ThreadLocalRandom.current().nextInt(1, 26));
            result.add(row);
        }
        return result;
    }

    @GetMapping("/public/connected_identity_providers")
    public List<Map<String, Object>> connectedIdentityProviders() {
        return manage.connectedIdentityProviders();
    }

    @GetMapping("/first_login_time")
    public List<Map<String, Object>> firstLoginTime(@RequestParam Map<String, String> params) {
        String period = params.get("period");
        if (period != null && !period.isEmpty()) {
            Periods.validatePeriod(period);
        }
        boolean hasPeriod = period != null && !period.isEmpty();
        Instant from = Periods.parseDate("from", params.get("from"), !hasPeriod,
                "Must either specify period or from and to");
        Instant to = Periods.parseDate("to", params.get("to"), false, null);
        Periods.Range range = hasPeriod ? Periods.range(period) : new Periods.Range(from, to);
        return statsService.firstLogins(provider(params), range.from(), range.to());
    }

    @GetMapping("/last_login_time")
    public List<Map<String, Object>> lastLoginTime(@RequestParam Map<String, String> params) {
        Instant from = Periods.parseDate("from", params.get("from"), true, null);
        return statsService.lastLogins(provider(params), from);
    }

    @GetMapping("/service_providers")
    public List<Map<String, Object>> serviceProviders() {
        return statsService.providers("sp");
    }

    @GetMapping("/identity_providers")
    public List<Map<String, Object>> identityProviders() {
        return statsService.providers("idp");
    }

    /** The number of rows of the logins and of every continuous aggregate (were the InfluxDB measurements) */
    @GetMapping("/database_stats")
    public List<Map<String, Object>> databaseStats() {
        List<Map<String, Object>> result = new ArrayList<>();
        repository.relationCounts().forEach(relation -> {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("name", relation.name());
            entry.put("results", List.of(Map.of("count", relation.count())));
            result.add(entry);
        });
        result.add(Map.of("config", Map.of("database", repository.databaseName(), "measurement", "logins")));
        return result;
    }

    /** Recompute every continuous aggregate completely */
    @PutMapping("/admin/reinitialize_measurements_and_cq")
    public Map<String, String> reinitialize() {
        refreshService.refresh("reinitializing the continuous aggregates", view -> true, true);
        return Map.of("result",
                "Reinitialize_measurements_and_cq is started. Check the log files for progress");
    }

    /** Refresh the changed buckets of every continuous aggregate */
    @PutMapping("/admin/restart_reinitialize_measurements_and_cq")
    public Map<String, String> restartReinitialize() {
        refreshService.refresh("refreshing the continuous aggregates", view -> true, false);
        return Map.of("result",
                "Restart reinitialize_measurements_and_cq is started. Check the log files for progress");
    }

    /** Recompute the week continuous aggregates completely */
    @PutMapping("/admin/reinitialize_unique_week_cq")
    public Map<String, String> reinitializeUniqueWeek() {
        refreshService.refresh("reinitializing the week continuous aggregates", view -> view.endsWith("_week"), true);
        return Map.of("result", "Reinitialize_unique_week_cq is started. Check the log files for progress");
    }

    private static String provider(Map<String, String> params) {
        String provider = params.get("provider");
        if (provider == null || !VALID_PROVIDER.contains(provider)) {
            throw new InvalidInputException("Must specify provider: " + Scale.pythonList(VALID_PROVIDER));
        }
        return provider;
    }

    private static ResponseEntity<Object> results(List<Map<String, Object>> results) {
        return ResponseEntity.ok(results.isEmpty() ? NO_RESULTS : results);
    }

    record Options(Filter filter, Set<String> groupBy, Scale groupByPeriod, boolean includeUnique,
                   String institutionType, Epoch epoch) {
    }

    /** The common parameters, the _options of the Python server */
    private static Options options(HttpServletRequest request, Map<String, String> params, boolean includeGroupBy) {
        Set<String> groupBy = new LinkedHashSet<>();
        if (includeGroupBy) {
            Arrays.stream(params.getOrDefault("group_by", "").split(","))
                    .map(String::trim)
                    .filter(VALID_GROUP_BY::contains)
                    .map(g -> g.equals("sp_id") ? Grouping.SP_ENTITY_ID : Grouping.IDP_ENTITY_ID)
                    .forEach(groupBy::add);
        }
        boolean includeUnique = "true".equalsIgnoreCase(params.getOrDefault("include_unique", "true"));
        Scale groupByPeriod = null;
        String groupByPeriodParam = params.get("group_by_period");
        if (groupByPeriodParam != null && !groupByPeriodParam.isEmpty()) {
            groupByPeriod = Scale.parse(groupByPeriodParam, Scale.PERIOD_SCALES, String.format(
                    "Invalid group_by_period %s. Must be on off %s", groupByPeriodParam,
                    Scale.pythonList(Scale.PERIOD_SCALES)));
            if (groupBy.size() != 2) {
                throw new InvalidInputException(String.format(
                        "Group_by_period %s must be combined with 2 group_by arg", groupByPeriodParam));
            }
        }
        String sp = emptyToNull(params.get("sp_id"));
        String idp = emptyToNull(params.get("idp_id"));
        if (!Authorization.isAuthenticated() && (sp != null || idp != null || !groupBy.isEmpty())) {
            throw new UnauthorizedException("Forbidden");
        }
        Filter filter = new Filter(sp, idp, null, ProviderState.of(params.get("state")));
        return new Options(filter, groupBy, groupByPeriod, includeUnique,
                emptyToNull(params.get("institution_type")), Epoch.of(params.get("epoch")));
    }

    private static String emptyToNull(String value) {
        return value == null || value.isEmpty() ? null : value;
    }
}
