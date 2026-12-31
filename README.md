<p align="center"><img src="assets/logo/diwan-database.svg" alt="Diwan Database logo" width="128"></p>

<p align="center">
  <a href="https://github.com/diwan-dev/diwan-database/actions/workflows/ci.yml"><img src="https://github.com/diwan-dev/diwan-database/actions/workflows/ci.yml/badge.svg" alt="Build"></a>
  <a href="https://central.sonatype.com/artifact/org.aristonis/diwan-database"><img src="https://img.shields.io/maven-central/v/org.aristonis/diwan-database?label=Maven%20Central" alt="Maven Central"></a>
  <a href="https://central.sonatype.com/artifact/org.aristonis/diwan-database"><img src="https://api.scarf.sh/v2/packages/Aristonis/38feb6f4-49b9-4585-95b3-bd1d102da89b/downloads-badge" alt="Maven Central downloads (core module)"></a>
  <a href="https://github.com/diwan-dev/diwan-database/releases/latest"><img src="https://img.shields.io/github/v/release/diwan-dev/diwan-database?label=release" alt="Latest release"></a>
  <a href="https://github.com/diwan-dev/diwan-database/releases"><img src="https://img.shields.io/github/downloads/diwan-dev/diwan-database/total?label=GitHub%20downloads" alt="GitHub downloads"></a>
  <a href="https://github.com/diwan-dev/diwan-database/stargazers"><img src="https://img.shields.io/github/stars/diwan-dev/diwan-database?style=flat" alt="GitHub stars"></a>
  <a href="https://javadoc.io/doc/org.aristonis/diwan-database"><img src="https://javadoc.io/badge2/org.aristonis/diwan-database/javadoc.svg" alt="Javadoc"></a>
  <a href="https://github.com/diwan-dev/diwan-database/commits"><img src="https://img.shields.io/github/last-commit/diwan-dev/diwan-database" alt="Last commit"></a>
  <a href="https://github.com/diwan-dev/diwan-database/issues"><img src="https://img.shields.io/github/issues/diwan-dev/diwan-database" alt="Open issues"></a>
  <a href="https://github.com/diwan-dev/diwan-database/graphs/contributors"><img src="https://img.shields.io/github/contributors/diwan-dev/diwan-database" alt="Contributors"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-blue" alt="License: MIT"></a>
  <img src="https://img.shields.io/badge/Java-17%2B-orange" alt="Java 17+">
  <img src="https://img.shields.io/badge/Android-API%2028%2B-3DDC84" alt="Android API 28+">
  <a href="https://aristonis.org/open-source/diwan-database/docs/main/home"><img src="https://img.shields.io/badge/docs-site-indigo" alt="Docs"></a>
</p>

# Diwan Database

Diwan Database is a database layer for Java. It uses Java's own idioms (`Optional`,
`java.time`, try-with-resources, unchecked exceptions).

It covers a connection with nested transactions and savepoints, a schema builder, a query builder,
migrations, and models with relations. Its only runtime dependencies are `diwan-collections` and
`diwan-contracts`.

## Modules

| Module | Adds |
|---|---|
| `diwan-database` | Connection, JDBC adapter, schema and query builders, migrator. |
| `diwan-database-sqlite` | The SQLite grammars, schema and engine rules. |
| `diwan-database-sqlite-jdbc` | The `SQLiteConnector` for JVM apps; brings the xerial SQLite JDBC driver. |
| `diwan-database-pgsql` | The PostgreSQL grammars and the migration lock. |
| `diwan-database-eloquent` | Models, relations, eager loading, scopes and soft deletes. |
| `diwan-database-android` | A driver over Android's own `SQLiteDatabase`. |
| `diwan-database-testing` | Test helpers, such as `RefreshDatabase` and database assertions. |

`diwan-database` brings in `diwan-collections` and `diwan-contracts`; no extra dependency lines are needed.

All of them are published as `org.aristonis:<module>:0.8.0`.

```kotlin
implementation("org.aristonis:diwan-database:0.8.0")
implementation("org.aristonis:diwan-database-sqlite-jdbc:0.8.0") // SQLite on the JVM; or -pgsql, plus the PostgreSQL JDBC driver
implementation("org.aristonis:diwan-database-eloquent:0.8.0") // optional
```

```xml
<dependency>
  <groupId>org.aristonis</groupId>
  <artifactId>diwan-database</artifactId>
  <version>0.8.0</version>
</dependency>
<dependency>
  <groupId>org.aristonis</groupId>
  <artifactId>diwan-database-sqlite-jdbc</artifactId>
  <version>0.8.0</version>
</dependency>
```

On Android, use `diwan-database-android` with `diwan-database-sqlite` instead of the JVM module; see
the [Android guide](https://aristonis.org/open-source/diwan-database/docs/main/android).

## Platforms

- Java 17 or later. The JAR is plain Java 17 bytecode, tested on JDK 17, 21 and 25.
- Android 9 (API 28) or later, through `diwan-database-android`. The build checks the core against
  the Android 28 API.
- Spring, through a `JdbcConnectionProvider` that reports Spring's transaction, so Diwan nests
  inside it with savepoints instead of committing it.
- Databases: SQLite, PostgreSQL and Android's SQLite.

## Quick start

```java
// DatabaseConfigFile holds every key and default; env gives the values it reads.
ConfigSource env = new MapSource(Map.of("DB_CONNECTION", "sqlite", "DB_DATABASE", "app.db"));
DatabaseManager manager = DatabaseManager.builder()
        .config(DatabaseConfig.from(new DatabaseConfigFile(), env))
        .connector(new SQLiteConnector())
        .build();

// Migration: run what is pending, one transaction per migration.
Migrator.of(manager, manager.getDefaultConnection())
        .add(new CreateUsersTable()).build().run();

// Query builder.
QueryFactory db = manager.query();
db.table("users").insert(Map.of("email", "ada@example.com"));
Rows rows = db.table("users")
        .where("email", "like", "%@example.com")
        .orderByDesc("id")
        .get();

// Model: one class per table, no reflection or annotations.
public final class User extends Model {
    public static final ModelQuery<User> query = ModelQuery.of(User.class, User::new);

    @Override
    protected List<String> fillable() {
        return List.of("name", "email");
    }
}
User ada = User.query.on(db).create(Map.of("name", "Ada", "email", "ada@example.com"));
```

`DatabaseConfig.from` takes a config file and a
`org.aristonis.diwan.contracts.config.ConfigSource`. The file,
`org.aristonis.diwan.database.config.DatabaseConfigFile`, is the one place for every key and
default. It names three connections, `sqlite`, `pgsql` and `android`, and `DB_CONNECTION` picks
the default one (`sqlite` when unset). The source only answers the `DB_...` names the file reads. An app that keeps all its config in one
diwan-config `MapConfigRepository`, built with `DatabaseConfigFile` among its files, passes it alone
instead: `DatabaseConfig.from(config)`.
The diwan-config package gives ready sources (map, env, properties file, layered, `${VAR}`); with only
diwan-database you write this small class:

```java
final class MapSource implements ConfigSource {
    private final Map<String, String> entries;
    private final String branch;

    MapSource(Map<String, String> entries) { this(new HashMap<>(entries), ""); }

    private MapSource(Map<String, String> entries, String branch) {
        this.entries = entries;
        this.branch = branch;
    }

    @Override public String prefix() { return branch; }

    @Override public Optional<String> get(String key) {
        String full = ConfigKeys.requireKey(ConfigKeys.join(branch, key));
        return Optional.ofNullable(entries.get(full));
    }

    @Override public Set<String> keys(String prefix) {
        String full = ConfigKeys.requirePrefix(ConfigKeys.joinPrefix(branch, prefix));
        List<String> head = full.isEmpty() ? Collections.emptyList() : ConfigKeys.segments(full);
        Set<String> names = new TreeSet<>();
        for (String key : entries.keySet()) {
            List<String> parts = ConfigKeys.segments(key);
            if (parts.size() > head.size() && parts.subList(0, head.size()).equals(head)) {
                names.add(parts.get(head.size()));
            }
        }
        return Collections.unmodifiableSet(names);
    }

    @Override public ConfigSource snapshot(String prefix) {
        String full = ConfigKeys.requirePrefix(ConfigKeys.joinPrefix(branch, prefix));
        return new MapSource(entries, full);
    }
}
```

Check it in a test (test scope `org.aristonis:diwan-contracts-testing`):

```java
new ConfigSourceContract(MapSource::new).verifyAll();
```

Switching to PostgreSQL sets `DB_CONNECTION=pgsql` with `DB_DATABASE`, `DB_USERNAME` and
`DB_PASSWORD` (and `DB_HOST` and `DB_PORT` when they are not `127.0.0.1` and `5432`), and
registers `PostgresConnector`. A value is checked when the connection that reads it is opened, so a
bad value of a connection you do not use stops nothing.

To change a key or a default, to rename a connection, or to use two connections of one driver,
copy `DatabaseConfigFile` into your app's own config package, edit the copy and pass it to `from`.
Keep its `foreign_keys` key: without it SQLite runs with foreign keys off. Without a manager, build a `Connection` and take the
factories from the grammar module: `SQLiteQuery.of(connection)`, `SQLiteSchema.of(connection)`,
`PostgresQuery.of(connection)`, `PostgresSchema.of(connection)`.

Inside a transaction, pass the connection you were handed (`tx`) to everything the work calls. The
outer connection refuses calls from inside its own transaction, because they would run outside it.
Always open a cursor in try-with-resources: one that is neither read to the end nor closed keeps
its connection.

## Documentation

The guides live at <https://aristonis.org/open-source/diwan-database/docs/main/home>.

| Guide | Covers |
|---|---|
| [Connections](https://aristonis.org/open-source/diwan-database/docs/main/connections-and-transactions) | Running SQL, transactions, pretend mode, the manager. |
| [Query builder](https://aristonis.org/open-source/diwan-database/docs/main/query-builder) | Reads, writes, joins, pagination, cursors. |
| [Schema](https://aristonis.org/open-source/diwan-database/docs/main/schema-builder) | Tables, columns, indexes, checks, `change()`. |
| [Migrations](https://aristonis.org/open-source/diwan-database/docs/main/migrations) | The migrator, rollback, status, locks. |
| [Models](https://aristonis.org/open-source/diwan-database/docs/main/models) | Casts, accessors, events, scopes. |
| [Relations](https://aristonis.org/open-source/diwan-database/docs/main/relations) | Has-many, many-to-many, morph, eager loading. |
| [Android](https://aristonis.org/open-source/diwan-database/docs/main/android) | The driver, R8, thread rules. |
| [Design choices](https://aristonis.org/open-source/diwan-database/docs/main/differences-from-laravel) | Behaviours to know up front. |
| [Errors](https://aristonis.org/open-source/diwan-database/docs/main/errors-and-exceptions) | Exception types and how to handle them. |

In this repository, `docs/` holds the living behavior pages, the requirements, the design and the
decision records:

- [System design](docs/architecture/system-design.md) and [connection design](docs/architecture/connection-design.md)
- Behavior: [connection](docs/behavior/connection/README.md), [schema](docs/behavior/schema/README.md),
  [query](docs/behavior/query/README.md), [migrations](docs/behavior/migrations/README.md),
  [migrator](docs/behavior/migrator/README.md), [models](docs/behavior/eloquent/README.md)
- [Decision records](docs/adr/)
- [Documentation standard](docs/documentation-standard.md)

## For coding agents

The [`ai/`](ai/README.md) folder has an `AGENTS.md` rules file and one skill per task (usage, query
builder, migrations, models and relations, Android, reporting an issue). Copy them into your
project so an agent writes correct Diwan code. The same material is at
<https://aristonis.org/open-source/diwan-database/docs/main/overview>.

## Security

Report a vulnerability privately through [GitHub private vulnerability reporting](https://github.com/diwan-dev/diwan-database/security/advisories/new), never as a public issue. See [SECURITY.md](SECURITY.md).

## Project

- [Changelog](CHANGELOG.md), [unreleased changes](CHANGELOG_UNRELEASED.md) and [releases](https://github.com/diwan-dev/diwan-database/releases)
- [Roadmap](ROADMAP.md): what is planned next
- License: MIT, see [LICENSE](LICENSE).
- Contributing: see [CONTRIBUTING.md](CONTRIBUTING.md) and the [code of conduct](CODE_OF_CONDUCT.md). Build and test with `./gradlew check`; Javadoc and docs follow the
  [documentation standard](docs/documentation-standard.md).

## Notes

AI AGENT (claude) help to build this and write code
