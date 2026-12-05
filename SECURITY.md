# Security policy

## Reporting a vulnerability

Please do **not** open a public issue for a security problem. Report it privately through GitHub:
[Security → Report a vulnerability](https://github.com/UnterrainerInformatik/teamlanes/security/advisories/new).
You will get an answer within a few working days, and a fix is published as a new release.

## Supported versions

Only the latest release is supported. Images: `gufalcon/cms-kanban` and `gufalcon/cms-kanban-web` on Docker Hub,
tagged `:latest` and by version.

## Things that are not vulnerabilities

- **Open mode** (`KANBAN_AUTH_MODE=open`) checks nothing by design: everybody who reaches the server may do everything.
  It is meant for trusted networks; see [docs/install-open.md](docs/install-open.md).
- `src/test/resources/test-only-private-key.pem` is a key pair that signs tokens in the tests only. It protects
  nothing.
