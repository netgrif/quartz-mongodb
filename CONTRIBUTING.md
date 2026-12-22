# How to contribute to quartz-mongodb

quartz-mongodb is a MongoDB-backed job store for the [Quartz scheduler](https://www.quartz-scheduler.org/).
This repository is the NETGRIF fork of [michaelklishin/quartz-mongodb](https://github.com/michaelklishin/quartz-mongodb),
maintained primarily as the persistent layer of the scheduler in the
[Netgrif Application Engine](https://github.com/netgrif/application-engine). The upstream project is no longer
maintained, so issues and pull requests for this fork belong to this repository.

## Ways you can contribute

First, make sure you've read the [code of conduct](CODE_OF_CONDUCT.md). TL;DR: be excellent to each other. Be calm, be
kind, help make this project a community where new faces feel welcome and old hands feel appreciated.

* Report a bug. If you've found something that does not work or does not make sense, let us know.
* Suggest a new feature or an improvement of the job store.
* Improve the documentation or the test suite.
* Submit a pull request with a fix or an enhancement.

### Reporting bugs

If you've found a bug, let us know about it.

* Search the [Issues](https://github.com/netgrif/quartz-mongodb/issues) to check we're not already tracking it.
* If you can't find an open issue that describes your
  problem, [open a new one](https://github.com/netgrif/quartz-mongodb/issues/new).
    * Include a **title and clear description**
    * Describe:
        * What you did (ideally with a code sample or executed steps)
        * What you expected to happen
        * What actually happened, including any error messages, stack traces or log output
    * Include the environment:
        * quartz-mongodb-connector version
        * Quartz version
        * Java version
        * MongoDB server version and topology (standalone, replica set, sharded cluster)
        * whether the scheduler runs in clustered mode
        * relevant `quartz.properties` (**remove passwords, connection strings with credentials and other secrets**)

### Reporting security vulnerabilities

Please do **not** report security vulnerabilities in public issues. Send them privately to
[oss@netgrif.com](mailto:oss@netgrif.com) with a description of the problem and steps to reproduce it.

### Contributing features

If you've got a great idea for a feature, start by checking
[issues](https://github.com/netgrif/quartz-mongodb/issues?q=is%3Aissue) to check we're not already tracking it, or
that your idea hasn't already been rejected.

If not, start by [opening an issue](https://github.com/netgrif/quartz-mongodb/issues/new) that describes your idea.
Do not be afraid of rejection, every excellent idea has to start somewhere. Give it a well described solution to the
problem which your proposition is trying to solve.

Keep in mind that this project implements the Quartz `JobStore` contract. Features should follow the behavior of
the Quartz reference implementations (e.g. `RAMJobStore`, `JobStoreSupport`) wherever possible.

## Pull requests

### Development setup

You will need:

* JDK 11 (the project is built and tested with Java 11 and must stay compatible with it)
* Maven 3
* MongoDB 4.2 or newer running on `localhost:27017` (required by the integration tests);
  CI tests against MongoDB 7.0 and 8.0

Build the project and run all tests with:

``` shell
mvn clean verify
```

Use `-Dmongodb.port=<port>` to run the tests against a MongoDB instance on a different port.

The tests use the database `quartz_mongodb_test`, which is **dropped and purged** during the test run. Do not point
them to a MongoDB instance with data you want to keep, and do not run several test runs against the same instance
in parallel.

### Guidelines

* Fork the repository and create a branch from `master`.
* Keep pull requests focused, one fix or feature per pull request.
* Do not use Java APIs newer than Java 11 in production or test code.
* Add or update tests for every change. Tests are written in Java with JUnit 5 and Mockito:
    * unit tests next to the tested class in `com.netgrif.quartz.mongodb` (and its sub-packages),
    * integration tests that use `MongoDBJobStore` or a running scheduler in `com.netgrif.quartz.mongodb.it`.
* Keep configuration keys (`org.quartz.jobStore.*`) and public API backward compatible. If a breaking change is
  unavoidable, explain it in the pull request.
* Update the [README](README.md) when you change configuration or behavior visible to users.
* Add an entry to the `Unreleased` section of the [CHANGELOG](CHANGELOG.md).
* Make sure `mvn clean verify` passes locally; the pull request build on GitHub Actions has to pass before merging.

### Commit messages

Use the [Conventional Commits](https://www.conventionalcommits.org/) format:

```
<type>(<scope>): <short summary in imperative>

<optional body with details>
```

for example `fix(jobstore): escape regex characters in group matchers`. If the change relates to a NETGRIF issue
tracker ticket, reference it in the pull request title, e.g. `[NAE-1234] Fix group matching`.

## License

By contributing to this project you agree that your contributions will be licensed under the
[Apache License 2.0](LICENSE.txt), the same license that covers the project.
