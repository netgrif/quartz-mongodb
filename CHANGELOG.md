# Changelog

All notable changes to the NETGRIF fork of quartz-mongodb are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

Maven coordinates since 1.0.0-RC.1: `com.netgrif:quartz-mongodb-connector`.
For the history before the fork see [Upstream history](#upstream-history).

## [Unreleased]

## [1.1.0] - 2026-12-22

### Added
- Implementation of the `JobStore` methods introduced in Quartz 2.5:
  `getJobDetails(GroupMatcher<JobKey>)` and `getTriggersByJobAndTriggerGroup(GroupMatcher<JobKey>, GroupMatcher<TriggerKey>)`.
  `getTriggersByJobGroup` and `getTriggersByTriggerGroup` use the Quartz default implementations on top of it.
- Integration tests for the new group queries, literal group matching and bulk removal.
- `NOTICE.txt` with attribution of the original authors; `LICENSE.txt` and `NOTICE.txt` are packaged in `META-INF`
  of the jar.
- Dependabot configuration for Maven dependencies and GitHub Actions (JUnit major updates ignored, Java 11 baseline).
- MongoDB port used by the tests is configurable with `-Dmongodb.port` (defaults to 27017).
- README badges (Maven Central, build, license, Java, MongoDB) and a `CODE_OF_CONDUCT.md` / `CONTRIBUTING.md` for this project.

### Changed
- Upgraded Quartz 2.3.2 → 2.5.2 (Quartz now requires Java 11).
- Upgraded MongoDB Java driver 5.6.4 → 5.17.0 (minimum MongoDB server version remains 4.2).
- Upgraded SLF4J API 1.7.21 → 2.0.17. Applications need an SLF4J 2 compatible binding (e.g. Logback 1.3+).
- **Behavior change:** group values in `GroupMatcher` (`groupStartsWith`, `groupEndsWith`, `groupContains`)
  are matched literally, as in Quartz `RAMJobStore`. Regular expression metacharacters are escaped.
- **Behavior change:** `removeJobs` and `removeTriggers` return `true` when all given keys were found and removed
  (previously always `false`). All existing keys are removed even if some keys are missing.
- JUnit (5.14.5) and Mockito (5.25.0) versions are managed via BOMs; upgraded maven-surefire-plugin (3.7.0),
  maven-source-plugin (3.4.0), maven-javadoc-plugin (3.12.0), maven-gpg-plugin (3.2.8)
  and central-publishing-maven-plugin (0.12.0).
- Migrated the whole test suite from Groovy/Spock to Java (JUnit 5 + Mockito). All tests live in
  `com.netgrif.quartz.mongodb`, integration tests in `com.netgrif.quartz.mongodb.it`. The suite grew from 21 to 84 tests,
  including tests that were not executed since the Gradle → Maven migration (DAOs, trigger converter, expiry calculator,
  clustered failover, `MongoDBJobStore` and Quartz integration tests).
- CI workflows updated: `actions/checkout` v7, `actions/setup-java` v6 with Temurin JDK 11 and built-in Maven cache,
  tests run against a MongoDB 7.0 / 8.0 matrix (previously 4.4); the pull request build also runs on pushes to `master`;
  redundant build/test steps and unused release steps removed.
- `LICENSE.txt` now contains the full Apache License 2.0 text with the copyright of the original authors
  and NETGRIF (2023-2026).
- README rewritten to reflect the current state of the fork (coordinates, compatibility, configuration, known limitations).

### Fixed
- Build failure against Quartz 2.5 (`JobDetail#isConcurrentExectionDisallowed` renamed to `isConcurrentExecutionDisallowed`).
- Release builds on JDK 11: removed the unused (skipped) `spring-boot-maven-plugin` from the `github-publish`
  and `ossrh-publish` profiles, its 4.x versions require Java 17.
- `JobDataConverterTest` fixtures no longer depend on the JDK used for compilation (explicit `serialVersionUID`),
  and its map assertion now actually compares values.

### Removed
- Test dependencies Groovy, Spock, cglib-nodep, joda-time and Lombok; the explicit objenesis dependency.
- Unused `dependencyManagement` pins for c3p0 and mchange-commons-java (no longer pulled by Quartz 2.5)
  and for Groovy transitive dependencies (Jackson, Ant, JLine).
- Unused test resources referencing the pre-fork `com.novemberain` packages.

### Known issues
- `CheckinTask` does not invoke the check-in error handler on generic check-in failures, only after 10 consecutive
  write concern errors (since 1.0.0-RC.1). The corresponding test is disabled until the behavior is decided.

## [1.0.2] - 2026-06-29

### Security
- Fix dependency vulnerabilities ([NAE-2417], [#3]):
  - upgraded MongoDB Java driver 4.7.1 → 5.6.4,
  - pinned Quartz transitive dependencies c3p0 0.12.0 and mchange-commons-java 0.4.0.

## [1.0.1] - 2025-12-08

### Security
- Upgrade vulnerable and deprecated dependencies ([NAE-2293], [#2]):
  - commons-codec 1.10 → 1.14,
  - commons-lang3 3.8 → 3.20.0,
  - Clojure 1.10.0 → 1.11.2.

## [1.0.0] - 2025-06-25

First stable release of the NETGRIF fork.

### Changed
- Publishing to Maven Central moved from OSSRH (`s01.oss.sonatype.org`) to the Sonatype Central Portal
  using `central-publishing-maven-plugin`; release workflow uses the `central` server id.
- Release artifacts include sources and Javadoc JARs.

## [1.0.0-RC.1] - 2024-01-18

First release of the NETGRIF fork ([#1]), based on upstream `2.2.0-SNAPSHOT`
(commit `1f62492`, Quartz 2.3.2, MongoDB Java driver 4.7.1).

### Changed
- **Breaking:** build migrated from Gradle to Maven; artifact published as `com.netgrif:quartz-mongodb-connector`
  (previously `com.novemberain:quartz-mongodb`), compiled for Java 11.
- **Breaking:** Java package renamed from `com.novemberain.quartz.mongodb` to `com.netgrif.quartz.mongodb`.
  Configuration such as `org.quartz.jobStore.class` must use the new class names.
- `CheckinTask` retries the cluster check-in up to 10 times on `MongoWriteConcernException` with an increasing delay
  and invokes the error handler only when all retries fail. Other check-in failures are logged
  (previously any `MongoException` invoked the error handler).
- Part of the tests rewritten from Groovy/Spock to Java/JUnit 5.
- CI moved from Travis CI to GitHub Actions (pull request build, release publishing to GitHub Packages and Maven Central).

### Added
- `ExternalMongoConnector(MongoClient, String dbName)` constructor.
- Maven profiles `github-publish` and `ossrh-publish`.

### Removed
- Gradle build, Travis CI configuration and `CONTRIBUTING.md`.

## Upstream history

This project is a fork of [michaelklishin/quartz-mongodb](https://github.com/michaelklishin/quartz-mongodb),
originally started by MuleSoft. The upstream project is no longer maintained; its last published release was
`2.2.0-rc2` (2020-07-24). Changes made before the fork are available in the git history of this repository
and in the upstream repository.

[NAE-2293]: https://github.com/netgrif/quartz-mongodb/pull/2
[NAE-2417]: https://github.com/netgrif/quartz-mongodb/pull/3
[#1]: https://github.com/netgrif/quartz-mongodb/pull/1
[#2]: https://github.com/netgrif/quartz-mongodb/pull/2
[#3]: https://github.com/netgrif/quartz-mongodb/pull/3
[Unreleased]: https://github.com/netgrif/quartz-mongodb/compare/v1.1.0...HEAD
[1.1.0]: https://github.com/netgrif/quartz-mongodb/compare/v1.0.2...v1.1.0
[1.0.2]: https://github.com/netgrif/quartz-mongodb/compare/v1.0.1...v1.0.2
[1.0.1]: https://github.com/netgrif/quartz-mongodb/compare/v1.0.0...v1.0.1
[1.0.0]: https://github.com/netgrif/quartz-mongodb/compare/v1.0.0-RC.1...v1.0.0
[1.0.0-RC.1]: https://github.com/netgrif/quartz-mongodb/commits/v1.0.0-RC.1
