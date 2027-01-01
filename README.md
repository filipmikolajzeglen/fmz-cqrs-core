# FMZ CQRS Core

**English** · [Polski](README.pl.md)

Commands change state through `dispatcher.execute(command)`. Queries return data through `dispatcher.perform(query, strategy)`. A strategy determines the shape of the result. The application can request a list, one row, a count or a page from the same query.

```java
List<MyEntity> entities = dispatcher.perform(MyEntityQuery.of(true), ResultStrategy.all());
List<MyEntityDTO> views = dispatcher.perform(new MyEntityQueryDTO(true), ResultStrategy.all());
```

## Installation

```xml
<dependency>
   <groupId>com.filipmikolajzeglen.cqrs</groupId>
   <artifactId>fmz-cqrs-core</artifactId>
   <version>2.0.5-SNAPSHOT</version>
</dependency>
```

```groovy
implementation 'com.filipmikolajzeglen.cqrs:fmz-cqrs-core:2.0.5-SNAPSHOT'
```

Use Java 21 and `com.filipmikolajzeglen:fmz-parent:2.0.3`. For local snapshots install the matching dependencies with `mvn clean install` first. If you use GitHub Packages, configure credentials outside the repository. Set the repository URL to the owner and repository hosting the package. The following examples configure Maven and Gradle.

```xml
<repositories>
  <repository>
    <id>github</id>
    <url>https://maven.pkg.github.com/filipmikolajzeglen/fmz-cqrs-core</url>
  </repository>
</repositories>
```

```groovy
repositories {
    maven {
        url = uri("https://maven.pkg.github.com/filipmikolajzeglen/fmz-cqrs-core")
        credentials {
            username = project.findProperty("gpr.user") ?: System.getenv("USERNAME_GITHUB")
            password = project.findProperty("gpr.key") ?: System.getenv("TOKEN_GITHUB")
        }
    }
}
```

The core tests depend on `com.filipmikolajzeglen:fmz-values:1.0.0-SNAPSHOT`. Applications using `Input` and `Choice` declare that dependency explicitly.

## Commands, queries and registration

For operations that use a resource, implement `CommandExecutor.execute` or `QueryPerformer.perform`. The following snippets assume your own `User` model and lookup method. The lookup demonstrates a single result.

```java
public class UserCreateCommand extends Command<User> {
   public final String name;
   public UserCreateCommand(String name) {
      this.name = name;
   }
}
```

```java
public class UserCreateCommandExecutor implements CommandExecutor<UserCreateCommand, User> {
   @Override
   public User execute(UserCreateCommand command) {
      return new User(command.name);
   }
}
```

```java
public class UserQuery extends Query<User> {
   public final String name;
   public UserQuery(String name) {
      this.name = name;
   }
}
```

```java
public class UserQueryPerformer implements QueryPerformer<UserQuery, User> {
   @Override
   public <RESULT> RESULT perform(UserQuery query, ResultStrategy<User, RESULT> resultStrategy) {
      User user = findUserByName(query.name);
      return resultStrategy.expandSingle(user);
   }
}
```

```java
List<CommandExecutor<?, ?>> commandExecutors = List.of(new UserCreateCommandExecutor());
List<QueryPerformer<?, ?>> queryPerformers = List.of(new UserQueryPerformer());
Dispatcher dispatcher = new DispatcherRegistry(commandExecutors, queryPerformers);

User created = dispatcher.execute(new UserCreateCommand("Alice"));
User found = dispatcher.perform(new UserQuery("Alice"), ResultStrategy.single());
```

[Spring](https://github.com/filipmikolajzeglen/fmz-cqrs-spring) and [Micronaut](https://github.com/filipmikolajzeglen/fmz-cqrs-micronaut) discover executor and performer beans. For plain Java use the registry above. The exact class wins, then its nearest registered superclass. Duplicate registrations and explicit bindings for autonomous operations fail at startup. The registry resolves inherited generic types. For erased types use `OperationRegistration.command(UserCreateCommand.class, service::create)` or `OperationRegistration.query(UserQuery.class, performer)`.

## Autonomous operations

Keep business orchestration in `AutonomousCommand` or `AutonomousQuery`. The context delegates nested calls to the current dispatcher. A query context exposes only `perform`. The following examples are independent.

```java
public class MainAutonomousCommand extends AutonomousCommand<String> {
    @Override
    protected String execute(AutonomousCommandContext context) {
        // Execute a sub-command
        String subCommandResult = context.execute(new SubAutonomousCommand());
        // Perform a query and get a single result
        String subQueryResult = context.perform(new SubAutonomousQuery(), ResultStrategy.single());
        return "MainCommand -> " + subCommandResult + " -> " + subQueryResult;
    }
}

public class SubAutonomousCommand extends AutonomousCommand<String> {
    @Override
    protected String execute(AutonomousCommandContext context) {
        return "SubCommand";
    }
}

public class SubAutonomousQuery extends AutonomousQuery<String> {
    @Override
    protected <RESULT> RESULT perform(AutonomousQueryContext context, ResultStrategy<String, RESULT> resultStrategy) {
        return resultStrategy.expandSingle("SubQuery");
    }
}
```

```java
public class MainAutonomousQuery extends AutonomousQuery<String> {
   @Override
   protected <RESULT> RESULT perform(AutonomousQueryContext context, ResultStrategy<String, RESULT> resultStrategy) {
      // Perform a sub-query and get its result
      String subResult = context.perform(new SubAutonomousQuery(), ResultStrategy.single());
      // Compose the final result using the resultStrategy
      return resultStrategy.expandSingle("MainQuery -> " + subResult);
   }
}

public class SubAutonomousQuery extends AutonomousQuery<String> {
   @Override
   protected <RESULT> RESULT perform(AutonomousQueryContext context, ResultStrategy<String, RESULT> resultStrategy) {
      return resultStrategy.expandSingle("SubQuery");
   }
}
```

An autonomous command can resolve a `Choice<Input<Boolean>>` with `active.orDefaultNotNull(Input.of(true))`. An explicit `Choice.of(Input.omitted())` skips the filter. `ResultStrategy.optional()` describes a result with zero or one element. See [ValueOperationsSpec](src/test/groovy/com/filipmikolajzeglen/cqrs/core/ValueOperationsSpec.groovy).

## Execution context

`ExecutionContext` is an immutable snapshot of metadata. `AutonomousQueryContext` exposes reads. `AutonomousCommandContext` adds commands and `afterCommit`. The same metadata is available through both APIs. The original `dispatcher.execute(command)` and `dispatcher.perform(query, strategy)` calls still work.

Define keys once. `ContextKey.of` is local to synchronous work. `ContextKey.forAfterCommit` also makes the value available to callbacks.

```java
static final ContextKey<UUID> CORRELATION_ID = ContextKey.forAfterCommit("correlationId", UUID.class);
static final ContextKey<Locale> LOCALE = ContextKey.of("locale", Locale.class);
```

Pass a snapshot at the application boundary. Here `requestId` is a UUID. Creating a scoped dispatcher does not install any state until an operation starts.

```java
var execution = ExecutionContext.empty()
      .with(CORRELATION_ID, requestId)
      .with(LOCALE, Locale.ENGLISH);

var result = dispatcher.withContext(execution).execute(command);
var rows = dispatcher.withContext(execution).perform(query, ResultStrategy.all());
```

Inside an autonomous operation or delegating executor or performer, `with` derives a snapshot for a nested operation. Other keys are inherited. The enclosing locale is restored on return or failure.

```java
UUID correlation = context.require(CORRELATION_ID);
Locale locale = context.find(LOCALE).orElse(Locale.ROOT);
var translated = context.with(LOCALE, Locale.GERMAN)
      .perform(query, ResultStrategy.all());
```

- `find` returns `Optional.empty()` for a missing key. `require` throws `NoSuchElementException`. Null values, primitive key types and conflicting types or callback policies for one name are rejected. Replacing a value returns a new snapshot. Values are held by reference, so use immutable types.
- `withContext(snapshot)` installs exactly that snapshot before the outermost interceptor. To preserve other keys use `dispatcher.executionContext().with(key, value)`. The original injected dispatcher, DTO assemblers and nested operations see the current scope on the same thread. An independent registry starts with its own provider.
- For a larger block use `dispatcher.contexts().callWith(snapshot, supplier)` or `runWith(snapshot, action)`. Inject `ExecutionContextProvider` into singleton components and read `current()` at invocation time. Do not retain request data in a bean.
- An `afterCommit` action sees **only opted-in keys as of registration**, even when a nested scope has ended or an external transaction commits later. The previous context is restored even if the callback fails. Closing over a snapshot in a lambda retains it explicitly. Avoid capturing secrets or managed entities.
- Context does not grant permissions or bypass query guards. Other threads do not inherit it. To persist selected values with outgoing messages, configure [OutboxContext](https://github.com/filipmikolajzeglen/fmz-cqrs-persistence#durable-execution-metadata) separately from `afterCommit`. The Kafka sender forwards the selected values. The receiver chooses its own [InboxContext](https://github.com/filipmikolajzeglen/fmz-cqrs-persistence#incoming-execution-context) keys. Business inputs and durable event fields stay explicit.

**Manual integration.** Custom `Dispatcher` implementations must implement `contexts()`. A custom `TransactionalCommandInterceptor` now takes an `ExecutionContextProvider` in its constructor. Pass the same instance as `registry.contexts()`. When assembling the registry manually you can supply `new DispatcherRegistry(commands, queries, Object::getClass, provider)`. Spring and Micronaut wire these dependencies.

See [ExecutionContextSpec](src/test/groovy/com/filipmikolajzeglen/cqrs/core/ExecutionContextSpec.groovy) and [AfterCommitSpec](src/test/groovy/com/filipmikolajzeglen/cqrs/core/AfterCommitSpec.groovy).

[ScopedCommandExecutor](src/main/java/com/filipmikolajzeglen/cqrs/core/ScopedCommandExecutor.java) defines an incoming command boundary. Its `executionContext(command)` returns a fresh snapshot before the first interceptor. A plain registry, stacked decorators and explicit `OperationRegistration.command` bindings restore the caller on return or failure. Ordinary commands inherit their current scope. Query guards still run before context resolution. [ScopedCommandExecutorSpec](src/test/groovy/com/filipmikolajzeglen/cqrs/core/ScopedCommandExecutorSpec.groovy)

## MDC and application policies

Both features are opt-in. The example uses an application-defined `ExportQuery`, a trusted `currentUser` service and a `permissions` check. In Spring and Micronaut, register one `MdcContext` bean and any number of `ExecutionPolicy` beans. With Core alone, supply them directly.

```java
var mdc = MdcContext.of(CORRELATION_ID)
      .with(ContextKey.of("channel", String.class), "source");
var provider = new ExecutionContextProvider(mdc);
var rule = ExecutionPolicy.forOperation(ExportQuery.class, (context, query) -> {
   var correlation = context.require(CORRELATION_ID);
   permissions.checkExport(currentUser.require(), query, correlation);
});
var registry = new DispatcherRegistry(commands, queries, Object::getClass, provider, List.of(rule));
```

**Logging.** A logging provider with SLF4J MDC support can print `%X{correlationId}` and `%X{source}` in a Logback pattern. Only selected attributes are copied. Choose non-sensitive identifiers. Never include credentials, tokens or personal data.

- `of` uses the key name and `with` assigns an alias. Each source and destination must be unique. Log field names match `[A-Za-z][A-Za-z0-9._-]{0,63}`. Supported types are `String`, `UUID`, `Boolean`, `Integer` and `Long`. The log copy is limited to 256 UTF-16 units with controls and line separators replaced by spaces. The typed value stays intact.
- A missing attribute hides a previous MDC field of that name, even on an unbound dispatch. FMZ restores managed fields on return or failure and leaves other fields to the application. Reserve these names for FMZ. `MdcContext.of()` leaves MDC untouched.
- A callback sees only the intersection of the MDC selection and `forAfterCommit` keys. A new thread starts independently. Outbox export and Inbox import are separate decisions. The receiving scope uses the restored delivery context.

**Policies.** A rule receives the typed `ExecutionContext` and an `Operation` (a command or query). `forOperation` also matches subclasses. A lambda implementing `ExecutionPolicy` directly sees every dispatch. The registry checks each operation once, including nested, autonomous and separately dispatched DTO and domain operations. Checks run after scope selection, before logging, validation, caching and transaction interceptors. The query guard is already active. The first thrown exception stops dispatch.

Policies should be side-effect free. A denied operation starts no transaction of its own. Let the exception escape an enclosing command to roll back its work. Check permissions against the authenticated application principal. A caller can supply a snapshot and message headers come from another system. Neither those values nor MDC prove identity. Direct calls to an executor outside the dispatcher bypass these checks.

[MdcContextSpec](src/test/groovy/com/filipmikolajzeglen/cqrs/core/MdcContextSpec.groovy) · [ExecutionPolicySpec](src/test/groovy/com/filipmikolajzeglen/cqrs/core/ExecutionPolicySpec.groovy)

## Can a query run a command?

FMZ rejects `dispatcher.execute(command)` while a query is running, even if the performer injects a `Dispatcher` directly. The rule applies to registered and autonomous queries, interceptors and DTO mapping. It works without a transaction manager.

| Call chain | Result |
| --- | --- |
| `Command → Command`, `Command → Query`, `Query → Query` | Allowed |
| `Query → Command`, `Command → Query → Command` | `CommandInQueryException` before the command interceptors and executor run |

The built-in dispatchers share this rule on the current thread. Each `perform` restores the enclosing scope on return or failure. A command can resume writing once its query returns. If the exception escapes the outer command, the normal rollback rules apply.

This guard covers synchronous FMZ dispatch. It cannot prevent direct writes through a repository or propagate the restriction to work submitted to another thread. See [QueryScopeSpec](src/test/groovy/com/filipmikolajzeglen/cqrs/core/QueryScopeSpec.groovy).

## Validation and transactions

A plain `DispatcherRegistry` does not start transactions or validate requests. With a Jakarta Validation provider put the same validator interceptor first in both chains.

```java
var validation = new ValidationInterceptor(validator);
Dispatcher dispatcher = new DispatcherDecorator(registry, List.of(validation), List.of(validation));
```

`DispatcherDecorator` routes nested operations through the interceptors again. Check authorization at each step and avoid recursive calls from interceptors. Spring and Micronaut register `ValidationInterceptor` with a `jakarta.validation.Validator` bean. The default validation group applies to the public DTO and each dispatched operation, including `Input<@NotNull T>` and `Choice<@NotNull T>` with FMZ value extractors. Use `@Valid` for nested objects. A violation raises `ConstraintViolationException` before the operation's transaction interceptor. A nested call can already be in the outer transaction. The validator leaves results unchanged. See [tests](src/test/groovy/com/filipmikolajzeglen/cqrs/core/ValidationInterceptorSpec.groovy).

### When the outer command catches a failure

In Spring and Micronaut, a nested FMZ command joins the current write transaction. If a failure leaves its transaction interceptor, the manager marks the shared transaction `rollback-only`. Catching the exception lets the caller run more code, but cannot restore the ability to commit.

| What happens next | What the caller of `dispatcher.execute(...)` sees |
| --- | --- |
| The outer command propagates or translates the failure | The exception it throws |
| It catches the failure and returns a result while the transaction is `rollback-only` | `CommandRollbackException` with the first nested failure as `getCause()`. All writes in that transaction roll back. |
| A DTO fails validation before the inner transaction interceptor runs | The caller can handle the validation error and continue if the transaction remains usable |
| A version conflict is first detected during commit | The exception from the persistence provider or framework |

Handle `CommandRollbackException` outside the failed transaction. For an expected business outcome that allows a write to continue, return a domain result from the nested command. A caught exception cannot undo a rollback marker. The rule covers synchronous calls through the same managed interceptor. A plain `DispatcherRegistry` does not manage transactions.

See [TransactionalCommandInterceptorSpec](src/test/groovy/com/filipmikolajzeglen/cqrs/core/TransactionalCommandInterceptorSpec.groovy).

## External calls after commit

Use `context.afterCommit(Runnable)` inside an `AutonomousCommand` or `DelegatingCommandExecutor`. Build the message while the data is available. Capture an immutable ID or event so the callback needs no managed entity.

```java
var saved = context.execute(DatabaseCommand.create(entity));
var id = saved.getId();
context.afterCommit(() -> notifications.send(id));
return saved;
```

A regular `CommandExecutor` can inject `com.filipmikolajzeglen.cqrs.core.AfterCommit` and call `afterCommit.register(action)`. `dispatcher.afterCommit(action)` uses the same registration. The Spring and Micronaut adapters provide the bean when command transactions are enabled.

| Situation | Outcome |
| --- | --- |
| A nested command returns | Work waits for the enclosing transaction, even if the application opened it before dispatch |
| Commit succeeds | Callbacks run synchronously in registration order on the committing thread |
| Rollback, failed commit or `rollback-only` | No callback runs |
| Plain registry, no active transactional command or registration from a query | `IllegalStateException` at registration. The action never runs immediately |
| A callback throws an exception | `AfterCommitException` propagates from the commit boundary with the cause. The database changes are permanent and later callbacks are skipped |

Use this for short external calls. A new database write needs a separate transaction. Repeating the original command after `AfterCommitException` can duplicate data. The callbacks live in memory and have no automatic retry. If delivery must survive a process crash, persist an outbox entry in the business transaction and deliver it with a separate worker.

See [AfterCommitSpec](src/test/groovy/com/filipmikolajzeglen/cqrs/core/AfterCommitSpec.groovy) and the [PostgreSQL example](https://github.com/filipmikolajzeglen/fmz-cqrs-example).

For durable delivery use [Transactional Outbox](https://github.com/filipmikolajzeglen/fmz-cqrs-persistence#transactional-outbox) from `fmz-cqrs-persistence`. Enqueue with `context.execute(EnqueueMessageCommand.of(topic, payload))` inside the business command. Only the worker should send that message. A second send from `afterCommit` would duplicate delivery.

## Integration events

An event describes a fact that has already occurred. Give it a stable contract and an explicit, versioned topic. Java class names stay local. For example, an application that defines `LogCreationCommand` can publish and subscribe as follows.

```java
import com.filipmikolajzeglen.cqrs.core.event.*;

@EventTopic("example.created.v1")
public record ExampleEntityCreatedEvent(long id) implements Event {}
```

```java
UUID messageId = context.execute(EventPublishCommand.of(new ExampleEntityCreatedEvent(id)));
```

```java
var subscription = EventSubscription.of("creation-log", ExampleEntityCreatedEvent.class,
      event -> new LogCreationCommand(event.id()));
```

Register the subscription as a bean. Its `EventSubscriberCommandFactory` turns a decoded event into a local command. With Bean Validation enabled, `EventPublishCommand` cascades validation to the outgoing event. For incoming data enforce invariants in the event constructor and validate the local command. Keep the factory free of side effects. Use the same subscriber ID across replicas and a separate ID for each independent effect.

Core defines the contracts. [Persistence](https://github.com/filipmikolajzeglen/fmz-cqrs-persistence#transactional-inbox) handles the Outbox, Inbox and optional Kafka adapters. Publishing returns the stable message ID when enqueued. It does not wait for the broker. [Spring](https://github.com/filipmikolajzeglen/fmz-cqrs-spring#transactional-inbox) and [Micronaut](https://github.com/filipmikolajzeglen/fmz-cqrs-micronaut#transactional-inbox) wire the executors with JPA. For Micronaut Serde add `@Serdeable` to the event.

## Result strategies

| `ResultStrategy` | Result | Behaviour |
| --- | --- | --- |
| `single()` | `T` | Exactly one row, otherwise an exception |
| `optional()` | `Optional<T>` | Zero or one row, rejects multiple matches |
| `all()` | `List<T>` | All matches |
| `exist()` | `Boolean` | At least one match |
| `count()` | `Long` | Number of matches |
| `first()` | `Optional<T>` | First match, even if there are more |
| `paged(page, size)` | `PagedResult<T>` | Zero-based page with total elements and pages |
| `sliced(offset, limit)` | `SliceResult<T>` | Offset and a flag for further rows |
| `cursor(limit[, token])` | `CursorResult<T>` | Next and previous pages by ordered keys |

```java
// Get a single result (throws if not exactly one)
MyEntity entity = dispatcher.perform(myQuery, ResultStrategy.single());

// Get all results as a list
List<MyEntity> entities = dispatcher.perform(myQuery, ResultStrategy.all());

// Get a paged result
PagedResult<MyEntity> page = dispatcher.perform(myQuery, ResultStrategy.paged(0, 10));
```

Page indices and offsets are non-negative. Sizes and limits must be positive. Offsets must fit in an `int`. Slices and cursor pages reserve one extra row. A database performer that already applied the offset calls `expandPage(content, total)` or `expandSlice(content, hasNext)`.

## Bidirectional cursor pagination


```java
CursorResult<MyEntity> first = dispatcher.perform(query, ResultStrategy.cursor(20));
if (first.hasNext()) {
    var second = dispatcher.perform(query, ResultStrategy.cursor(20, first.getNextCursor()));
    if (second.hasPrevious()) {
        var back = dispatcher.perform(query, ResultStrategy.cursor(20, second.getPreviousCursor()));
    }
}
```



The token carries the direction. Use the same query, filters and ordering for every call. The previous token starts **before the first visible row** and the next token starts **after the last visible row**. Both pages use the original display order. A missing neighbour has a null token. Check `hasPrevious()` and `hasNext()` before continuing. Start with `cursor(limit)`. The two-argument form rejects blank or null tokens. A different limit selects the nearest rows in that direction.

`CursorResult` has immutable content, a limit and two optional directions. It has no total count or page index. Every call reads current data. Changing sort keys between calls may move a row across a boundary.

The [JPA performer](https://github.com/filipmikolajzeglen/fmz-cqrs-persistence) implements keyset pagination. Custom visitors implement `visitCursor` for `ResultStrategyType.CURSOR`. A custom performer reads `getCursor()` and `getLimit()`, then calls `expandCursor(content, previousCursor, nextCursor)` in display order. Forward-only sources can still call `expandCursor(content, nextCursor)`. Plain `expand(list)` cannot infer a boundary. [Cursor tests](src/test/groovy/com/filipmikolajzeglen/cqrs/core/CursorResultStrategySpec.groovy)

## Sorting and DTOs

`all`, `first`, `paged`, `sliced` and `cursor` support ordered keys. Chain calls in priority order. Create a fresh strategy per request.

```java
// Sort ascending by the "name" field
List<MyEntity> entities = dispatcher.perform(
    myQuery,
    ResultStrategy.<MyEntity>all().orderedByAsc("name")
);

// Sort descending by "createdAt", then ascending by "name"
PagedResult<MyEntity> page = dispatcher.perform(
    myQuery,
    ResultStrategy.<MyEntity>paged(0, 10)
        .orderedByDesc("createdAt")
        .orderedByAsc("name")
);
```

```java
OrderedResultStrategy<MyEntity, ?> resultStrategy = ResultStrategy.<MyEntity>all()
    .orderedByAsc("name")
    .orderedByDesc("createdAt");

List<Order> orders = resultStrategy.getOrders();
for (Order order : orders) {
    System.out.println(order.getProperty() + " " + order.getDirection());
}
```

[FMZ Assemblers](https://github.com/filipmikolajzeglen/fmz-assemblers) provides `QueryAssembler`, `CommandAssembler` and `VoidCommandAssembler`. Register only the input assembler as the public executor or performer and inject the output assembler. `DelegatingQueryPerformer` and `DelegatingCommandExecutor` receive a context from the registry. `transformed(...)` preserves result type, ordering and both cursor tokens. For data access see `DatabaseQuery`, `DatabaseCommand` and `DatabaseSuperCommand` in persistence.


## Mentorship

Paweł 'nivertius' Płazieński — [Perfectable](https://source.perfectable.org/)

## Internal operation permissions

```java
interface Readers extends AccessGroup {}

@Access(groups = Readers.class)
final class ExampleEntityQuery extends Query<ExampleEntity> {}

var rights = AccessGrants.none().allowGroup(Readers.class);
var policy = AccessRules.forUser(() -> rights)
      .operation(ExampleEntityUpdateCommand.class)
      .build();
```

The example allows reads and rejects updates until the current grants include that command. In an application use a trusted provider such as `AccessRules.forUser(permissions::current)`. `@Access` without groups requires a direct grant. `AccessGrants.fromRoles` reads `@Grants` from role classes. Undeclared types are denied. Exact types do not inherit permissions. `@SameAccessAs` and `sameAccessAs` support a single internal alias on the backend. Duplicate or conflicting declarations are errors.

Register the policy on the dispatcher or supply it as the internal rule of `ClientSettings` in [FMZ Security](https://github.com/filipmikolajzeglen/fmz-security). Include required nested infrastructure operations. Neither MDC nor event metadata establishes rights.
