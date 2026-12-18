#!/usr/bin/env python3
"""Migrate the raw logins of OpenConext-statistics from InfluxDB 1.x to the TimescaleDB `logins` table.

Copies the points of the login measurement (field user_id, tags sp_entity_id, idp_entity_id and state) per time
window. Every window is one PostgreSQL transaction that first deletes the logins of that window and then inserts
them again, so the migration can be stopped and run again for any period. The number of points read is checked
against a count in InfluxDB. The continuous aggregates are not copied: TimescaleDB computes them from the logins
(see --refresh).

Run it before the new server receives logins, or set --to to the moment the new server took over: the windows
are deleted first, so logins written by the new server in a migrated window would be removed.

Example:

    pip install -r scripts/requirements.txt
    INFLUX_PASSWORD=... PGPASSWORD=... python3 scripts/migrate_influxdb.py \\
        --influx-url http://influxdb:8086 --influx-database prod_logins --measurement prod_logins \\
        --postgres postgresql://stats@timescaledb:5432/stats --to 2026-12-01 --workers 4 --refresh
"""

import argparse
import base64
import datetime
import json
import os
import re
import sys
import time
import urllib.parse
import urllib.request
from concurrent.futures import ProcessPoolExecutor, as_completed

import psycopg

UTC = datetime.timezone.utc
EPOCH = datetime.datetime(1970, 1, 1, tzinfo=UTC)
STATES = ("prodaccepted", "testaccepted")


def parse_time(value):
    try:
        result = datetime.datetime.fromisoformat(value.replace("Z", "+00:00"))
    except ValueError:
        raise argparse.ArgumentTypeError(f"invalid date or time '{value}', use 2024-01-31 or 2024-01-31T12:00:00Z")
    return result if result.tzinfo else result.replace(tzinfo=UTC)


def parse_duration(value):
    match = re.fullmatch(r"(\d+)([hd])", value)
    if not match or int(match.group(1)) == 0:
        raise argparse.ArgumentTypeError(f"invalid window '{value}', use for example 6h or 1d")
    amount = int(match.group(1))
    return datetime.timedelta(hours=amount) if match.group(2) == "h" else datetime.timedelta(days=amount)


def duration_text(duration):
    hours = int(duration.total_seconds()) // 3600
    return f"{hours // 24}d" if hours % 24 == 0 else f"{hours}h"


def rfc3339(moment):
    return moment.astimezone(UTC).strftime("%Y-%m-%dT%H:%M:%SZ")


def identifier(name):
    return '"' + name.replace("\\", "\\\\").replace('"', '\\"') + '"'


class Influx:
    def __init__(self, url, database, user, password, timeout=3600):
        self.url = url.rstrip("/") + "/query"
        self.database = database
        self.timeout = timeout
        self.headers = {}
        if user:
            token = base64.b64encode(f"{user}:{password or ''}".encode()).decode()
            self.headers["Authorization"] = f"Basic {token}"

    def _open(self, query, **params):
        params = {"db": self.database, "q": query, **params}
        request = urllib.request.Request(f"{self.url}?{urllib.parse.urlencode(params)}", headers=self.headers)
        try:
            return urllib.request.urlopen(request, timeout=self.timeout)
        except urllib.error.HTTPError as e:
            raise RuntimeError(f"InfluxDB answered {e.code}: {e.read().decode(errors='replace')[:500]}") from None

    @staticmethod
    def _series(document):
        if "error" in document:
            raise RuntimeError(f"InfluxDB error: {document['error']}")
        for result in document.get("results", []):
            if "error" in result:
                raise RuntimeError(f"InfluxDB error: {result['error']}")
            yield from result.get("series", [])

    def query(self, query, epoch="u"):
        """The rows of a small query as dicts."""
        with self._open(query, epoch=epoch) as response:
            document = json.load(response)
        return [dict(zip(s["columns"], values)) for s in self._series(document) for values in s["values"]]

    def stream(self, query, chunk_size, epoch="u"):
        """The rows of a large query as (columns, values), read in chunks so they never are all in memory."""
        with self._open(query, epoch=epoch, chunked="true", chunk_size=chunk_size) as response:
            for line in response:
                if line.strip():
                    for series in self._series(json.loads(line)):
                        yield series["columns"], series["values"]


def to_datetime(microseconds):
    return EPOCH + datetime.timedelta(microseconds=microseconds)


def migrate_window(args, start, end):
    """Copy the logins of [start, end). Runs in a worker process."""
    began = time.monotonic()
    influx = Influx(args.influx_url, args.influx_database, args.influx_user, args.influx_password)
    measurement = identifier(args.measurement)
    where = f"WHERE time >= '{rfc3339(start)}' AND time < '{rfc3339(end)}'"
    fields = [args.user_id_field, args.sp_tag, args.idp_tag, args.state_tag]
    query = f"SELECT {', '.join(map(identifier, fields))} FROM {measurement} {where}"

    read = skipped = defaulted = 0

    def rows():
        nonlocal read, skipped, defaulted
        for columns, values in influx.stream(query, args.chunk_size):
            index = [columns.index(f) for f in ["time", *fields]]
            for value in values:
                read += 1
                moment, user_id, sp, idp, state = (value[i] for i in index)
                if state is None and args.default_state:
                    state = args.default_state
                    defaulted += 1
                if user_id is None or sp is None or idp is None or state is None or moment is None:
                    skipped += 1
                    continue
                yield to_datetime(moment), str(user_id), sp, idp, state

    if args.dry_run:
        for _ in rows():
            pass
    else:
        with psycopg.connect(args.postgres) as connection:
            with connection.transaction():
                connection.execute("DELETE FROM logins WHERE time >= %s AND time < %s", (start, end))
                with connection.cursor().copy(
                        "COPY logins (time, user_id, sp_entity_id, idp_entity_id, state) FROM STDIN") as copy:
                    for row in rows():
                        copy.write_row(row)

    counted = influx.query(f"SELECT count({identifier(args.user_id_field)}) FROM {measurement} {where}")
    expected = counted[0]["count"] if counted else 0
    return start, end, read, skipped, defaulted, expected, time.monotonic() - began


def first_login(influx, measurement):
    rows = influx.query(f"SELECT * FROM {identifier(measurement)} ORDER BY time ASC LIMIT 1")
    return to_datetime(rows[0]["time"]) if rows else None


def refresh(postgres):
    with psycopg.connect(postgres, autocommit=True) as connection:
        views = [r[0] for r in connection.execute(
            "SELECT view_name FROM timescaledb_information.continuous_aggregates "
            "WHERE hypertable_name = 'logins' ORDER BY view_name")]
        for view in views:
            began = time.monotonic()
            connection.execute("CALL refresh_continuous_aggregate(%s, NULL, NULL)", (view,))
            print(f"Refreshed {view} in {time.monotonic() - began:.1f}s", flush=True)


def windows(start, end, size):
    while start < end:
        yield start, min(start + size, end)
        start += size


def main():
    parser = argparse.ArgumentParser(description=__doc__.split("\n\n")[0],
                                     formatter_class=argparse.ArgumentDefaultsHelpFormatter)
    influx = parser.add_argument_group("InfluxDB")
    influx.add_argument("--influx-url", default="http://localhost:8086")
    influx.add_argument("--influx-database", default="eb_logs_test", help="prod_logins in production")
    influx.add_argument("--influx-user", default=os.environ.get("INFLUX_USER"),
                        help="default the environment variable INFLUX_USER")
    influx.add_argument("--measurement", default="eb_logins_tst", help="log.measurement of the old config.yml")
    influx.add_argument("--user-id-field", default="user_id")
    influx.add_argument("--sp-tag", default="sp_entity_id")
    influx.add_argument("--idp-tag", default="idp_entity_id")
    influx.add_argument("--state-tag", default="state")
    parser.add_argument("--postgres", default=os.environ.get("STATS_POSTGRES_URL",
                                                             "postgresql://stats@localhost:5432/stats"),
                        help="libpq connection string, default STATS_POSTGRES_URL; the password from PGPASSWORD")
    parser.add_argument("--from", dest="start", type=parse_time,
                        help="first login to migrate (UTC), default the first login in InfluxDB")
    parser.add_argument("--to", dest="end", type=parse_time, help="end, exclusive (UTC), default now")
    parser.add_argument("--window", type=parse_duration, default="1d",
                        help="period per query and transaction, e.g. 6h or 1d")
    parser.add_argument("--workers", type=int, default=2, help="windows migrated in parallel")
    parser.add_argument("--chunk-size", type=int, default=50_000, help="points per InfluxDB chunk")
    parser.add_argument("--default-state", choices=STATES,
                        help="state for logins without a state tag; without this they are skipped")
    parser.add_argument("--refresh", action="store_true",
                        help="refresh the continuous aggregates afterwards instead of waiting for their policies")
    parser.add_argument("--dry-run", action="store_true", help="only read from InfluxDB, write nothing")
    args = parser.parse_args()
    args.influx_password = os.environ.get("INFLUX_PASSWORD")

    client = Influx(args.influx_url, args.influx_database, args.influx_user, args.influx_password)
    try:
        first = first_login(client, args.measurement)
        if first is None:
            sys.exit(f"No logins in measurement {args.measurement} of database {args.influx_database}")
        if not args.dry_run:
            psycopg.connect(args.postgres).close()
    except (OSError, RuntimeError, psycopg.Error) as exception:
        sys.exit(f"Can not start: {exception}")

    start = args.start or first.replace(hour=0, minute=0, second=0, microsecond=0)
    end = args.end or datetime.datetime.now(UTC)
    if start >= end:
        sys.exit(f"Nothing to migrate: --from {rfc3339(start)} is not before --to {rfc3339(end)}")
    todo = list(windows(start, end, args.window))
    print(f"Migrating {args.measurement} from {rfc3339(start)} to {rfc3339(end)} in {len(todo)} windows of "
          f"{duration_text(args.window)}{' (dry run)' if args.dry_run else ''}", flush=True)

    began = time.monotonic()
    total = total_skipped = total_defaulted = 0
    succeeded, mismatched, failure = set(), [], None
    with ProcessPoolExecutor(max_workers=args.workers) as executor:
        futures = {executor.submit(migrate_window, args, s, e): (s, e) for s, e in todo}
        for done, future in enumerate(as_completed(futures), start=1):
            s, e = futures[future]
            label = f"[{done}/{len(todo)}] {rfc3339(s)} - {rfc3339(e)}"
            if future.cancelled():
                continue
            try:
                _, _, read, skipped, defaulted, expected, seconds = future.result()
            except Exception as exception:
                print(f"{label}: FAILED {exception}", flush=True)
                if failure is None:
                    # stop at the first failure: the next windows would most likely fail as well
                    failure = exception
                    print("Stopping, waiting for the windows in progress", flush=True)
                    for pending in futures:
                        pending.cancel()
                continue
            succeeded.add((s, e))
            total += read - skipped
            total_skipped += skipped
            total_defaulted += defaulted
            notes = [f"{skipped:,} skipped"] if skipped else []
            if defaulted:
                notes.append(f"{defaulted:,} without state")
            if read != expected:
                mismatched.append((s, e))
                notes.append(f"MISMATCH: InfluxDB counts {expected:,}")
            print(f"{label}: {read - skipped:,} logins in {seconds:.1f}s"
                  f"{' (' + ', '.join(notes) + ')' if notes else ''}", flush=True)

    elapsed = time.monotonic() - began
    print(f"{'Read' if args.dry_run else 'Migrated'} {total:,} logins in {elapsed:.0f}s "
          f"({total / max(elapsed, 0.001):,.0f}/s); skipped {total_skipped:,} logins without user, SP, IdP or state")
    if total_skipped and not args.default_state:
        print("Logins without a state can be kept with --default-state prodaccepted")
    if failure is not None:
        resume = min(w[0] for w in todo if w not in succeeded)
        print(f"Not finished. Windows are migrated again without duplicates, so resume with the same arguments and "
              f"--from {rfc3339(resume)}")
    if mismatched:
        print(f"{len(mismatched)} windows have a different count in InfluxDB (written to during the migration?), "
              f"run them again:")
        for s, e in sorted(mismatched):
            print(f"  --from {rfc3339(s)} --to {rfc3339(e)}")
    if failure is not None or mismatched:
        sys.exit(1)

    if args.refresh and not args.dry_run:
        refresh(args.postgres)
    elif not args.dry_run:
        print("The continuous aggregates follow with their refresh policies, or now with --refresh")


if __name__ == "__main__":
    main()
