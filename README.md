# A MongoDB-based store for Quartz

[![Maven Central](https://img.shields.io/maven-metadata/v?metadataUrl=https%3A%2F%2Frepo1.maven.org%2Fmaven2%2Fcom%2Fnetgrif%2Fquartz-mongodb-connector%2Fmaven-metadata.xml&label=Maven%20Central)](https://central.sonatype.com/artifact/com.netgrif/quartz-mongodb-connector)
[![Build](https://github.com/netgrif/quartz-mongodb/actions/workflows/pr-build.yml/badge.svg?branch=master)](https://github.com/netgrif/quartz-mongodb/actions/workflows/pr-build.yml)
[![License](https://img.shields.io/github/license/netgrif/quartz-mongodb)](LICENSE.txt)
![Java](https://img.shields.io/badge/Java-11%2B-blue)
![MongoDB](https://img.shields.io/badge/MongoDB-7.0%20%7C%208.0-green)

## Disclaimer

This project is a fork of the repository https://github.com/michaelklishin/quartz-mongodb, created to fix some issues
with Quartz usage with MongoDB as a persistent layer. It is maintained by [NETGRIF](https://netgrif.com) primarily for
the needs of the Netgrif Application Engine.
This repository is work in progress and should not be used outside Netgrif or in production environment.

All credit for the original design and implementation belongs to the authors of the upstream project
(see [Project Origins](#project-origins)).

## What is This?

This is a MongoDB-backed job store for the [Quartz scheduler](https://www.quartz-scheduler.org/).
It supports all Quartz trigger types, clustering and both serialized (`base64`) and plain job data storage.

## Compatibility

| Component           | Version                        |
|---------------------|--------------------------------|
| Java                | 11 or newer                    |
| Quartz              | 2.5.2                          |
| MongoDB Java driver | 5.17.0 (`mongodb-driver-sync`) |
| MongoDB server      | 4.2 or newer (tested with 7.0 and 8.0) |

## Maven Artifacts

Artifacts are released to [Maven Central](https://central.sonatype.com/artifact/com.netgrif/quartz-mongodb-connector)
and to [GitHub Packages](https://github.com/netgrif/quartz-mongodb/packages).

With Maven:

``` xml
<dependency>
    <groupId>com.netgrif</groupId>
    <artifactId>quartz-mongodb-connector</artifactId>
    <version>1.1.0</version>
</dependency>
```

With Gradle:

``` groovy
implementation "com.netgrif:quartz-mongodb-connector:1.1.0"
```

The connector brings Quartz and the MongoDB driver as transitive dependencies. Logging uses SLF4J 2.x, so make sure
your application provides an SLF4J 2 compatible binding (e.g. Logback 1.3+).

## Usage

Like most things in Quartz, this job store is configured via a property file, `quartz.properties`:

``` ini
# Use the MongoDB store
org.quartz.jobStore.class=com.netgrif.quartz.mongodb.MongoDBJobStore
# MongoDB URI (optional if 'org.quartz.jobStore.addresses' is set)
org.quartz.jobStore.mongoUri=mongodb://localhost:27017
# comma separated list of mongodb hosts/replica set seeds (optional if 'org.quartz.jobStore.mongoUri' is set)
org.quartz.jobStore.addresses=host1,host2
# database name
org.quartz.jobStore.dbName=quartz
# Will be used to create collections like mycol_jobs, mycol_triggers, mycol_calendars, mycol_locks
# (defaults to 'quartz', i.e. quartz_jobs, quartz_triggers, ...)
org.quartz.jobStore.collectionPrefix=mycol
# thread count setting is ignored by the MongoDB store but Quartz requires it
org.quartz.threadPool.threadCount=1
```

When using `addresses`, credentials can be provided separately:

``` ini
org.quartz.jobStore.username=quartz
org.quartz.jobStore.password=secret
# authentication database (defaults to 'dbName')
org.quartz.jobStore.authDbName=admin
```

The store can also be created programmatically with an existing `MongoClient`, `MongoDatabase` or `MongoConnector`
via the corresponding `MongoDBJobStore` constructors.

### MongoDB Client Options

Additional client options can be set with `org.quartz.jobStore.<option>`:

| Option                                                                                    | Description                                  |
|-------------------------------------------------------------------------------------------|----------------------------------------------|
| `mongoOptionMaxConnections`                                                               | maximum connection pool size                 |
| `mongoOptionConnectTimeoutMillis`                                                         | connect timeout                              |
| `mongoOptionReadTimeoutMillis`                                                            | socket read timeout                          |
| `mongoOptionSocketKeepAlive`                                                              | socket keep-alive                            |
| `mongoOptionEnableSSL`                                                                    | enable TLS                                   |
| `mongoOptionSslInvalidHostNameAllowed`                                                    | allow invalid host names in TLS certificates |
| `mongoOptionTrustStorePath`, `mongoOptionTrustStorePassword`, `mongoOptionTrustStoreType` | trust store for TLS                          |
| `mongoOptionKeyStorePath`, `mongoOptionKeyStorePassword`, `mongoOptionKeyStoreType`       | key store for TLS                            |
| `mongoOptionWriteConcernW`                                                                | write concern `w` value                      |
| `mongoOptionWriteConcernTimeoutMillis`                                                    | write concern timeout (defaults to 5000 ms)  |

### Error Handling in Clustered Mode

When running in clustered mode, the store will periodically check in
with the cluster. Should that operation fail, the store needs to
decide what to do:

* Shut down
* Do nothing and optimistically proceed

Different strategies make sense in different scenarios. Pausing Quartz would
be optimal but this job store currently doesn't have that option.

The `org.quartz.jobStore.checkInErrorHandler` property controls the error handler
implementation.

To shut down the JVM (which is the default), add the following key to `quartz.properties`

    org.quartz.jobStore.checkInErrorHandler=com.netgrif.quartz.mongodb.cluster.KamikazeErrorHandler

to ignore the failure:

    org.quartz.jobStore.checkInErrorHandler=com.netgrif.quartz.mongodb.cluster.NoOpErrorHandler

> **Note:** In the current implementation the error handler is invoked only after the check-in fails
> 10 times in a row with a write concern error. Other check-in failures are only logged
> (see [Known Limitations](#known-limitations)).

### Clojure and Quartzite

If you use [Quartzite](http://clojurequartz.info) or want your job classes to be available
to Clojure code, use:

    org.quartz.jobStore.class=com.netgrif.quartz.mongodb.DynamicMongoDBJobStore

(this assumes Clojure jar is on classpath).

### Job Data Storage

By default you are allowed to pass any `java.io.Serializable` objects inside `JobDataMap`.
It will be serialized and stored as a `base64` string.

If your `JobDataMap` only contains simple types, it may be stored directly inside MongoDB to save some performance.

``` ini
org.quartz.jobStore.jobDataAsBase64=false
```

### Group Matchers

Group values used in `GroupMatcher` (`groupEquals`, `groupStartsWith`, `groupEndsWith`, `groupContains`)
are matched literally, the same way as in the Quartz in-memory `RAMJobStore`. Regular expression
metacharacters (e.g. `.` or `$`) in group names have no special meaning.

## Clustering

To enable clustering set the following property:

``` ini
# turn clustering on:
org.quartz.jobStore.isClustered=true

# Must be unique for each node or AUTO to use autogenerated:
org.quartz.scheduler.instanceId=AUTO
# org.quartz.scheduler.instanceId=node1

# The same cluster name on each node:
org.quartz.scheduler.instanceName=clusterName
```

Each node in a cluster must have the same properties, except *instanceId*.
To setup other clusters use different collection prefix:

``` ini
org.quartz.jobStore.collectionPrefix=yourCluster
```

Different time settings for cluster operations:

``` ini
# Frequency (in milliseconds) at which this instance checks-in to cluster.
# Affects the rate of detecting failed instances.
# Defaults to 7500 ms.
org.quartz.jobStore.clusterCheckinInterval=10000

# Time in millis after which a trigger can be considered as expired.
# Defaults to 10 minutes:
org.quartz.jobStore.triggerTimeoutMillis=1200000

# Time in millis after which a job can be considered as expired.
# Defaults to 10 minutes:
org.quartz.jobStore.jobTimeoutMillis=1200000

# Time limit in millis after which a trigger should be treated as misfired.
# Defaults to 5000 ms.
org.quartz.jobStore.misfireThreshold=10000

# WriteConcern timeout in millis when writing in Replica Set.
# Defaults to 5000 ms.
org.quartz.jobStore.mongoOptionWriteConcernTimeoutMillis=10000
```

## Known Limitations

* `storeCalendar(..., updateTriggers = true)` is not supported and throws `UnsupportedOperationException`.
* In clustered mode the check-in error handler is not invoked for generic check-in failures, only after
  repeated write concern errors (see [Error Handling in Clustered Mode](#error-handling-in-clustered-mode)).

## Changes in 1.1.0

* Upgraded to Quartz 2.5.2 (implements the new `JobStore` methods `getJobDetails`
  and `getTriggersByJobAndTriggerGroup`), MongoDB Java driver 5.17.0 and SLF4J 2.0.
* Group matcher values are matched literally instead of being interpreted as regular expressions.
* `removeJobs` / `removeTriggers` now return `true` when all given keys were found and removed.
* Test suite migrated from Groovy/Spock to Java (JUnit 5 and Mockito).
* CI tests against MongoDB 7.0 and 8.0.

See [CHANGELOG.md](CHANGELOG.md) for the complete history of the fork.

## Building and Testing

Requirements:

* JDK 11
* Maven 3
* MongoDB running on `localhost:27017` (needed by the integration tests; tested with MongoDB 7.0 and 8.0)

``` shell
mvn clean verify
```

To run the tests against a MongoDB instance on another port, e.g. a disposable MongoDB 7.0 container:

``` shell
docker run -d --rm --name quartz-mongo7 -p 27018:27017 mongo:7.0
mvn clean verify -Dmongodb.port=27018
docker stop quartz-mongo7
```

The tests use the database `quartz_mongodb_test`, which is dropped and purged during the test run,
so do not point them to a database with data you want to keep. Tests are written in Java with
JUnit 5 and Mockito; integration tests live in the package `com.netgrif.quartz.mongodb.it`.

## Continuous Integration

CI runs on [GitHub Actions](https://github.com/netgrif/quartz-mongodb/actions): every pull request and every push
to `master` is built and tested against MongoDB 7.0 and 8.0, and published releases are deployed to Maven Central
and GitHub Packages. Dependency updates are proposed by [Dependabot](.github/dependabot.yml).

## Contributing

Bug reports, ideas and pull requests are welcome. Please read [CONTRIBUTING.md](CONTRIBUTING.md)
and follow the [Code of Conduct](CODE_OF_CONDUCT.md).

## Copyright & License

Original work (c) Michael S. Klishin, Alex Petrov, 2011-2020.
Modifications (c) NETGRIF, s.r.o., 2023-2026.

Licensed under the [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0.html),
see [LICENSE.txt](LICENSE.txt) and [NOTICE.txt](NOTICE.txt).

## FAQ

### Project Origins

The project was originally started by MuleSoft. It supports all Quartz trigger types and
tries to be as feature complete as possible.

It was later developed as a separate project by Michael S. Klishin and contributors at
https://github.com/michaelklishin/quartz-mongodb, which this repository is a fork of.

### Why the Fork? (upstream)

The following note comes from the upstream project:

> MuleSoft developers did not respond to attempts to submit pull
> requests for several months. As more and more functionality was added
> and implementation code refactored, I decided to completely separate
> this fork form GitHub forks network because the project is now too
> different from the original one. All changes were made with respect to
> the Apache Public License 2.0.

### Why the NETGRIF Fork?

The NETGRIF fork exists to keep the store working with current versions of Quartz and the MongoDB Java driver
and to fix issues found while using it as the persistent layer of the Netgrif Application Engine.
