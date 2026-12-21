-- The quarter and year aggregates are expensive to refresh: every refresh counts the unique users of the whole current
-- quarter or year again on the raw logins. Their 8 policies (V2) had the same schedule, so they ran at the same time
-- and at the time of day of the migration. One job replaces them: every night, one aggregate after another.

SELECT remove_continuous_aggregate_policy('sp_idp_users_quarter');
SELECT remove_continuous_aggregate_policy('sp_users_quarter');
SELECT remove_continuous_aggregate_policy('idp_users_quarter');
SELECT remove_continuous_aggregate_policy('total_users_quarter');
SELECT remove_continuous_aggregate_policy('sp_idp_users_year');
SELECT remove_continuous_aggregate_policy('sp_users_year');
SELECT remove_continuous_aggregate_policy('idp_users_year');
SELECT remove_continuous_aggregate_policy('total_users_year');

-- Like the policies it only recomputes the buckets with changed logins. Every aggregate is committed on its own. When
-- one fails the job stops with an error (timescaledb_information.job_errors) and is retried.
CREATE PROCEDURE refresh_quarter_and_year_aggregates(job_id INT, config JSONB)
    LANGUAGE plpgsql AS
$$
DECLARE
    aggregate TEXT;
BEGIN
    FOREACH aggregate IN ARRAY ARRAY [
        'sp_idp_users_quarter',
        'sp_users_quarter',
        'idp_users_quarter',
        'total_users_quarter',
        'sp_idp_users_year',
        'sp_users_year',
        'idp_users_year',
        'total_users_year'
        ]
        LOOP
            CALL refresh_continuous_aggregate(aggregate::regclass, NULL, NULL);
            COMMIT;
        END LOOP;
END
$$;

-- Every night at 01:00 UTC, after the last login of the previous (UTC) day
SELECT alter_job(
               add_job('refresh_quarter_and_year_aggregates', INTERVAL '1 day',
                       initial_start => date_trunc('day', now(), 'UTC') + INTERVAL '1 day 1 hour',
                       fixed_schedule => true,
                       timezone => 'UTC'),
               retry_period => INTERVAL '1 hour');
