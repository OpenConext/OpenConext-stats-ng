-- Continuous aggregates, the replacement of the InfluxDB continuous queries.
--
-- One continuous aggregate for every combination of
--   grouping: sp_idp (per SP and IdP), sp (per SP), idp (per IdP), total
--   period:   day, week (starting on Monday, as ISO weeks), month, quarter, year
-- named <grouping>_users_<period>, like the InfluxDB measurements were.
--
-- Unique users can not be summed from smaller periods or groupings, so every aggregate counts them with
-- count(DISTINCT user_id) on the logins hypertable. The provider state is not a grouping column: it is a filter,
-- so one aggregate has the totals for all states and for prodaccepted (_pa) and testaccepted (_ta). A user that
-- logs in to SPs in both states is counted once in the total.
--
-- The aggregates are created WITH NO DATA (allowed in the transaction of the migration); the refresh policies
-- materialize them, including the current, unfinished bucket (end_offset NULL). A refresh only recomputes the
-- buckets that were changed (TimescaleDB keeps an invalidation log), so logins that are imported afterwards for
-- the past are picked up by the next run of the policy as well.
--
-- Generated: one block per aggregate, keep them identical except for the bucket and the grouping columns.

CREATE MATERIALIZED VIEW sp_idp_users_day
    WITH (timescaledb.continuous, timescaledb.materialized_only = true) AS
SELECT time_bucket(INTERVAL '1 day', time) AS bucket,
       sp_entity_id,
       idp_entity_id,
       count(*)                                                        AS count_user_id,
       count(*) FILTER (WHERE state = 'prodaccepted')                  AS count_user_id_pa,
       count(*) FILTER (WHERE state = 'testaccepted')                  AS count_user_id_ta,
       count(DISTINCT user_id)                                         AS distinct_count_user_id,
       count(DISTINCT user_id) FILTER (WHERE state = 'prodaccepted')   AS distinct_count_user_id_pa,
       count(DISTINCT user_id) FILTER (WHERE state = 'testaccepted')   AS distinct_count_user_id_ta
FROM logins
GROUP BY bucket, sp_entity_id, idp_entity_id
WITH NO DATA;

SELECT add_continuous_aggregate_policy('sp_idp_users_day', start_offset => NULL, end_offset => NULL,
                                       schedule_interval => INTERVAL '30 minutes');

CREATE MATERIALIZED VIEW sp_idp_users_week
    WITH (timescaledb.continuous, timescaledb.materialized_only = true) AS
SELECT time_bucket(INTERVAL '1 week', time) AS bucket,
       sp_entity_id,
       idp_entity_id,
       count(*)                                                        AS count_user_id,
       count(*) FILTER (WHERE state = 'prodaccepted')                  AS count_user_id_pa,
       count(*) FILTER (WHERE state = 'testaccepted')                  AS count_user_id_ta,
       count(DISTINCT user_id)                                         AS distinct_count_user_id,
       count(DISTINCT user_id) FILTER (WHERE state = 'prodaccepted')   AS distinct_count_user_id_pa,
       count(DISTINCT user_id) FILTER (WHERE state = 'testaccepted')   AS distinct_count_user_id_ta
FROM logins
GROUP BY bucket, sp_entity_id, idp_entity_id
WITH NO DATA;

SELECT add_continuous_aggregate_policy('sp_idp_users_week', start_offset => NULL, end_offset => NULL,
                                       schedule_interval => INTERVAL '1 hour');

CREATE MATERIALIZED VIEW sp_idp_users_month
    WITH (timescaledb.continuous, timescaledb.materialized_only = true) AS
SELECT time_bucket(INTERVAL '1 month', time) AS bucket,
       sp_entity_id,
       idp_entity_id,
       count(*)                                                        AS count_user_id,
       count(*) FILTER (WHERE state = 'prodaccepted')                  AS count_user_id_pa,
       count(*) FILTER (WHERE state = 'testaccepted')                  AS count_user_id_ta,
       count(DISTINCT user_id)                                         AS distinct_count_user_id,
       count(DISTINCT user_id) FILTER (WHERE state = 'prodaccepted')   AS distinct_count_user_id_pa,
       count(DISTINCT user_id) FILTER (WHERE state = 'testaccepted')   AS distinct_count_user_id_ta
FROM logins
GROUP BY bucket, sp_entity_id, idp_entity_id
WITH NO DATA;

SELECT add_continuous_aggregate_policy('sp_idp_users_month', start_offset => NULL, end_offset => NULL,
                                       schedule_interval => INTERVAL '6 hours');

CREATE MATERIALIZED VIEW sp_idp_users_quarter
    WITH (timescaledb.continuous, timescaledb.materialized_only = true) AS
SELECT time_bucket(INTERVAL '3 months', time) AS bucket,
       sp_entity_id,
       idp_entity_id,
       count(*)                                                        AS count_user_id,
       count(*) FILTER (WHERE state = 'prodaccepted')                  AS count_user_id_pa,
       count(*) FILTER (WHERE state = 'testaccepted')                  AS count_user_id_ta,
       count(DISTINCT user_id)                                         AS distinct_count_user_id,
       count(DISTINCT user_id) FILTER (WHERE state = 'prodaccepted')   AS distinct_count_user_id_pa,
       count(DISTINCT user_id) FILTER (WHERE state = 'testaccepted')   AS distinct_count_user_id_ta
FROM logins
GROUP BY bucket, sp_entity_id, idp_entity_id
WITH NO DATA;

SELECT add_continuous_aggregate_policy('sp_idp_users_quarter', start_offset => NULL, end_offset => NULL,
                                       schedule_interval => INTERVAL '1 day');

CREATE MATERIALIZED VIEW sp_idp_users_year
    WITH (timescaledb.continuous, timescaledb.materialized_only = true) AS
SELECT time_bucket(INTERVAL '1 year', time) AS bucket,
       sp_entity_id,
       idp_entity_id,
       count(*)                                                        AS count_user_id,
       count(*) FILTER (WHERE state = 'prodaccepted')                  AS count_user_id_pa,
       count(*) FILTER (WHERE state = 'testaccepted')                  AS count_user_id_ta,
       count(DISTINCT user_id)                                         AS distinct_count_user_id,
       count(DISTINCT user_id) FILTER (WHERE state = 'prodaccepted')   AS distinct_count_user_id_pa,
       count(DISTINCT user_id) FILTER (WHERE state = 'testaccepted')   AS distinct_count_user_id_ta
FROM logins
GROUP BY bucket, sp_entity_id, idp_entity_id
WITH NO DATA;

SELECT add_continuous_aggregate_policy('sp_idp_users_year', start_offset => NULL, end_offset => NULL,
                                       schedule_interval => INTERVAL '1 day');

CREATE MATERIALIZED VIEW sp_users_day
    WITH (timescaledb.continuous, timescaledb.materialized_only = true) AS
SELECT time_bucket(INTERVAL '1 day', time) AS bucket,
       sp_entity_id,
       count(*)                                                        AS count_user_id,
       count(*) FILTER (WHERE state = 'prodaccepted')                  AS count_user_id_pa,
       count(*) FILTER (WHERE state = 'testaccepted')                  AS count_user_id_ta,
       count(DISTINCT user_id)                                         AS distinct_count_user_id,
       count(DISTINCT user_id) FILTER (WHERE state = 'prodaccepted')   AS distinct_count_user_id_pa,
       count(DISTINCT user_id) FILTER (WHERE state = 'testaccepted')   AS distinct_count_user_id_ta
FROM logins
GROUP BY bucket, sp_entity_id
WITH NO DATA;

SELECT add_continuous_aggregate_policy('sp_users_day', start_offset => NULL, end_offset => NULL,
                                       schedule_interval => INTERVAL '30 minutes');

CREATE MATERIALIZED VIEW sp_users_week
    WITH (timescaledb.continuous, timescaledb.materialized_only = true) AS
SELECT time_bucket(INTERVAL '1 week', time) AS bucket,
       sp_entity_id,
       count(*)                                                        AS count_user_id,
       count(*) FILTER (WHERE state = 'prodaccepted')                  AS count_user_id_pa,
       count(*) FILTER (WHERE state = 'testaccepted')                  AS count_user_id_ta,
       count(DISTINCT user_id)                                         AS distinct_count_user_id,
       count(DISTINCT user_id) FILTER (WHERE state = 'prodaccepted')   AS distinct_count_user_id_pa,
       count(DISTINCT user_id) FILTER (WHERE state = 'testaccepted')   AS distinct_count_user_id_ta
FROM logins
GROUP BY bucket, sp_entity_id
WITH NO DATA;

SELECT add_continuous_aggregate_policy('sp_users_week', start_offset => NULL, end_offset => NULL,
                                       schedule_interval => INTERVAL '1 hour');

CREATE MATERIALIZED VIEW sp_users_month
    WITH (timescaledb.continuous, timescaledb.materialized_only = true) AS
SELECT time_bucket(INTERVAL '1 month', time) AS bucket,
       sp_entity_id,
       count(*)                                                        AS count_user_id,
       count(*) FILTER (WHERE state = 'prodaccepted')                  AS count_user_id_pa,
       count(*) FILTER (WHERE state = 'testaccepted')                  AS count_user_id_ta,
       count(DISTINCT user_id)                                         AS distinct_count_user_id,
       count(DISTINCT user_id) FILTER (WHERE state = 'prodaccepted')   AS distinct_count_user_id_pa,
       count(DISTINCT user_id) FILTER (WHERE state = 'testaccepted')   AS distinct_count_user_id_ta
FROM logins
GROUP BY bucket, sp_entity_id
WITH NO DATA;

SELECT add_continuous_aggregate_policy('sp_users_month', start_offset => NULL, end_offset => NULL,
                                       schedule_interval => INTERVAL '6 hours');

CREATE MATERIALIZED VIEW sp_users_quarter
    WITH (timescaledb.continuous, timescaledb.materialized_only = true) AS
SELECT time_bucket(INTERVAL '3 months', time) AS bucket,
       sp_entity_id,
       count(*)                                                        AS count_user_id,
       count(*) FILTER (WHERE state = 'prodaccepted')                  AS count_user_id_pa,
       count(*) FILTER (WHERE state = 'testaccepted')                  AS count_user_id_ta,
       count(DISTINCT user_id)                                         AS distinct_count_user_id,
       count(DISTINCT user_id) FILTER (WHERE state = 'prodaccepted')   AS distinct_count_user_id_pa,
       count(DISTINCT user_id) FILTER (WHERE state = 'testaccepted')   AS distinct_count_user_id_ta
FROM logins
GROUP BY bucket, sp_entity_id
WITH NO DATA;

SELECT add_continuous_aggregate_policy('sp_users_quarter', start_offset => NULL, end_offset => NULL,
                                       schedule_interval => INTERVAL '1 day');

CREATE MATERIALIZED VIEW sp_users_year
    WITH (timescaledb.continuous, timescaledb.materialized_only = true) AS
SELECT time_bucket(INTERVAL '1 year', time) AS bucket,
       sp_entity_id,
       count(*)                                                        AS count_user_id,
       count(*) FILTER (WHERE state = 'prodaccepted')                  AS count_user_id_pa,
       count(*) FILTER (WHERE state = 'testaccepted')                  AS count_user_id_ta,
       count(DISTINCT user_id)                                         AS distinct_count_user_id,
       count(DISTINCT user_id) FILTER (WHERE state = 'prodaccepted')   AS distinct_count_user_id_pa,
       count(DISTINCT user_id) FILTER (WHERE state = 'testaccepted')   AS distinct_count_user_id_ta
FROM logins
GROUP BY bucket, sp_entity_id
WITH NO DATA;

SELECT add_continuous_aggregate_policy('sp_users_year', start_offset => NULL, end_offset => NULL,
                                       schedule_interval => INTERVAL '1 day');

CREATE MATERIALIZED VIEW idp_users_day
    WITH (timescaledb.continuous, timescaledb.materialized_only = true) AS
SELECT time_bucket(INTERVAL '1 day', time) AS bucket,
       idp_entity_id,
       count(*)                                                        AS count_user_id,
       count(*) FILTER (WHERE state = 'prodaccepted')                  AS count_user_id_pa,
       count(*) FILTER (WHERE state = 'testaccepted')                  AS count_user_id_ta,
       count(DISTINCT user_id)                                         AS distinct_count_user_id,
       count(DISTINCT user_id) FILTER (WHERE state = 'prodaccepted')   AS distinct_count_user_id_pa,
       count(DISTINCT user_id) FILTER (WHERE state = 'testaccepted')   AS distinct_count_user_id_ta
FROM logins
GROUP BY bucket, idp_entity_id
WITH NO DATA;

SELECT add_continuous_aggregate_policy('idp_users_day', start_offset => NULL, end_offset => NULL,
                                       schedule_interval => INTERVAL '30 minutes');

CREATE MATERIALIZED VIEW idp_users_week
    WITH (timescaledb.continuous, timescaledb.materialized_only = true) AS
SELECT time_bucket(INTERVAL '1 week', time) AS bucket,
       idp_entity_id,
       count(*)                                                        AS count_user_id,
       count(*) FILTER (WHERE state = 'prodaccepted')                  AS count_user_id_pa,
       count(*) FILTER (WHERE state = 'testaccepted')                  AS count_user_id_ta,
       count(DISTINCT user_id)                                         AS distinct_count_user_id,
       count(DISTINCT user_id) FILTER (WHERE state = 'prodaccepted')   AS distinct_count_user_id_pa,
       count(DISTINCT user_id) FILTER (WHERE state = 'testaccepted')   AS distinct_count_user_id_ta
FROM logins
GROUP BY bucket, idp_entity_id
WITH NO DATA;

SELECT add_continuous_aggregate_policy('idp_users_week', start_offset => NULL, end_offset => NULL,
                                       schedule_interval => INTERVAL '1 hour');

CREATE MATERIALIZED VIEW idp_users_month
    WITH (timescaledb.continuous, timescaledb.materialized_only = true) AS
SELECT time_bucket(INTERVAL '1 month', time) AS bucket,
       idp_entity_id,
       count(*)                                                        AS count_user_id,
       count(*) FILTER (WHERE state = 'prodaccepted')                  AS count_user_id_pa,
       count(*) FILTER (WHERE state = 'testaccepted')                  AS count_user_id_ta,
       count(DISTINCT user_id)                                         AS distinct_count_user_id,
       count(DISTINCT user_id) FILTER (WHERE state = 'prodaccepted')   AS distinct_count_user_id_pa,
       count(DISTINCT user_id) FILTER (WHERE state = 'testaccepted')   AS distinct_count_user_id_ta
FROM logins
GROUP BY bucket, idp_entity_id
WITH NO DATA;

SELECT add_continuous_aggregate_policy('idp_users_month', start_offset => NULL, end_offset => NULL,
                                       schedule_interval => INTERVAL '6 hours');

CREATE MATERIALIZED VIEW idp_users_quarter
    WITH (timescaledb.continuous, timescaledb.materialized_only = true) AS
SELECT time_bucket(INTERVAL '3 months', time) AS bucket,
       idp_entity_id,
       count(*)                                                        AS count_user_id,
       count(*) FILTER (WHERE state = 'prodaccepted')                  AS count_user_id_pa,
       count(*) FILTER (WHERE state = 'testaccepted')                  AS count_user_id_ta,
       count(DISTINCT user_id)                                         AS distinct_count_user_id,
       count(DISTINCT user_id) FILTER (WHERE state = 'prodaccepted')   AS distinct_count_user_id_pa,
       count(DISTINCT user_id) FILTER (WHERE state = 'testaccepted')   AS distinct_count_user_id_ta
FROM logins
GROUP BY bucket, idp_entity_id
WITH NO DATA;

SELECT add_continuous_aggregate_policy('idp_users_quarter', start_offset => NULL, end_offset => NULL,
                                       schedule_interval => INTERVAL '1 day');

CREATE MATERIALIZED VIEW idp_users_year
    WITH (timescaledb.continuous, timescaledb.materialized_only = true) AS
SELECT time_bucket(INTERVAL '1 year', time) AS bucket,
       idp_entity_id,
       count(*)                                                        AS count_user_id,
       count(*) FILTER (WHERE state = 'prodaccepted')                  AS count_user_id_pa,
       count(*) FILTER (WHERE state = 'testaccepted')                  AS count_user_id_ta,
       count(DISTINCT user_id)                                         AS distinct_count_user_id,
       count(DISTINCT user_id) FILTER (WHERE state = 'prodaccepted')   AS distinct_count_user_id_pa,
       count(DISTINCT user_id) FILTER (WHERE state = 'testaccepted')   AS distinct_count_user_id_ta
FROM logins
GROUP BY bucket, idp_entity_id
WITH NO DATA;

SELECT add_continuous_aggregate_policy('idp_users_year', start_offset => NULL, end_offset => NULL,
                                       schedule_interval => INTERVAL '1 day');

CREATE MATERIALIZED VIEW total_users_day
    WITH (timescaledb.continuous, timescaledb.materialized_only = true) AS
SELECT time_bucket(INTERVAL '1 day', time) AS bucket,
       count(*)                                                        AS count_user_id,
       count(*) FILTER (WHERE state = 'prodaccepted')                  AS count_user_id_pa,
       count(*) FILTER (WHERE state = 'testaccepted')                  AS count_user_id_ta,
       count(DISTINCT user_id)                                         AS distinct_count_user_id,
       count(DISTINCT user_id) FILTER (WHERE state = 'prodaccepted')   AS distinct_count_user_id_pa,
       count(DISTINCT user_id) FILTER (WHERE state = 'testaccepted')   AS distinct_count_user_id_ta
FROM logins
GROUP BY bucket
WITH NO DATA;

SELECT add_continuous_aggregate_policy('total_users_day', start_offset => NULL, end_offset => NULL,
                                       schedule_interval => INTERVAL '30 minutes');

CREATE MATERIALIZED VIEW total_users_week
    WITH (timescaledb.continuous, timescaledb.materialized_only = true) AS
SELECT time_bucket(INTERVAL '1 week', time) AS bucket,
       count(*)                                                        AS count_user_id,
       count(*) FILTER (WHERE state = 'prodaccepted')                  AS count_user_id_pa,
       count(*) FILTER (WHERE state = 'testaccepted')                  AS count_user_id_ta,
       count(DISTINCT user_id)                                         AS distinct_count_user_id,
       count(DISTINCT user_id) FILTER (WHERE state = 'prodaccepted')   AS distinct_count_user_id_pa,
       count(DISTINCT user_id) FILTER (WHERE state = 'testaccepted')   AS distinct_count_user_id_ta
FROM logins
GROUP BY bucket
WITH NO DATA;

SELECT add_continuous_aggregate_policy('total_users_week', start_offset => NULL, end_offset => NULL,
                                       schedule_interval => INTERVAL '1 hour');

CREATE MATERIALIZED VIEW total_users_month
    WITH (timescaledb.continuous, timescaledb.materialized_only = true) AS
SELECT time_bucket(INTERVAL '1 month', time) AS bucket,
       count(*)                                                        AS count_user_id,
       count(*) FILTER (WHERE state = 'prodaccepted')                  AS count_user_id_pa,
       count(*) FILTER (WHERE state = 'testaccepted')                  AS count_user_id_ta,
       count(DISTINCT user_id)                                         AS distinct_count_user_id,
       count(DISTINCT user_id) FILTER (WHERE state = 'prodaccepted')   AS distinct_count_user_id_pa,
       count(DISTINCT user_id) FILTER (WHERE state = 'testaccepted')   AS distinct_count_user_id_ta
FROM logins
GROUP BY bucket
WITH NO DATA;

SELECT add_continuous_aggregate_policy('total_users_month', start_offset => NULL, end_offset => NULL,
                                       schedule_interval => INTERVAL '6 hours');

CREATE MATERIALIZED VIEW total_users_quarter
    WITH (timescaledb.continuous, timescaledb.materialized_only = true) AS
SELECT time_bucket(INTERVAL '3 months', time) AS bucket,
       count(*)                                                        AS count_user_id,
       count(*) FILTER (WHERE state = 'prodaccepted')                  AS count_user_id_pa,
       count(*) FILTER (WHERE state = 'testaccepted')                  AS count_user_id_ta,
       count(DISTINCT user_id)                                         AS distinct_count_user_id,
       count(DISTINCT user_id) FILTER (WHERE state = 'prodaccepted')   AS distinct_count_user_id_pa,
       count(DISTINCT user_id) FILTER (WHERE state = 'testaccepted')   AS distinct_count_user_id_ta
FROM logins
GROUP BY bucket
WITH NO DATA;

SELECT add_continuous_aggregate_policy('total_users_quarter', start_offset => NULL, end_offset => NULL,
                                       schedule_interval => INTERVAL '1 day');

CREATE MATERIALIZED VIEW total_users_year
    WITH (timescaledb.continuous, timescaledb.materialized_only = true) AS
SELECT time_bucket(INTERVAL '1 year', time) AS bucket,
       count(*)                                                        AS count_user_id,
       count(*) FILTER (WHERE state = 'prodaccepted')                  AS count_user_id_pa,
       count(*) FILTER (WHERE state = 'testaccepted')                  AS count_user_id_ta,
       count(DISTINCT user_id)                                         AS distinct_count_user_id,
       count(DISTINCT user_id) FILTER (WHERE state = 'prodaccepted')   AS distinct_count_user_id_pa,
       count(DISTINCT user_id) FILTER (WHERE state = 'testaccepted')   AS distinct_count_user_id_ta
FROM logins
GROUP BY bucket
WITH NO DATA;

SELECT add_continuous_aggregate_policy('total_users_year', start_offset => NULL, end_offset => NULL,
                                       schedule_interval => INTERVAL '1 day');
