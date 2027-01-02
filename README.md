# Code checks

Checks and scoring for an agent's final workspace, usable by ACE and by a coding factory as its validator.

It's designed as part of ACE v2: see [ACE v2 Domain Model][design].

## The API

The checks' contract is an OpenAPI document, [`checks.yaml`][contract], at version 1.0.0, which isn't released yet. A
client asks for a score of a final workspace against a task's checks, with one scoring method. It uploads the final
workspace, and the check files and golden results when the task has them. Then it waits for the score. Before an agent's
run, a client may validate a score's request without creating the score. Each check runs in a new sandbox, through the
sandbox API 1.2, with the check files read-only. Each client has a client key of its own, and sees only its own scores.
[`docs/problems.md`](docs/problems.md) explains each error.

A client key is `cck_` and 43 base64url characters. The checks component's configuration holds only each key's SHA-256
hash. To make a key and its hash:

```sh
key="cck_$(openssl rand -base64 32 | tr '+/' '-_' | tr -d '=')"
printf '%s' "$key" | shasum -a 256 | cut -d ' ' -f 1
```

Give the key to the client, and put the hash, 64 lowercase hex digits, in the checks component's configuration. Give the
client a byte quota and a quota of unfinished scores too, or the checks component refuses to start. A client holds at
most two keys, so that it can rotate them. The configuration's own key comes with the checks component itself.

Three parts come after the review's fix pull requests, as [the plan][plan] splits them:
- the scoring methods' list;
- COMPARE checks;
- the rest of the feedback for the user who started the run: each check's failure message and its failure category.

`./gradlew build` validates the document, and generates and compiles the Spring server and client interfaces from it.
It also runs the tests, and JaCoCo's coverage gate: 90% of lines and 80% of branches. Generated code doesn't count, so
the gate measures nothing until the first hand-written class. CI sends the coverage report to Codecov. Its
`codecov/patch` check needs 90% of each pull request's new and changed lines covered. Codecov refuses a report that
holds no class, so until the first hand-written class, CI posts `codecov/patch` as passing with Codecov's
`empty-upload` command.

The gate also runs for a module without tests, and counts each of its classes as missed.
So once a class is hand-written, `./gradlew build -x test` fails the gate.
`./gradlew assemble` is the build without tests. CI fails when a passing build wrote no coverage report.

A response may gain properties in a minor version. So a client's JSON mapper must accept properties that it doesn't
know. Jackson 3's mappers, Spring's included, accept them by default. Jackson 2's `ObjectMapper` refuses them, so a
Jackson 2 client turns its `FAIL_ON_UNKNOWN_PROPERTIES` off. `ResponseEvolutionTest` reads a problem with an unknown
property, and one with an unknown code, through Spring's converter.

The `checks-api` jar holds the document, the problems page and the generated code, at the contract's version. The
build needs Java 21.

## License

The checks component is source-available under [the Prosperity Public License 3.0.0](LICENSE.md). It isn't open source.

- **Free for noncommercial use:** personal research, study, hobby projects and amateur pursuits, and use by charities,
  educational institutions, public research organizations and government institutions, as the license lists them.
- **A thirty-day trial for commercial use:** one trial per company, for all its personnel.
- **After the trial, commercial use needs a commercial license:** see [strgm-ai.com](https://strgm-ai.com).

Third-party files keep their own licenses. Gradle's wrapper (`gradlew`, `gradlew.bat` and `gradle/wrapper/`) is
under the Apache License 2.0, and each dependency is under its own license.

[design]: https://github.com/StrGm-AI-Ltd/agentic-coding-evaluation/wiki/ACE-v2-Domain-Model
[contract]: checks-api/src/main/resources/static/openapi/checks.yaml
[plan]: https://github.com/StrGm-AI-Ltd/agentic-coding-evaluation/issues/753#issuecomment-8031373743
