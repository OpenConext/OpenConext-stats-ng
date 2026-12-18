-- The TimescaleDB extension must be available in the database (the timescale/timescaledb images have it). Creating
-- it needs the owner of the database, see the README.
CREATE EXTENSION IF NOT EXISTS timescaledb;

-- Every login at the proxy, the replacement of the InfluxDB measurement (eb_logins_tst / prod_logins).
-- The InfluxDB tags are columns; the year, quarter and month tags are not needed anymore, the continuous aggregates
-- bucket on the time itself.
CREATE TABLE logins
(
    time          TIMESTAMPTZ NOT NULL,
    user_id       TEXT        NOT NULL,
    sp_entity_id  TEXT        NOT NULL,
    idp_entity_id TEXT        NOT NULL,
    state         TEXT        NOT NULL
);

SELECT create_hypertable('logins', by_range('time', INTERVAL '7 days'));

-- The live (minute and hour) queries filter the raw logins on a provider within a time range
CREATE INDEX logins_sp_entity_id_time ON logins (sp_entity_id, time DESC);
CREATE INDEX logins_idp_entity_id_time ON logins (idp_entity_id, time DESC);

-- Logins older than 30 days are compressed. They can still be queried and inserted (imports of history)
ALTER TABLE logins SET (
    timescaledb.compress,
    timescaledb.compress_segmentby = 'sp_entity_id',
    timescaledb.compress_orderby = 'time DESC'
    );
SELECT add_compression_policy('logins', compress_after => INTERVAL '30 days');
