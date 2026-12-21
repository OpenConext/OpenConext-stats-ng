# Migration: InfluxDB v1 → PostgreSQL + TimescaleDB

## Summary

We move from InfluxDB 1.x (maintenance mode, single node in OSS, InfluxQL) to PostgreSQL with the TimescaleDB extension.

| Topic | InfluxDB v1 | PostgreSQL + TimescaleDB |
|---|---|---|
| Model | measurement / tags / fields | typed tables, time-partitioned "hypertables" |
| Query language | InfluxQL (no real joins) | full SQL + `time_bucket`, gapfill |
| Relational data | none | joins with reference data |
| High cardinality | series index is the classic failure mode | tags are plain columns, no structural limit |
| Writes | line protocol over HTTP | `INSERT` / `COPY` via any PG driver |
| Rollups | continuous queries (CQ) | continuous aggregates (CAGG) |
| Retention | retention policies | `add_retention_policy` (drops whole chunks) |
| Compression | TSM block compression | native columnar compression on old chunks |
| HA | none in OSS | standard PostgreSQL replication / managed services |
| Future | v1 end-of-road; successor (v3) is not a drop-in | PostgreSQL: stable, huge ecosystem |

**Gains:** no cardinality cliff, joins and richer analytics, cheap data lifecycle, one standard operational stack, SQL skills, a long-term-safe platform.
**Costs:** one-time rewrite of queries, writers and dashboards; we own schema design (chunk interval, indexes, compression) and PostgreSQL tuning; no schemaless writes.
**Caveats:** InfluxDB can still win on simple, low-cardinality ingest and narrow queries; benchmark on our own data. Compression and continuous aggregates are under the Timescale License (not Apache 2.0), so verify the target environment ships the full feature set.

Other migration steps: replace line-protocol writers with batched `INSERT`/`COPY` (use a pool); rewrite Grafana panels to the PostgreSQL datasource; note Influx stores nanoseconds but `timestamptz` has microsecond precision; migrate with dual-write, validate counts and aggregates, cut over, keep Influx read-only as fallback.

---

## What is a hypertable? (plain-language explanation)

**The short version:** a hypertable looks and behaves like one normal database table, but behind the scenes the database automatically cuts it into many smaller pieces by time.

**An analogy:** imagine a company archive. A normal table is one giant filing cabinet where every document ever written goes into the same drawer. Finding last week's papers means digging through everything, and throwing away old papers means picking them out one by one. A hypertable is the same archive organised in **one box per week** (or per day). The labels on the boxes say which dates they hold.

What this means in practice:

- **You still see one table.** Applications and people write and query it as usual with SQL. The splitting is invisible. Each piece is called a *chunk*.
- **Fast for recent data.** A question like "what happened in the last hour?" only opens the newest box instead of searching the whole archive. The newest boxes also stay in fast memory.
- **Cheap clean-up.** Deleting data older than one year means throwing away whole old boxes at once, instead of removing millions of rows one at a time.
- **Space saving.** Old boxes can be "vacuum-packed" (compressed) automatically, often to a small fraction of their size. They can still be searched.
- **Scales with time.** The table can grow for years without getting slower to write to, because new data only ever goes into the newest box.

**Why it matters for this migration:** a plain PostgreSQL table is not designed for a never-ending stream of timestamped measurements. TimescaleDB adds the hypertable so that PostgreSQL gets the time-series strengths InfluxDB had (fast recent data, easy retention, compression) while keeping everything PostgreSQL is good at (SQL, joins, reliability, standard tooling).

**What it costs us:** one decision at design time, how long each box should cover (the *chunk interval*, typically a day to a week). Too small gives too many boxes, too large loses the benefit. Everything else is automatic.

In one line: *a hypertable is a normal table that quietly organises itself by time.*

---

## Deep dive: Continuous Queries vs Continuous Aggregates

Both exist to pre-compute rollups (e.g. raw 10s data → hourly averages) so dashboards and long-range queries stay fast. They look similar but work very differently.

### How an InfluxDB CQ works

```sql
CREATE CONTINUOUS QUERY cq_cpu_1h ON stats
BEGIN
  SELECT mean("value") AS value INTO "stats"."long"."cpu_1h"
  FROM "cpu" GROUP BY time(1h), *
END
```

- It is a scheduled `SELECT ... INTO`. Every interval the server runs the query for the time bucket that just closed and **writes the result as new points into a separate measurement** (often in another retention policy).
- By default it processes **only the most recent interval**.
  - It does **not** backfill history; you run a manual `SELECT INTO` for old data.
  - If the server is down when a run is due, that bucket is **skipped**, with no catch-up.
  - Late or out-of-order points arriving after their bucket was computed are **never reflected** (`RESAMPLE EVERY/FOR` can recompute a trailing window, but it is a fixed lookback you must guess).
- The target is an ordinary measurement. The application or dashboard must **explicitly query the rollup measurement** and decide when to use raw vs rolled-up data. The current, still-open bucket is not in the rollup.
- Rollups are decoupled from raw data: deleting or expiring raw data does not touch them, and corrections or deletes in raw data never propagate.
- No transactionality, little visibility (failures show up only in logs), and no way to inspect staleness.

### How a TimescaleDB continuous aggregate works

```sql
CREATE MATERIALIZED VIEW cpu_1h
WITH (timescaledb.continuous) AS
SELECT time_bucket('1 hour', ts) AS bucket, host,
       sum(value) AS sum_v, count(value) AS cnt_v, max(value) AS max_v
FROM cpu
GROUP BY bucket, host
WITH NO DATA;

SELECT add_continuous_aggregate_policy('cpu_1h',
  start_offset      => INTERVAL '3 days',
  end_offset        => INTERVAL '1 hour',
  schedule_interval => INTERVAL '30 minutes');
```

- It is a **materialized view stored as its own hypertable**, defined by an ordinary SQL query (with `time_bucket` in `GROUP BY`).
- A **refresh policy** re-materializes a sliding window (`start_offset` to `end_offset`) on a schedule.
- Timescale keeps an **invalidation log**: inserts, updates and deletes in raw data (including late and out-of-order rows) mark the affected buckets as stale. The next refresh recomputes **only those buckets**, so results converge to the truth.
- **Backfill is built in**: `CALL refresh_continuous_aggregate('cpu_1h', '2024-01-01', '2024-06-01');`
- **Real-time aggregation** (`materialized_only = false`, the default in recent versions): a query on the view transparently unions materialized buckets with an on-the-fly aggregate of the not-yet-materialized raw data. Queries see up-to-the-moment data from **one object**, with no application logic.
- Aggregates can be **stacked** (hourly → daily, "hierarchical CAGGs"), and each can have its **own compression and retention policy**, e.g. raw for 30 days, hourly for 1 year, daily forever.
- Everything is observable through catalog views and job stats (`timescaledb_information.jobs`, `job_stats`), and you can query it, join it and index it like any table.

### Side-by-side

| Aspect | Influx CQ | Timescale continuous aggregate |
|---|---|---|
| What it is | scheduled `SELECT INTO` writing to another measurement | materialized view backed by a hypertable |
| Scheduling | server runs on interval, no catch-up after downtime | background job with policy; missed windows are caught up on the next run |
| Late / out-of-order data | ignored once the bucket has run (unless `RESAMPLE` lookback) | tracked by the invalidation log, affected buckets recomputed |
| Updates / deletes in raw data | never propagated | propagated on refresh |
| Backfill of history | manual `SELECT INTO` | `refresh_continuous_aggregate()` |
| Current (open) bucket | missing from rollup | included via real-time aggregation |
| Querying | app must pick rollup vs raw measurement | query the view; it handles both |
| Retention | via the target retention policy | separate retention and compression policy per aggregate |
| Chaining | manual (CQ on CQ output) | hierarchical aggregates |
| Observability | logs only | job and stats views |
| Expressiveness | InfluxQL aggregates and selectors | most SQL aggregates, `GROUP BY time_bucket`; joins allowed in recent versions, but no `DISTINCT`, no `ORDER BY` inside the definition, and no window functions in the view |

### Consequences for the migration

1. **Rewrite, not translate.** Each CQ becomes a CAGG definition plus a policy. `GROUP BY time(1h), *` becomes an explicit column list in the `GROUP BY`.
2. **Query consumers get simpler.** Dashboards that choose between `cpu` and `cpu_1h` by time range can point at the view, and real-time aggregation covers the open bucket. Alternatively keep an explicit choice for very long ranges.
3. **Store aggregatable parts, not final values.** Do not store `avg` and later average the averages. Store `sum` and `count` (and derive `sum/count`), or use TimescaleDB Toolkit hyperfunctions (`percentile_agg`, `stats_agg`) for percentiles. The same trap exists in Influx, but CAGGs make it easy to fix at query time.
4. **Keep the refresh window inside raw retention.** If `start_offset` reaches back beyond what the raw retention policy keeps, a refresh can recompute buckets from missing data and overwrite good rollups. Set retention on raw data longer than the refresh window, and use separate, longer retention on the aggregates.
5. **Backfill once at cutover.** Migrated raw history is not aggregated automatically. Create the CAGG `WITH NO DATA`, load history, then run `refresh_continuous_aggregate` across the full range. Doing it in chunks avoids a huge single transaction.
6. **Plan for refresh load.** Late-arriving data causes re-materialization of old buckets. Wide tolerance for late data costs background CPU and I/O. Tune `schedule_interval` and `start_offset` to real arrival patterns.
7. **Behavior change to verify.** Old rollups never changed after the fact; new ones will (when late data or corrections arrive). Confirm no consumer (reports, alerts) relies on frozen historical rollups.
8. **Licensing / version.** Continuous aggregates are Timescale License features; check the version and edition on the target platform, as some capabilities (hierarchical CAGGs, joins, real-time default) depend on the TimescaleDB version.
9. **Validation.** During dual-write, compare Influx CQ output against the CAGG per bucket. Expect differences only where Influx missed data (downtime, late points), which is a feature of the new setup, not a bug.

### Conversion checklist

- [ ] Inventory all CQs (`SHOW CONTINUOUS QUERIES`) and the retention policies they write to
- [ ] For each: define the CAGG, store sum/count rather than averages, set refresh policy
- [ ] Decide raw / aggregate retention and compression so the refresh window is inside raw retention
- [ ] Update dashboards and readers to query the views
- [ ] Backfill with `refresh_continuous_aggregate` after the historical load
- [ ] Compare CQ vs CAGG output during dual-write before cutover
