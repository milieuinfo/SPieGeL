# Contributing to SPieGeL

How to set up the project, run it, debug it and test it on your own machine. What SPieGeL is, and how to configure it, is in the [README](README.md).

- [What you need](#what-you-need)
- [Running SPieGeL](#running-spiegel)
- [Setting up IntelliJ IDEA](#setting-up-intellij-idea)
- [Debugging](#debugging)
- [Testing](#testing)
- [Before you open a pull request](#before-you-open-a-pull-request)
- [Troubleshooting](#troubleshooting)

## What you need

| Tool | For |
|---|---|
| JDK 21 | everything |
| Maven 3.9 or later | everything |
| Docker with Compose | running SPieGeL locally; the automated tests do not need it |
| Python 3 | only to preview the documentation |

```shell
git clone https://github.com/milieuinfo/SPieGeL.git
cd SPieGeL
mvn verify
```

This builds all modules and runs all tests. Everything that it downloads comes from Maven Central.

## Running SPieGeL

| Option | Choose it when |
|---|---|
| [Maven](#with-maven) | you want to try SPieGeL, or do not use IntelliJ |
| [IntelliJ](#setting-up-intellij-idea) | you develop or debug |
| [The executable jar](#as-the-executable-jar) | you want to test what is deployed |

SPieGeL uses port 8080, and the triple store port 3030.

### With Maven

With Docker running, in the root of the project:

```shell
mvn -pl spiegel-bootstrap -am spring-boot:run
```

This also starts the triple store, an Apache Jena Fuseki with a small, invented dataset. `Ctrl+C` stops both. If the triple store was already running, it keeps running.

Then try <http://localhost:8080/doc/organisatie/42.ttl> in a browser, or the [examples in the README](README.md#running-spiegel-locally).

### As the executable jar

The jar does not start a triple store, so start that yourself:

```shell
mvn verify
docker compose -f spiegel-bootstrap/compose.yaml up -d --build --wait
cd spiegel-bootstrap
java -jar target/spiegel-bootstrap-*-SNAPSHOT.jar --spring.profiles.active=dev
```

Stop the triple store with `docker compose -f spiegel-bootstrap/compose.yaml down`, in the root of the project. To use a configuration of your own instead of `dev`, see [the README](README.md#configuring-spiegel).

### Changing the data and the configuration

| File in `spiegel-bootstrap` | Holds |
|---|---|
| `config/application-dev.yml` | the endpoints, queries and data sources for local development |
| `config/application-local.yml` | your personal settings; does not exist until you create it, and git ignores it |
| `local/dataset.ttl` | the data in the triple store |
| `compose.yaml` | the triple store |

Restart SPieGeL after a change. None of these files is part of the executable jar.

Settings in `application-local.yml` win over those in `application-dev.yml`. For example, to use another port:

```yaml
server:
  port: 8081
spiegel:
  tenants:
    example:
      base: http://localhost:8081
```

## Setting up IntelliJ IDEA

1. Choose **File > Open** and select the root folder of the project. IntelliJ recognises the Maven project.
2. Under **File > Project Structure > Project**, choose a JDK 21 as SDK.
3. If IntelliJ asks to enable annotation processing, for Lombok, accept.
4. Choose the run configuration **SPieGeL (local)** at the top of the window, and click **Run** or **Debug**. Docker has to be running.

That run configuration is shared through git, in the folder `.run`. To make one yourself, choose **Run > Edit Configurations… > + > Application**:

| Setting | Value | Why |
|---|---|---|
| Module | `spiegel-bootstrap` | |
| Main class | `be.vlaanderen.omgeving.spiegel.SpiegelApplication` | |
| VM options | `-Dspring.profiles.active=dev,local` | `dev` is the shared configuration, `local` your personal one |
| Working directory | `$PROJECT_DIR$/spiegel-bootstrap` | Spring Boot looks for `config/` and `compose.yaml` in the folder where it starts |
| Program arguments | `--spiegel.data-sources.fuseki.timeout=10m` | otherwise a breakpoint in a query gives `504` after 10 seconds |

A configuration of the type *Spring Boot* works too, with `dev,local` as active profiles.

## Debugging

**In IntelliJ**, set a breakpoint, start **SPieGeL (local)** with **Debug** and send a request. Good places for a breakpoint:

| Method | What happens there |
|---|---|
| `DocumentController.describe` | the whole course of a description |
| `RedirectController.redirect` | the `303` from `/id/` to `/doc/` |
| `FormatNegotiation.resolveMediaTypes` | the choice of the format from `_format` or `Accept` |
| `SparqlEndpointRepository.send` | the query to the triple store |
| `ProblemHandler.handle` | every error within Spring MVC |
| `ConfigurationMapper.map` | reading and checking the configuration, at start-up |

**With Maven**, SPieGeL waits until a debugger connects to port 5005:

```shell
mvn -pl spiegel-bootstrap -am spring-boot:run \
  -Dspring-boot.run.jvmArguments="-agentlib:jdwp=transport=dt_socket,server=y,suspend=y,address=5005"
```

In IntelliJ, connect with a run configuration of the type **Remote JVM Debug**, host `localhost` and port `5005`. The time-out of 10 seconds applies here. Set a longer one in `application-local.yml`:

```yaml
spiegel:
  data-sources:
    fuseki:
      timeout: 10m
```

**A test** is debugged in IntelliJ with the icon next to the test method, or with Maven, which then also waits on port 5005:

```shell
mvn -pl spiegel-bootstrap -am verify -Dtest='FormatTest#prefersTurtle' \
  -Dsurefire.failIfNoSpecifiedTests=false -Dmaven.surefire.debug
```

## Testing

### Automated tests

```shell
mvn verify                                            # everything

mvn -pl spiegel-bootstrap -am verify -Dtest=FormatTest \
  -Dsurefire.failIfNoSpecifiedTests=false             # one test class
```

In IntelliJ, use the icon next to a test class or method. The tests need neither Docker nor a running SPieGeL: they start their own, on a free port, with a data source that runs inside the test.

| Where | What |
|---|---|
| `spiegel-bootstrap` | the acceptance criteria, with real HTTP requests; the configuration; the architecture rules |
| `spiegel-adapter-in-rest` and the other modules | unit tests of parts with many cases |

The name of a test starts with the acceptance criterion that it proves, such as `AC-3.4`. The criteria are in the [specification](docs/specs/001-dereference-resource-as-rdf/spec.md).

### By hand

Start SPieGeL and use the [examples in the README](README.md#running-spiegel-locally). `curl -i` also shows the status and the headers. The [API contract](docs/specs/001-dereference-resource-as-rdf/contracts/api.md) says what to expect.

To see what is in the triple store, ask it directly:

```shell
curl http://localhost:3030/example/sparql -H 'Accept: text/turtle' \
  --data-urlencode 'query=DESCRIBE <http://localhost:8080/id/installatie/2>'
```

Every request has one entry in the log, with its status, duration and identifier. The body of an error has the same identifier, as `instance`.

## Before you open a pull request

- **Run `mvn verify`.** It also formats the Java code with google-java-format, so commit what it changes.
- **Write the test first**, and name the acceptance criterion in its `@DisplayName`.
- **Follow the [coding conventions](docs/adr/0030-coding-conventions.md).** Code and documentation are in British English.
- **Record a decision** that outlives your change in an [architecture decision record](docs/adr/README.md).
- **If you changed the documentation**, check it. Broken links fail the build:

    ```shell
    python3 -m venv .venv
    .venv/bin/pip install -r requirements-docs.txt
    .venv/bin/mkdocs build --strict     # or: .venv/bin/mkdocs serve, for a preview
    ```

- **This repository is public.** Commit no internal host names, credentials or personal data, not in test data either.
- **Report a vulnerability privately**, as described in the [security policy](SECURITY.md), and not in an issue or a pull request.

Pull requests from forks are not built automatically ([ADR 0003](docs/adr/0003-build-with-jenkins.md)), so say in yours that `mvn verify` passes.

## Troubleshooting

| Message or symptom | Cause and solution |
|---|---|
| `No Docker Compose file found in directory …` | SPieGeL started in the wrong folder. Set the working directory to `spiegel-bootstrap`. |
| `no tenant is configured` | SPieGeL started without a configuration. Use the profile `dev`, in the folder `spiegel-bootstrap`. |
| `Docker is not running` | Start Docker. |
| `Port 8080 was already in use` | Stop the other program, perhaps another SPieGeL, or [use another port](#changing-the-data-and-the-configuration). |
| `ports are not available: exposing port TCP 127.0.0.1:3030` | Another program uses port 3030, perhaps a Fuseki of your own. Stop it. |
| `504` while you are debugging | The time-out of the data source passed while you were at a breakpoint. [Make it longer](#debugging). |
| `Could not resolve dependencies` or `Module parents have been found which could not be found in the reactor` | Add `-am` to the Maven command, so that it also builds the other modules. |
| `No tests matching pattern …` | Add `-Dsurefire.failIfNoSpecifiedTests=false`, because the other modules do not have that test. |
