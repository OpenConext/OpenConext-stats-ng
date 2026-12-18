package stats.api;

import org.junit.jupiter.api.Test;
import stats.AbstractTest;

import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** The tests of the Python server (server/test/api/test_stats.py) with the same seed and expectations */
@SuppressWarnings("unchecked")
class StatsControllerTest extends AbstractTest {

    private static final List<String> NO_RESULTS = List.of("no_results");

    /** A map of key-value pairs, keeps the order for readable assertion messages */
    private static Map<String, Object> m(Object... keyValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put((String) keyValues[i], keyValues[i + 1]);
        }
        return map;
    }

    private static Map<String, String> q(String... keyValues) {
        Map<String, String> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put(keyValues[i], keyValues[i + 1]);
        }
        return map;
    }

    private static long ms(String iso) {
        return Instant.parse(iso).toEpochMilli();
    }

    @Test
    void serviceProviders() throws Exception {
        Object json = stats("service_providers", q());
        assertEquals(List.of(
                m("id", "https://sp/1", "state", "prodaccepted", "manage_id", "2cc71508-1b68-4a3e-b553-f04b6b2a689c",
                        "present_in_manage", true, "name_en", "SP1-en", "name_nl", "SP1-nl", "name_pt", "https://sp/1"),
                m("id", "https://sp/2", "state", "testaccepted", "manage_id", "c9002374-7e5a-4c82-bb36-8c6ae47ed745",
                        "present_in_manage", true, "name_en", "SP2-en", "name_nl", "SP2-nl", "name_pt", "https://sp/2"),
                m("id", "https://sp/3", "state", "prodaccepted", "manage_id", "d4e7de27-c9af-4f80-8d1f-c0832225fa8c",
                        "present_in_manage", true, "name_en", "SP3-en", "name_nl", "SP3-nl", "name_pt", "SP3-pt"),
                m("id", "https://sp/4", "state", null, "present_in_manage", false, "name_en", "https://sp/4",
                        "name_nl", "https://sp/4", "name_pt", "https://sp/4"),
                m("id", "https://sp/5", "state", null, "present_in_manage", false, "name_en", "https://sp/5",
                        "name_nl", "https://sp/5", "name_pt", "https://sp/5")), json);
    }

    @Test
    void identityProviders() throws Exception {
        Object json = stats("identity_providers", q());
        assertEquals(List.of(
                m("id", "https://idp/1", "state", "prodaccepted", "manage_id", "2cc71508-1b68-4a3e-b553-f04b6b2a689c",
                        "present_in_manage", true, "name_en", "IDP1-en", "name_nl", "IDP1-nl", "name_pt",
                        "https://idp/1", "coin:institution_type", "HBO"),
                m("id", "https://idp/2", "state", "testaccepted", "manage_id", "c9002374-7e5a-4c82-bb36-8c6ae47ed745",
                        "present_in_manage", true, "name_en", "IDP2-en", "name_nl", "IDP2-nl", "name_pt",
                        "https://idp/2"),
                m("id", "https://idp/3", "state", null, "present_in_manage", false, "name_en", "https://idp/3",
                        "name_nl", "https://idp/3", "name_pt", "https://idp/3")), json);
    }

    @Test
    void connectedIdentityProviders() throws Exception {
        Object json = perform(get("/api/stats/public/connected_identity_providers"), 200);
        assertEquals(List.of(
                m("id", "https://idp/1", "state", "prodaccepted", "manage_id", "2cc71508-1b68-4a3e-b553-f04b6b2a689c",
                        "present_in_manage", true, "name_en", "IDP1-en", "name_nl", "IDP1-nl", "name_pt",
                        "https://idp/1", "coin:publish_in_edugain", "1", "coin:institution_type", "HBO"),
                m("id", "https://idp/2", "state", "testaccepted", "manage_id", "c9002374-7e5a-4c82-bb36-8c6ae47ed745",
                        "present_in_manage", true, "name_en", "IDP2-en", "name_nl", "IDP2-nl", "name_pt",
                        "https://idp/2", "coin:guest_qualifier", "None")), json);
    }

    @Test
    void firstLoginPeriod() throws Exception {
        Object json = stats("first_login_time", q("period", "2016M5", "provider", "idp"));
        assertEquals(List.of(m("count_user_id", 1, "distinct_count_user_id", 1, "idp_entity_id", "https://idp/1",
                "month", "05", "quarter", "2", "time", 1463356800000L, "year", "2016")), json);
    }

    @Test
    void firstLoginPeriodWithState() throws Exception {
        List<Object> json = (List<Object>) stats("first_login_time",
                q("period", "2016M5", "provider", "idp", "state", "prodaccepted"));
        assertEquals(1, json.size());
    }

    @Test
    void firstLoginFromTo() throws Exception {
        List<Map<String, Object>> json = (List<Map<String, Object>>) stats("first_login_time",
                q("from", "2016-01-01", "to", "2019-01-01", "provider", "sp"));
        assertEquals(Set.of("https://sp/1", "https://sp/2", "https://sp/3"),
                Set.copyOf(json.stream().map(p -> p.get("sp_entity_id")).toList()));
    }

    @Test
    void firstLoginInvalid() throws Exception {
        Map<String, Object> json = (Map<String, Object>) stats("first_login_time", q("period", "bogus"), 500);
        assertEquals("Invalid period bogus. Must match \\d{4}[QMWD]{0,1}\\d{0,3}$", json.get("message"));
        stats("first_login_time", q("from", "2016-08-14"), 500);
        json = (Map<String, Object>) stats("first_login_time", q("period", "2016M5", "provider", "bogus"), 500);
        assertEquals("Must specify provider: ['sp', 'idp']", json.get("message"));
        json = (Map<String, Object>) stats("first_login_time", q("provider", "sp"), 500);
        assertEquals("Must either specify period or from and to", json.get("message"));
    }

    @Test
    void lastLoginTime() throws Exception {
        Object json = stats("last_login_time", q("from", "2018-01-01", "state", "prodaccepted", "provider", "sp"));
        assertEquals(List.of(m("count_user_id", 1, "distinct_count_user_id", 1, "sp_entity_id", "https://sp/1",
                "month", "10", "quarter", "4", "time", 1509235200000L, "year", "2017")), json);
    }

    @Test
    void lastLoginInvalid() throws Exception {
        stats("last_login_time", q(), 500);
        stats("last_login_time", q("period", "2016M1", "from", "2016-08-16", "provider", "bogus"), 500);
    }

    @Test
    void databaseStats() throws Exception {
        List<Map<String, Object>> json = (List<Map<String, Object>>) stats("database_stats", q());
        // the logins, 20 continuous aggregates and the config
        assertEquals(22, json.size());
        Map<String, Object> totalYear = json.stream().filter(e -> "total_users_year".equals(e.get("name")))
                .findFirst().orElseThrow();
        assertEquals(List.of(Map.of("count", 3)), totalYear.get("results"));
        assertEquals("logins", ((Map<String, Object>) json.get(21).get("config")).get("measurement"));
    }

    @Test
    void timeFrameYearNoUniques() throws Exception {
        List<Map<String, Object>> expected = List.of(
                m("count_user_id", 11, "time", "2016-01-01T00:00:00Z"),
                m("count_user_id", 14, "time", "2017-01-01T00:00:00Z"),
                m("count_user_id", 5, "time", "2018-01-01T00:00:00Z"));
        assertEquals(expected, stats("public/login_time_frame",
                q("from", "2014-01-01", "to", "2020-01-01", "scale", "year", "include_unique", "false")));
        // without to (now)
        assertEquals(expected, stats("public/login_time_frame",
                q("from", "2014-01-01", "scale", "year", "include_unique", "false")));
    }

    @Test
    void timeFrameYearMilliseconds() throws Exception {
        assertEquals(List.of(
                        m("count_user_id", 11, "time", 1451606400000L),
                        m("count_user_id", 14, "time", 1483228800000L),
                        m("count_user_id", 5, "time", 1514764800000L)),
                stats("public/login_time_frame",
                        q("from", "2014-01-01", "scale", "year", "include_unique", "false", "epoch", "ms")));
    }

    @Test
    void timeFrameQuarterMilliseconds() throws Exception {
        assertEquals(List.of(
                        m("count_user_id", 6, "time", ms("2016-10-01T00:00:00Z")),
                        m("distinct_count_user_id", 5, "time", ms("2016-10-01T00:00:00Z"))),
                stats("public/login_time_frame",
                        q("from", "2016-10-01", "to", "2017-01-01", "scale", "quarter", "epoch", "ms")));
    }

    @Test
    void timeFrameDay() throws Exception {
        assertEquals(List.of(m("count_user_id", 1, "distinct_count_user_id", 1, "time", "2016-08-09T00:00:00Z")),
                stats("public/login_time_frame", q("from", "2016-08-01", "to", "2016-08-10", "scale", "day")));
    }

    @Test
    void timeFrameQuarter() throws Exception {
        List<Map<String, Object>> json = (List<Map<String, Object>>) stats("public/login_time_frame",
                q("from", "2014-01-01", "to", "2020-01-01", "scale", "quarter"));
        assertEquals(List.of(
                m("count_user_id", 1, "time", "2016-01-01T00:00:00Z"),
                m("count_user_id", 2, "time", "2016-04-01T00:00:00Z"),
                m("count_user_id", 2, "time", "2016-07-01T00:00:00Z"),
                m("count_user_id", 6, "time", "2016-10-01T00:00:00Z"),
                m("count_user_id", 2, "time", "2017-01-01T00:00:00Z"),
                m("count_user_id", 4, "time", "2017-04-01T00:00:00Z"),
                m("count_user_id", 6, "time", "2017-07-01T00:00:00Z"),
                m("count_user_id", 2, "time", "2017-10-01T00:00:00Z"),
                m("count_user_id", 4, "time", "2018-01-01T00:00:00Z"),
                m("count_user_id", 1, "time", "2018-04-01T00:00:00Z"),
                m("distinct_count_user_id", 1, "time", "2016-01-01T00:00:00Z"),
                m("distinct_count_user_id", 2, "time", "2016-04-01T00:00:00Z"),
                m("distinct_count_user_id", 2, "time", "2016-07-01T00:00:00Z"),
                m("distinct_count_user_id", 5, "time", "2016-10-01T00:00:00Z"),
                m("distinct_count_user_id", 2, "time", "2017-01-01T00:00:00Z"),
                m("distinct_count_user_id", 3, "time", "2017-04-01T00:00:00Z"),
                m("distinct_count_user_id", 6, "time", "2017-07-01T00:00:00Z"),
                m("distinct_count_user_id", 2, "time", "2017-10-01T00:00:00Z"),
                m("distinct_count_user_id", 4, "time", "2018-01-01T00:00:00Z"),
                m("distinct_count_user_id", 1, "time", "2018-04-01T00:00:00Z")), json);
    }

    @Test
    void timeFrameMonthMilliseconds() throws Exception {
        assertEquals(List.of(
                        m("count_user_id", 4, "time", 1504224000000L),
                        m("distinct_count_user_id", 4, "time", 1504224000000L)),
                stats("public/login_time_frame",
                        q("from", "2017-08-15", "to", "2017-09-05", "scale", "month", "epoch", "ms")));
    }

    @Test
    void timeFrameMonth() throws Exception {
        List<Map<String, Object>> json = (List<Map<String, Object>>) stats("public/login_time_frame",
                q("from", "2014-01-01", "to", "2020-01-01", "scale", "month", "include_unique", "false"));
        assertEquals(List.of(
                m("count_user_id", 1, "time", "2016-03-01T00:00:00Z"), m("count_user_id", 1, "time", "2016-04-01T00:00:00Z"),
                m("count_user_id", 1, "time", "2016-05-01T00:00:00Z"), m("count_user_id", 1, "time", "2016-07-01T00:00:00Z"),
                m("count_user_id", 1, "time", "2016-08-01T00:00:00Z"), m("count_user_id", 2, "time", "2016-10-01T00:00:00Z"),
                m("count_user_id", 2, "time", "2016-11-01T00:00:00Z"), m("count_user_id", 2, "time", "2016-12-01T00:00:00Z"),
                m("count_user_id", 1, "time", "2017-02-01T00:00:00Z"), m("count_user_id", 1, "time", "2017-03-01T00:00:00Z"),
                m("count_user_id", 2, "time", "2017-04-01T00:00:00Z"), m("count_user_id", 1, "time", "2017-05-01T00:00:00Z"),
                m("count_user_id", 1, "time", "2017-06-01T00:00:00Z"), m("count_user_id", 1, "time", "2017-07-01T00:00:00Z"),
                m("count_user_id", 1, "time", "2017-08-01T00:00:00Z"), m("count_user_id", 4, "time", "2017-09-01T00:00:00Z"),
                m("count_user_id", 2, "time", "2017-10-01T00:00:00Z"), m("count_user_id", 1, "time", "2018-01-01T00:00:00Z"),
                m("count_user_id", 3, "time", "2018-03-01T00:00:00Z"), m("count_user_id", 1, "time", "2018-05-01T00:00:00Z")),
                json);
        assertEquals(30, json.stream().mapToInt(p -> (Integer) p.get("count_user_id")).sum());
    }

    @Test
    void timeFrameQuarterPartialRange() throws Exception {
        assertEquals(List.of(
                        m("count_user_id", 6, "time", "2016-10-01T00:00:00Z"),
                        m("count_user_id", 2, "time", "2017-01-01T00:00:00Z"),
                        m("count_user_id", 4, "time", "2017-04-01T00:00:00Z")),
                stats("public/login_time_frame",
                        q("from", "2016-09-01", "to", "2017-05-20", "scale", "quarter", "include_unique", "false")));
    }

    @Test
    void timeFrameIgnoresGroupBy() throws Exception {
        assertEquals(List.of(m("count_user_id", 2, "time", "2017-01-01T00:00:00Z")),
                stats("public/login_time_frame", q("from", "2017-01-01", "to", "2017-03-31", "scale", "quarter",
                        "group_by", " idp_id, sp_id , bogus", "include_unique", "false")));
    }

    @Test
    void timeFrameMinute() throws Exception {
        List<Map<String, Object>> json = (List<Map<String, Object>>) stats("public/login_time_frame",
                q("from", "2018-05-24", "to", "2018-05-25", "scale", "minute"));
        assertEquals(24 * 60, json.size());
        assertEquals(1, json.stream().filter(p -> (Integer) p.get("count_user_id") > 0).count());
        assertEquals("2018-05-24T00:00:00Z", json.getFirst().get("time"));
    }

    @Test
    void timeFrameHourWithState() throws Exception {
        List<Map<String, Object>> json = (List<Map<String, Object>>) stats("public/login_time_frame",
                q("from", "2018-05-24", "to", "2018-05-25", "scale", "hour", "state", "testaccepted"));
        assertEquals(24, json.size());
        assertEquals(0, json.stream().mapToInt(p -> (Integer) p.get("count_user_id")).sum());
    }

    @Test
    void timeFrameAllScales() throws Exception {
        for (String scale : List.of("minute", "hour", "day", "week", "month", "quarter", "year")) {
            stats("public/login_time_frame", q("from", "2017-01-01", "to", "2017-01-03", "scale", scale));
        }
    }

    @Test
    void timeFrameWeek() throws Exception {
        // 2016-10-13 (Thursday) is in the week of Monday 2016-10-10
        assertEquals(List.of(
                        m("sp_entity_id", "https://sp/2", "count_user_id", 1, "time", "2016-10-10T00:00:00Z"),
                        m("sp_entity_id", "https://sp/2", "distinct_count_user_id", 1, "time", "2016-10-10T00:00:00Z")),
                stats("public/login_time_frame",
                        q("from", "2016-10-01", "to", "2016-10-20", "scale", "week", "sp_id", "https://sp/2")));
    }

    @Test
    void timeFrameScaleInjection() throws Exception {
        for (String payload : List.of("day, eb_logins_tst --", "day,eb_logins_tst", "day; drop table logins", "bogus")) {
            Map<String, Object> json = (Map<String, Object>) perform(get("/api/stats/public/login_time_frame")
                    .queryParam("from", "2014-01-01").queryParam("scale", payload), 500);
            assertFalse(((String) json.get("message")).contains(payload));
            assertEquals("Invalid scale. Must be one of ['minute', 'hour', 'day', 'week', 'month', 'quarter', 'year']",
                    json.get("message"));
        }
    }

    @Test
    void timeFrameInstitutionTypeWithoutIdentityProviders() throws Exception {
        assertEquals(NO_RESULTS, stats("public/login_time_frame",
                q("from", "2014-01-01", "to", "2020-01-01", "scale", "year", "institution_type", "NOPE")));
    }

    @Test
    void timeFrameInstitutionType() throws Exception {
        // only https://idp/1 has institution type HBO
        Map<String, String> query = q("from", "2014-01-01", "to", "2020-01-01", "scale", "day", "include_unique",
                "false");
        Map<String, String> byIdp = new LinkedHashMap<>(query);
        byIdp.put("idp_id", "https://idp/1");
        Map<String, String> byType = new LinkedHashMap<>(query);
        byType.put("institution_type", "HBO");
        List<Map<String, Object>> expected = (List<Map<String, Object>>) stats("public/login_time_frame", byIdp);
        List<Map<String, Object>> json = (List<Map<String, Object>>) stats("public/login_time_frame", byType);
        assertFalse(json.isEmpty());
        assertEquals(expected.stream().map(p -> List.of(p.get("time"), p.get("count_user_id"))).toList(),
                json.stream().map(p -> List.of(p.get("time"), p.get("count_user_id"))).toList());
        // anonymous users may filter on the institution type
        perform(get("/api/stats/public/login_time_frame").queryParam("from", "2014-01-01")
                .queryParam("scale", "year").queryParam("institution_type", "HBO"), 200);
    }

    @Test
    void aggregatedWeek() throws Exception {
        assertEquals(List.of(
                        m("sp_entity_id", "https://sp/2", "idp_entity_id", "https://idp/1", "count_user_id", 1,
                                "time", "2016-10-10T00:00:00Z"),
                        m("sp_entity_id", "https://sp/2", "idp_entity_id", "https://idp/1",
                                "distinct_count_user_id", 1, "time", "2016-10-10T00:00:00Z")),
                stats("public/login_aggregated", q("period", "2016W41", "sp_id", "https://sp/2",
                        "idp_id", "https://idp/1")));
        assertEquals(List.of(
                        m("count_user_id", 2, "time", "2016-11-14T00:00:00Z"),
                        m("distinct_count_user_id", 2, "time", "2016-11-14T00:00:00Z")),
                stats("public/login_aggregated", q("period", "2016W46")));
        assertEquals(NO_RESULTS, stats("public/login_aggregated", q("period", "2017W35")));
    }

    @Test
    void aggregatedDay() throws Exception {
        assertEquals(List.of(m("count_user_id", 1, "distinct_count_user_id", 1, "time", "2016-10-13T00:00:00Z")),
                stats("public/login_aggregated", q("period", "2016D287")));
        assertEquals(List.of(m("sp_entity_id", "https://sp/2", "count_user_id", 1, "distinct_count_user_id", 1,
                        "time", "2016-10-13T00:00:00Z")),
                stats("public/login_aggregated", q("period", "2016D287", "sp_id", "https://sp/2")));
        assertEquals(NO_RESULTS, stats("public/login_aggregated", q("period", "2016D48")));
    }

    @Test
    void aggregatedYear() throws Exception {
        assertEquals(List.of(
                        m("count_user_id", 5, "time", "2018-01-01T00:00:00Z"),
                        m("distinct_count_user_id", 4, "time", "2018-01-01T00:00:00Z")),
                stats("public/login_aggregated", q("period", "2018")));
        assertEquals(List.of(
                        m("count_user_id", 14, "time", "2017-01-01T00:00:00Z"),
                        m("distinct_count_user_id", 9, "time", "2017-01-01T00:00:00Z")),
                stats("public/login_aggregated", q("period", "2017")));
    }

    @Test
    void aggregatedMonth() throws Exception {
        assertEquals(List.of(
                        m("count_user_id", 4, "time", "2017-09-01T00:00:00Z"),
                        m("distinct_count_user_id", 4, "time", "2017-09-01T00:00:00Z")),
                stats("public/login_aggregated", q("period", "2017M9")));
        assertEquals(List.of(
                        m("count_user_id", 4, "time", 1504224000000L),
                        m("distinct_count_user_id", 4, "time", 1504224000000L)),
                stats("public/login_aggregated", q("period", "2017M9", "epoch", "ms")));
        assertEquals(NO_RESULTS, stats("public/login_aggregated", q("period", "2222M9")));
    }

    @Test
    void aggregatedYearGroupByIdp() throws Exception {
        assertEquals(List.of(
                        m("sp_entity_id", "https://sp/1", "idp_entity_id", "https://idp/1", "count_user_id", 1,
                                "time", "2017-01-01T00:00:00Z"),
                        m("sp_entity_id", "https://sp/1", "idp_entity_id", "https://idp/2", "count_user_id", 1,
                                "time", "2017-01-01T00:00:00Z"),
                        m("sp_entity_id", "https://sp/1", "idp_entity_id", "https://idp/1",
                                "distinct_count_user_id", 1, "time", "2017-01-01T00:00:00Z"),
                        m("sp_entity_id", "https://sp/1", "idp_entity_id", "https://idp/2",
                                "distinct_count_user_id", 1, "time", "2017-01-01T00:00:00Z")),
                stats("public/login_aggregated", q("period", "2017", "sp_id", "https://sp/1", "group_by", "idp_id")));
    }

    @Test
    void aggregatedYearGroupBySp() throws Exception {
        List<Map<String, Object>> json = new java.util.ArrayList<>((List<Map<String, Object>>) stats(
                "public/login_aggregated", q("period", "2017", "idp_id", "https://idp/1", "group_by", "sp_id")));
        json.sort(Comparator.comparing(p -> (String) p.get("sp_entity_id")));
        Map<String, Integer> expected = Map.of("https://sp/1", 1, "https://sp/2", 2, "https://sp/3", 2,
                "https://sp/4", 1, "https://sp/5", 1);
        assertEquals(10, json.size());
        json.forEach(p -> {
            Object count = p.containsKey("count_user_id") ? p.get("count_user_id") : p.get("distinct_count_user_id");
            assertEquals(expected.get((String) p.get("sp_entity_id")), count, p.toString());
            assertEquals("https://idp/1", p.get("idp_entity_id"));
            assertEquals("2017-01-01T00:00:00Z", p.get("time"));
        });
    }

    @Test
    void aggregatedYearGroupBySpAndIdp() throws Exception {
        assertEquals(List.of(
                        m("sp_entity_id", "https://sp/1", "idp_entity_id", "https://idp/1", "count_user_id", 1,
                                "time", "2017-01-01T00:00:00Z"),
                        m("sp_entity_id", "https://sp/1", "idp_entity_id", "https://idp/1",
                                "distinct_count_user_id", 1, "time", "2017-01-01T00:00:00Z")),
                stats("public/login_aggregated", q("period", "2017", "idp_id", "https://idp/1",
                        "sp_id", "https://sp/1", "group_by", "sp_id,idp_id")));
    }

    @Test
    void aggregatedGroupByPeriod() throws Exception {
        List<Map<String, Object>> json = (List<Map<String, Object>>) stats("public/login_aggregated",
                q("period", "2017", "group_by", "sp_id,idp_id", "group_by_period", "month", "include_unique",
                        "false"));
        assertEquals(14, json.stream().mapToInt(p -> (Integer) p.get("count_user_id")).sum());
        assertTrue(json.stream().allMatch(p -> p.containsKey("sp_entity_id") && p.containsKey("idp_entity_id")));
        stats("public/login_aggregated", q("period", "2017", "group_by", "sp_id", "group_by_period", "month"), 500);
        stats("public/login_aggregated", q("period", "2017", "group_by", "sp_id,idp_id", "group_by_period",
                "year"), 500);
    }

    @Test
    void aggregatedState() throws Exception {
        assertEquals(List.of(
                        m("count_user_id", 6, "time", "2017-01-01T00:00:00Z"),
                        m("distinct_count_user_id", 5, "time", "2017-01-01T00:00:00Z")),
                stats("public/login_aggregated", q("period", "2017", "state", "testaccepted")));
        assertEquals(List.of(
                        m("count_user_id", 8, "time", "2017-01-01T00:00:00Z"),
                        m("distinct_count_user_id", 7, "time", "2017-01-01T00:00:00Z")),
                stats("public/login_aggregated", q("period", "2017", "state", "prodaccepted")));
    }

    @Test
    void aggregatedNotPublic() throws Exception {
        for (String forbidden : List.of("idp_id", "sp_id", "group_by")) {
            perform(get("/api/stats/public/login_aggregated").queryParam("period", "2017")
                    .queryParam(forbidden, "idp_id"), 401);
        }
        perform(get("/api/stats/public/login_aggregated").queryParam("period", "2017"), 401);
    }

    @Test
    void publicEndpointsMayNotFilterOnProviders() throws Exception {
        Map<String, Object> json = (Map<String, Object>) perform(get("/api/stats/public/login_time_frame")
                .queryParam("from", "2017-01-01").queryParam("sp_id", "https://sp/1"), 401);
        assertEquals("Forbidden", json.get("message"));
        perform(get("/api/stats/public/unique_login_count")
                .queryParam("from", "2017-01-01").queryParam("idp_id", "https://idp/1"), 401);
    }

    @Test
    void aggregatedInvalid() throws Exception {
        stats("public/login_aggregated", q(), 500);
        Map<String, Object> json = (Map<String, Object>) stats("public/login_aggregated", q("period", "xxxx1"), 500);
        assertEquals("Invalid period xxxx1. Must match \\d{4}[QMWD]{0,1}\\d{0,3}$", json.get("message"));
        stats("public/login_aggregated", q("period", "2017M13"), 500);
        stats("public/login_aggregated", q("period", "2017Q"), 500);
    }

    @Test
    void uniqueLoginCount() throws Exception {
        assertEquals(List.of(m("count_user_id", 2, "distinct_count_user_id", 2, "time", "2016-07-17T22:11:30Z")),
                stats("public/unique_login_count", q("from", "1468793490", "to", "1506372026",
                        "idp_id", "https://idp/1", "sp_id", "https://sp/2", "state", "prodaccepted")));
        assertEquals(NO_RESULTS, stats("public/unique_login_count", q("from", "2010-01-01", "to", "2011-01-01")));
    }

    @Test
    void loginAnimated() throws Exception {
        List<Map<String, Object>> json = (List<Map<String, Object>>) stats("public/login_animated",
                q("group_by", "idp_id"));
        assertEquals(25, json.size());
        assertTrue(json.getFirst().containsKey("idp_entity_id"));
    }

    @Test
    void adminRequiresWriteScope() throws Exception {
        perform(put("/api/stats/admin/reinitialize_unique_week_cq"), 401);
        perform(put("/api/stats/admin/reinitialize_unique_week_cq")
                .header("Authorization", DASHBOARD), 401);
        // a logged in GUI user is not allowed either
        Map<String, Object> json = (Map<String, Object>) perform(put("/api/stats/admin/reinitialize_unique_week_cq")
                .with(oidcLogin()), 401);
        assertEquals("No write access for user", json.get("message"));
    }

    @Test
    void adminRefresh() throws Exception {
        for (String path : List.of("reinitialize_unique_week_cq", "restart_reinitialize_measurements_and_cq",
                "reinitialize_measurements_and_cq")) {
            Map<String, Object> json = (Map<String, Object>) perform(put("/api/stats/admin/" + path)
                    .header("Authorization", SYSADMIN), 200);
            assertTrue(((String) json.get("result")).contains("is started"));
        }
        // still the same results after recomputing everything
        assertEquals(List.of(
                        m("count_user_id", 5, "time", "2018-01-01T00:00:00Z"),
                        m("distinct_count_user_id", 4, "time", "2018-01-01T00:00:00Z")),
                stats("public/login_aggregated", q("period", "2018")));
    }

    @Test
    void trailingSlash() throws Exception {
        perform(get("/api/stats/service_providers/").header("Authorization", DASHBOARD), 200);
    }
}
