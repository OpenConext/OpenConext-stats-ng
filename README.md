# OpenConext-statistics (next generation)

The login statistics of OpenConext on [TimescaleDB](https://docs.timescale.com/) (a PostgreSQL extension), the
successor of [OpenConext-statistics](https://github.com/OpenConext/OpenConext-statistics) on InfluxDB. The API is
backward compatible with the old Python server: same paths, parameters, authentication and responses.

Maven multi-module project:

- `server` - Spring Boot 4 (Java 21) API on PostgreSQL / TimescaleDB, schema managed by Flyway
- `client` - React 19 / TypeScript GUI (Vite, React Router, [Curve](https://github.com/SURFnet/DesignSystem),
  [react-chartjs-2](https://react-chartjs-2.js.org/)). Only the public statistics page; the pages after login of the
  old GUI are not part of it.

## Requirements

- Java 21, Maven 3.8.4+
- Node 24 (see `client/.nvmrc`), Yarn 1
- Docker, for TimescaleDB and for the server tests (Testcontainers)

## PostgreSQL with TimescaleDB in Docker

The database runs in Docker with the official `timescale/timescaledb` image: PostgreSQL 17 with the TimescaleDB
extension installed. `docker-compose.yml` has it, with the database `stats` and the user `stats` / `secret` that
`application.yml` uses:

```bash
docker compose up -d timescaledb        # start, the data is kept in the docker volume "timescaledb"
docker compose ps                       # wait until it is healthy
docker compose exec timescaledb psql -U stats -d stats   # a psql shell
docker compose stop timescaledb         # stop, keeps the data
docker compose down -v                  # remove the container and the data
```

Without Docker Compose:

```bash
docker run -d --name stats-timescaledb -p 5432:5432 \
  -e POSTGRES_DB=stats -e POSTGRES_USER=stats -e POSTGRES_PASSWORD=secret \
  -v stats-timescaledb:/var/lib/postgresql/data \
  timescale/timescaledb:2.32.3-pg17
```

The server creates the schema at startup (Flyway, `server/src/main/resources/db/migration`), including
`CREATE EXTENSION timescaledb`. In the container `stats` is the owner of the database, which is allowed to do that.

On a PostgreSQL server that is not managed by this Docker setup, TimescaleDB must be installed and preloaded
(`shared_preload_libraries = 'timescaledb'`). Create the database, the user and the extension as a superuser:

```sql
CREATE USER stats WITH PASSWORD 'secret';
CREATE DATABASE stats OWNER stats;
\c stats
CREATE EXTENSION IF NOT EXISTS timescaledb;
```

Port 5432 already in use? Change the port mapping (`"5433:5432"`) and set
`SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5433/stats` for the server.

## Run

```bash
docker compose up -d timescaledb
mvn -pl server spring-boot:run -Dspring-boot.run.profiles=local   # server on http://localhost:8080
cd client && yarn install && yarn dev                              # GUI on http://localhost:3000, proxies to the server
```

The `local` profile reads the providers from the mock Manage files (`server/src/main/resources/manage`) and enables
the generation of test data: 10.000 logins of the last ~3 hours:

```bash
curl -X PUT http://localhost:8080/api/system/generate
```

## Data model

The InfluxDB measurement with the logins (`eb_logins_tst`, `prod_logins`) is the hypertable `logins`:

| column          | was in InfluxDB                         |
|-----------------|-----------------------------------------|
| `time`          | time                                    |
| `user_id`       | field `user_id`                         |
| `sp_entity_id`  | tag `sp_entity_id`                      |
| `idp_entity_id` | tag `idp_entity_id`                     |
| `state`         | tag `state` (prodaccepted/testaccepted) |

The `year`, `quarter` and `month` tags are gone: TimescaleDB buckets on the time itself. Chunks are 7 days, logins
older than 30 days are compressed (still queryable and insertable).

### Continuous aggregates instead of continuous queries

The InfluxDB continuous queries and their measurements (`sp_idp_users_day`, `idp_pa_users_month_unique`, ...) are
replaced by TimescaleDB [continuous aggregates](https://docs.timescale.com/use-timescale/latest/continuous-aggregates/),
one per grouping and period:

| grouping | day                 | week                 | month                 | quarter                 | year                 |
|----------|---------------------|----------------------|-----------------------|-------------------------|----------------------|
| SP + IdP | `sp_idp_users_day`  | `sp_idp_users_week`  | `sp_idp_users_month`  | `sp_idp_users_quarter`  | `sp_idp_users_year`  |
| SP       | `sp_users_day`      | `sp_users_week`      | `sp_users_month`      | `sp_users_quarter`      | `sp_users_year`      |
| IdP      | `idp_users_day`     | `idp_users_week`     | `idp_users_month`     | `idp_users_quarter`     | `idp_users_year`     |
| total    | `total_users_day`   | `total_users_week`   | `total_users_month`   | `total_users_quarter`   | `total_users_year`   |

Each has the columns `bucket`, the entity ids of the grouping and

- `count_user_id`, `count_user_id_pa`, `count_user_id_ta`: logins, all / prodaccepted / testaccepted
- `distinct_count_user_id`, `distinct_count_user_id_pa`, `distinct_count_user_id_ta`: unique users

So one aggregate replaces the 6 measurements of InfluxDB (all/pa/ta, counts and `_unique`). Unique users can not be
added up from smaller periods or groupings, so every aggregate counts them with `count(DISTINCT user_id)` on the raw
logins: the numbers are exact, also for weeks. Weeks start on Monday (ISO weeks), all buckets are in UTC.

The day, week and month aggregates have a refresh policy (`timescaledb_information.jobs`): day every 30 minutes, week
every hour, month every 6 hours. Quarter and year are expensive (all logins of the period are counted again), so one
job, `refresh_quarter_and_year_aggregates`, refreshes them one after another every night at 01:00 UTC. A refresh only
recomputes the buckets with changed logins (TimescaleDB keeps an invalidation log) and includes the current bucket, so
imported history is picked up by the next run as well. The minute and hour statistics are counted on the raw logins,
as before.

```sql
-- the aggregates and their policies
SELECT view_name, materialized_only FROM timescaledb_information.continuous_aggregates;
SELECT job_id, proc_name, hypertable_name, schedule_interval, next_start FROM timescaledb_information.jobs;
-- how long the last run took and whether it succeeded
SELECT job_id, last_run_status, last_run_duration FROM timescaledb_information.job_stats;
-- refresh one aggregate now, everything (NULL, NULL) or only a window
CALL refresh_continuous_aggregate('sp_users_month', NULL, NULL);
```

The admin endpoints of the API do the same for all aggregates (HTTP Basic user with the `write` scope):

| endpoint                                                 | now                                                       |
|----------------------------------------------------------|-----------------------------------------------------------|
| `PUT /api/stats/admin/reinitialize_measurements_and_cq`  | recompute every bucket of every aggregate (`force`)       |
| `PUT /api/stats/admin/restart_reinitialize_measurements_and_cq` | refresh the changed buckets of every aggregate     |
| `PUT /api/stats/admin/reinitialize_unique_week_cq`       | recompute every bucket of the week aggregates             |

They run in the background, the progress is in the log.

## Migrating the data from InfluxDB

`scripts/migrate_influxdb.py` copies the logins from the InfluxDB 1.x login measurement (`prod_logins` in
production, `eb_logins_tst` in test) to the `logins` table. It needs Python 3.10+ and
[psycopg](https://www.psycopg.org/psycopg3/), and the schema must exist: start the server once against the database.

```bash
python3 -m venv venv && venv/bin/pip install -r scripts/requirements.txt
INFLUX_PASSWORD=... PGPASSWORD=... venv/bin/python scripts/migrate_influxdb.py \
  --influx-url http://influxdb:8086 --influx-user stats --influx-database prod_logins --measurement prod_logins \
  --postgres postgresql://stats@timescaledb:5432/stats \
  --to 2026-12-01T00:00:00Z --workers 4 --refresh
```

- It migrates per time window (`--window`, default `1d`), each window in one transaction that deletes the logins of
  the window and inserts them again. Running it again is safe and gives no duplicates.
- `--from` (default: the first login in InfluxDB) and `--to` (default: now) set the period. Give `--to` the moment
  the new server started receiving logins: logins in a migrated window are replaced by those of InfluxDB.
- The number of points read is checked against a `count()` in InfluxDB for every window; a window with a different
  count is reported and the script ends with exit code 1.
- At the first failing window it stops and prints the `--from` to resume with.
- Logins without a user, SP, IdP or state are skipped and counted. `--default-state prodaccepted` keeps those without
  a state.
- `--workers` windows run in parallel; `--dry-run` only reads InfluxDB, to measure the speed.
- `--refresh` refreshes all continuous aggregates afterwards. Without it the refresh policies catch up, within a day.

`--measurement`, `--user-id-field`, `--sp-tag`, `--idp-tag` and `--state-tag` follow the `log` section of the old
`config.yml`. See `--help` for all options.

## API

Backward compatible with the Python server, see its
[wiki](https://github.com/OpenConext/OpenConext-statistics/wiki) for the full documentation. Times are UTC; `epoch=ms`
gives milliseconds instead of RFC3339 strings, an empty result is `["no_results"]`.

| endpoint                                          | access                     |
|---------------------------------------------------|----------------------------|
| `GET /internal/health`, `/internal/info`          | public (Spring Boot Actuator) |
| `GET /api/users/me`                               | public, the OIDC user or a guest |
| `GET /oauth2/authorization/oidcng`                | starts the OpenID Connect login |
| `GET\|DELETE /api/users/logout`, `POST /api/users/error` | user or API user    |
| `GET /api/stats/public/login_time_frame`          | public; `sp_id` / `idp_id` only for users and API users |
| `GET /api/stats/public/unique_login_count`        | public; `sp_id` / `idp_id` only for users and API users |
| `GET /api/stats/public/connected_identity_providers` | public                  |
| `GET /api/stats/public/login_aggregated`, `login_animated` | user or API user  |
| `GET /api/stats/first_login_time`, `last_login_time`, `service_providers`, `identity_providers`, `database_stats` | user or API user |
| `PUT /api/stats/admin/*`                          | API user with the `write` scope |
| `PUT /api/system/generate`                        | `local` profile only       |

```bash
curl "http://localhost:8080/api/stats/public/login_time_frame?from=2026-01-01&scale=month&state=prodaccepted&epoch=ms"
curl -u dashboard:secret "http://localhost:8080/api/stats/public/login_aggregated?period=2026Q3&group_by=idp_id"
```

Authentication (Spring Security, `SecurityConfiguration`):

- API users with HTTP Basic, as before: `stats.api-users` in `application.yml`, scope `read` or `read, write`. They
  get no session.
- GUI users log in with OpenID Connect in the server itself (`spring.security.oauth2.client` in `application.yml`,
  registration `oidcng`): `/oauth2/authorization/oidcng` starts the login, the redirect URI of the client is
  `https://<host>/login/oauth2/code/oidcng`. The user is kept in the session; users are not provisioned. This
  replaces mod_auth_openidc and the `Oidc-Claim-Sub` header in the Apache proxy. The OIDC user service and the local
  login come from [openconext-oidc-client](https://github.com/OpenConext/openconext-oidc-client), as in Manage.
- The "Log in" button of the GUI starts the login and returns to the statistics page; the user's name in the header
  links to `/user`, a page with the user of `/api/users/me` and a logout button.
- With the `local` profile and `stats.local-login: true` everybody is logged in as John Doe, without an OIDC provider;
  HTTP Basic users still log in as themselves. `application-local.yml` has `false`: the real login.

The client is `playground_client` of SURFconext test2, as in Invite. Its redirect URI is the host the browser uses plus
`/login/oauth2/code/oidcng`. Register the ones you use:

| how you run it                                  | redirect URI                                     |
|-------------------------------------------------|--------------------------------------------------|
| `yarn dev` (Vite proxies to the server)         | `http://localhost:3000/login/oauth2/code/oidcng` |
| the server serves the built GUI (`java -jar`)   | `http://localhost:8080/login/oauth2/code/oidcng` |
| `docker compose --profile app up`               | `http://localhost:8081/login/oauth2/code/oidcng` |

Deliberate differences with the Python server:

- A wrong HTTP Basic password is a `401`, also on the public endpoints (the Python server ignored it there). An
  anonymous call to an unknown `/api` path is a `401` instead of a `404`.
- Invalid input is still a `500` with the reason in `message`, as before (a `400` would be better, but existing
  clients may rely on it).
- `database_stats` returns the number of rows of `logins` (approximate) and of every continuous aggregate:
  `[{"name": "sp_users_day", "results": [{"count": 123}]}, ..., {"config": {"database": "stats", "measurement": "logins"}}]`.
- Weeks are exact: InfluxDB split a week over two months and added them up again; the rows of weeks now keep the
  `sp_entity_id` / `idp_entity_id` of the grouping, like the other periods.
- `login_aggregated` with `group_by_period` returns the buckets that start in the period.
- `/health`, `/info` and `/version` are replaced by the Spring Boot Actuator endpoints `/internal/health` (`503` with
  `DOWN` when the database is not reachable) and `/internal/info` (git commit and build version).
- `login_time_frame` has a maximum range for the scales that are counted on the raw logins: 7 days for `minute` and 31
  days for `hour` (`stats.max-range`). A longer range is a `500` with the reason.
- `unique_login_count` of exactly one day, week, month, quarter or year (UTC) comes from the continuous aggregate, so a
  current quarter or year is as recent as the last night. Any other range is counted on the raw logins.
- A query of the API may take 30 seconds (`spring.jdbc.template.query-timeout`), then the response is a `500` with the
  reason. This does not apply to refreshing the aggregates.
- An unknown `epoch` is an error instead of an InfluxDB error.

## Tests

```bash
mvn clean install          # client: prettier, lint, unit tests, build; server: tests against TimescaleDB
mvn -pl server test        # server only
cd client && yarn check && yarn test   # client only
```

The server tests start TimescaleDB with Testcontainers and use the seed and the expectations of the Python tests.
With [Colima](https://github.com/abiosoft/colima) set the socket of the Testcontainers cleanup container:

```bash
export TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock
```

## Docker

Two images: `client` (Apache with the built GUI, proxying `/api` and `/internal` to the server)
and `server`. To run them locally with TimescaleDB (`local` profile, mock Manage):

```bash
mvn clean install
docker compose --profile app up --build    # http://localhost:8081
```

## GitHub workflows

The workflows in `.github/workflows` are those of [OpenConext-invite](https://github.com/OpenConext/OpenConext-invite):

- `actions.yml` - build and test on a push or pull request to `main` (`mvn clean install`). No database is set up:
  the server tests start TimescaleDB with Testcontainers on the Docker engine of the runner.
- `codeql.yml` - CodeQL analysis of the Java, TypeScript and Python (`scripts/`) code.
- `deploy.yml` - on a tag (or manually, for a `-SNAPSHOT` version): deploy the Maven artifacts to
  build.openconext.org, create a GitHub release and push the `statsclient` and `statsserver` images to
  `ghcr.io/openconext/openconext-stats-ng`.
- `dependabot-auto-merge.yml` - merges the minor and patch updates of Dependabot (`.github/dependabot.yml`) nightly.

### Running them locally

Check all workflows with [actionlint](https://github.com/rhysd/actionlint):

```bash
docker run --rm -v "$PWD:/repo" -w /repo rhysd/actionlint:latest
```

Run the build of `actions.yml` with [act](https://github.com/nektos/act) (`brew install act`). The act runner
images lack Maven and Yarn, which the GitHub runners have, so build an image with them once:

```bash
docker build -t act-ubuntu-maven - <<'DOCKERFILE'
FROM catthehacker/ubuntu:act-latest
RUN apt-get update && apt-get install -y --no-install-recommends maven && rm -rf /var/lib/apt/lists/* && npm install -g yarn
DOCKERFILE
```

Then run the job:

```bash
act pull_request -W .github/workflows/actions.yml -j build -P ubuntu-latest=act-ubuntu-maven --pull=false \
  --container-daemon-socket /var/run/docker.sock
```

`--container-daemon-socket` is the Docker socket as the Docker engine sees it, which act mounts in the job container
for Testcontainers. With Colima that is `/var/run/docker.sock` in the VM, not the socket in `~/.colima`; with Docker
Desktop it can be left out. act copies the working tree without the ignored files, so uncommitted changes are built.

The other workflows need GitHub: CodeQL uploads to code scanning, the deploy needs the Maven and GitHub Container
Registry credentials, and the auto-merge works on the pull requests of the repository.
