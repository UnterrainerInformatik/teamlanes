# Contributing

Thank you for your interest in teamlanes.

## Issues

Bug reports, questions and ideas are welcome as [issues](https://github.com/UnterrainerInformatik/teamlanes/issues).
For a bug, please name the version (`/version.json` of the web client, the image tag of the backend), the access mode
(open or Keycloak) and the steps to reproduce it. Security problems go to [SECURITY.md](SECURITY.md), not to an issue.

## Pull requests

This repository is a **published snapshot**: development happens in a separate repository, and every release
replaces the content here. A pull request is therefore never merged here. Instead:

1. Open the pull request as usual; keep it small and focused, with tests.
2. If it is accepted, the change is taken over by hand into the development repository, with a
   `Co-authored-by: Your Name <your@address>` trailer for you.
3. The next publish carries the change and the same trailer, so you are credited in this repository's history.
4. The pull request is closed with a note naming that publish.

By opening a pull request you agree that your contribution is published under the MIT licence of this project.

## Building and testing

Backend (needs JDK 25 and Docker; the tests start MariaDB through Quarkus Dev Services):

```bash
./mvnw verify                 # build and all tests
cp .env.template .env         # fill in the database passwords
docker compose up -d          # MariaDB on 127.0.0.1:3306
KANBAN_AUTH_MODE=open ./mvnw quarkus:dev     # backend on http://localhost:8081 without sign-in
```

Web client (needs JDK 21+), with the backend running as above:

```bash
cd client
./gradlew build                                     # compile and unit tests in headless Chrome
./gradlew :composeApp:wasmJsBrowserDevelopmentRun   # http://localhost:8080, proxies /api and /q to :8081
```

The technical documentation is in [docs/](docs/): [REST API](docs/rest-api.md), [live updates](docs/live-updates.md),
[authentication](docs/authentication.md), [MCP server](docs/mcp.md), [web client](docs/web-client.md).
