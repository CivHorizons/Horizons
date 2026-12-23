# Getting started

To setup the development environment, you need either Windows or Linux, and Java 25+ installed.

The build uses [Puppet](https://github.com/CivHorizons/Puppet), which runs our in-game tests, from GitHub Packages. That
needs a login even for public packages.Create a


[personal access token](https://github.com/settings/tokens/new?scopes=read:packages&description=Puppet) with the
`read:packages` scope, and put it in your Gradle home (`~/.gradle/gradle.properties`):

```properties
GitHubPackagesUsername=your-github-name
GitHubPackagesPassword=your-token
```

Run `./gradlew setupHytaleDev` to get the decompiled classes and Assets cached.

Horizons stores its data in Postgres. Run `docker compose up -d` to start the development database before
launching; the credentials in `docker-compose.yml` match the defaults in `run/mods/CivHorizons_Horizons/Config/Database.json`.
The server refuses to start if it can't reach the database. Set `HORIZONS_DB_URL`, `HORIZONS_DB_USER` and
`HORIZONS_DB_PASSWORD` to point it elsewhere without editing the config.

Run `./gradlew runServer` to launch, with `run/` as the server directory.

Run `./gradlew test` for the unit tests, and `./gradlew integrationTest` for the ones that use a database. Those start
their own throwaway Postgres with Testcontainers, so Docker must be running. `./gradlew check` runs both, and detekt.

Metrics are served at <http://127.0.0.1:9464/metrics>. Run `docker compose --profile monitoring up -d` to see them in
Grafana at <http://127.0.0.1:3000>. Docker Desktop needs host networking enabled.

Running with `-Ddebug=true` opens the debugger on port 5005; add `-Dhotswap=true` for hot swap.

Run `./gradlew hytaleDoctor` to diagnose project, asset, and dependency problems.
