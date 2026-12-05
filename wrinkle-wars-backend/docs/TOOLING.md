# Development tooling and continuous integration (BE-78)

## Repository boundaries

The backend uses Java 21, Spring Boot 4.1.2, Maven and PostgreSQL 17. The backend-only Compose stack is intended for local development; it binds port 8080 to loopback and keeps PostgreSQL on the internal network. The integration repository supplies the separate frontend Dockerfile and Nginx configuration. Do not copy the historical nested frontend into the backend repository.

| Tool or file | Purpose |
| --- | --- |
| `pom.xml`, Maven wrapper | Compile, package and run JUnit with Java 21. |
| `Dockerfile` | Build a JAR using Maven and run it using a Java 21 JRE. |
| `compose.yaml` | Local PostgreSQL and backend; persistent named volume, read-only staff fixture. |
| `.dockerignore` | Exclude local staff secrets and credential tests from the build context. |
| `test-load-v8.3.0.ps1` | Isolated HTTP scenario; final execution deferred to BE-80. |
| `test-v8.3.3-backend.ps1` | Historical archive regression and optional upgrade; expects 121 tests including six private staff tests. Not the current versioned test runner. |
| `.github/workflows/backend-tests.yml` | Pull request/manual CI; isolated PostgreSQL, 144 versioned tests and XML reports. |

## CI and credentials

Use the current regression procedure in [TESTING.md](TESTING.md). The workflow creates synthetic staff credentials, enables both opt-in PostgreSQL suites, overrides the test data source, sets the notification scan interval to avoid interference with explicit tests, checks 144 executed tests with no errors, failures or skips, and checks the 13-test notification suite. It removes the synthetic fixture and uploads XML reports even on failure. The original demonstration bootstrap file is tracked for local delivery. CI replaces it with synthetic credentials during the job; deployment credentials and the private credential test must remain local. The workflow currently uses checkout, setup-java and upload-artifact v4; the earlier Node 20 deprecation warning remains a dependency maintenance item. This documentation task does not upgrade actions, dependencies or runtime versions.

## Frontend source review and handoff

The separate frontend repository main inspected for this guide is `d169fcda6ba6757f9f10faf5500c8c4466bf6449`; the integration repository pins `5199654b6e5c25b6a225757a18e6402dc06b5fb6`. Its root `package.json` defines React 19, React Router 7, Vite 8, ESLint and `dev`, `build`, `lint`, `preview` scripts. No automated test script was found. Use Node 24 for the current integration build. `src/app` contains application composition and routing; `src/features` groups feature pages, components and data; `src/shared` contains shared components; CSS modules are colocated with feature components. Vite and ESLint configuration are at the frontend root.

The frontend team is still developing this source. This backend commit documents its layout and translation constraints; it does not translate or change React/CSS files in the separate repository. Review the final frontend revision with its maintainers during BE-80: translate technical comments and internal identifiers only where safe; preserve routes, API payloads, CSS selectors, asset paths, accessibility labels and all Italian player-facing text. Do not replace mock data or connect APIs as a side effect of a translation. Use the existing password recovery and notification contracts when coordinating the integration. Build, lint, available automated tests and UI/API verification belong to the final validation; report actual results and any missing coverage.

## Local and deployment safety

Local Compose credentials are demonstrative, not production credentials. Never run regression or load commands against a live game database. `docker compose down` retains data; `down -v` removes the volume and is destructive. Configure deployment secrets outside Git. Verify BE-81 and BE-83 schema changes on an isolated copy before production deployment. Frontend/build, HTTP load, generated OpenAPI and integrated Compose verification remain deferred to BE-80.
