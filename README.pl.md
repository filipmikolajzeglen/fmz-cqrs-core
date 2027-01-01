# FMZ CQRS Core

[English](README.md) · **Polski**

Komenda zmienia stan przez `dispatcher.execute(command)`. Zapytanie odczytuje dane przez `dispatcher.perform(query, strategy)`. Strategia określa postać wyniku. To samo zapytanie może zwrócić listę, jeden wiersz, liczbę rekordów lub stronę.

```java
List<MyEntity> entities = dispatcher.perform(MyEntityQuery.of(true), ResultStrategy.all());
List<MyEntityDTO> views = dispatcher.perform(new MyEntityQueryDTO(true), ResultStrategy.all());
```

## Instalacja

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

Użyj Javy 21 i `com.filipmikolajzeglen:fmz-parent:2.0.3`. Przy lokalnych wersjach SNAPSHOT zainstaluj najpierw zależności przez `mvn clean install`. Jeśli korzystasz z GitHub Packages, skonfiguruj dane dostępowe poza projektem. W adresie wskaż właściciela i repozytorium publikujące pakiet. Poniższe przykłady pokazują konfigurację Mavena i Gradle.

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

Testy core korzystają z `com.filipmikolajzeglen:fmz-values:1.0.0-SNAPSHOT`. Jeśli aplikacja używa `Input` i `Choice`, dodaj tę zależność bezpośrednio.

## Komendy, zapytania i rejestracja

Dla operacji korzystających z zasobów zaimplementuj `CommandExecutor.execute` albo `QueryPerformer.perform`. Poniższe fragmenty zakładają własny model `User` i metodę wyszukiwania. Odczyt pokazuje pojedynczy wynik.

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

[Spring](https://github.com/filipmikolajzeglen/fmz-cqrs-spring) i [Micronaut](https://github.com/filipmikolajzeglen/fmz-cqrs-micronaut) wykrywają beany executorów i performerów. W zwykłej Javie użyj rejestru z przykładu. Pierwszeństwo ma dokładna klasa, potem najbliższa zarejestrowana nadklasa. Duplikaty i jawne rejestracje operacji autonomicznych powodują błąd podczas uruchamiania. Rejestr odczytuje dziedziczone typy generyczne. Po utracie informacji o typie użyj `OperationRegistration.command(UserCreateCommand.class, service::create)` lub `OperationRegistration.query(UserQuery.class, performer)`.

## Operacje autonomiczne

Logikę łączenia operacji biznesowych umieść w `AutonomousCommand` lub `AutonomousQuery`. Kontekst przekazuje wywołania do bieżącego dispatchera. Kontekst zapytania udostępnia tylko `perform`. Poniższe przykłady są niezależne.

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

Komenda może rozstrzygnąć `Choice<Input<Boolean>>` przez `active.orDefaultNotNull(Input.of(true))`. Jawne `Choice.of(Input.omitted())` pomija filtr. `ResultStrategy.optional()` opisuje wynik zawierający zero lub jeden element. Zobacz [ValueOperationsSpec](src/test/groovy/com/filipmikolajzeglen/cqrs/core/ValueOperationsSpec.groovy).

## Kontekst wykonania

`ExecutionContext` to niezmienny zestaw metadanych. `AutonomousQueryContext` umożliwia odczyty. `AutonomousCommandContext` dodaje wykonywanie komend i `afterCommit`. Oba udostępniają te same metadane. Dotychczasowe wywołania `dispatcher.execute(command)` i `dispatcher.perform(query, strategy)` dalej działają.

Zdefiniuj klucze w jednym miejscu. `ContextKey.of` jest lokalny dla operacji synchronicznych. `ContextKey.forAfterCommit` dodatkowo udostępnia wartość po zatwierdzeniu transakcji.

```java
static final ContextKey<UUID> CORRELATION_ID = ContextKey.forAfterCommit("correlationId", UUID.class);
static final ContextKey<Locale> LOCALE = ContextKey.of("locale", Locale.class);
```

Przekaż kontekst na wejściu do aplikacji. Tutaj `requestId` ma typ UUID. Utworzenie dispatchera z przypisanym kontekstem zaczyna wpływać na wątek dopiero w chwili wywołania operacji.

```java
var execution = ExecutionContext.empty()
      .with(CORRELATION_ID, requestId)
      .with(LOCALE, Locale.ENGLISH);

var result = dispatcher.withContext(execution).execute(command);
var rows = dispatcher.withContext(execution).perform(query, ResultStrategy.all());
```

W operacji autonomicznej, delegującym executorze lub performerze `with` tworzy kontekst dla wywołania wewnętrznego. Pozostałe klucze są dziedziczone. Po powrocie lub wyjątku znów obowiązuje język operacji nadrzędnej.

```java
UUID correlation = context.require(CORRELATION_ID);
Locale locale = context.find(LOCALE).orElse(Locale.ROOT);
var translated = context.with(LOCALE, Locale.GERMAN)
      .perform(query, ResultStrategy.all());
```

- W razie braku klucza `find` zwraca `Optional.empty()`, a `require` zgłasza `NoSuchElementException`. Wartość `null`, typ prosty klucza i sprzeczne definicje typu lub zasad przekazania pod tą samą nazwą powodują błąd. Zmiana wartości tworzy nowy kontekst. Używaj niezmiennych typów, ponieważ kontekst przechowuje referencje.
- `withContext(snapshot)` ustawia dokładnie przekazany zestaw przed pierwszym interceptorem. Aby zachować pozostałe klucze, użyj `dispatcher.executionContext().with(key, value)`. Wstrzyknięty dispatcher, assemblery DTO i zagnieżdżone operacje widzą bieżący zakres na tym samym wątku. Niezależny rejestr domyślnie otrzymuje osobnego dostawcę kontekstu.
- Większy fragment kodu można objąć przez `dispatcher.contexts().callWith(snapshot, supplier)` lub `runWith(snapshot, action)`. Do singletonu wstrzyknij `ExecutionContextProvider` i odczytuj `current()` podczas wywołania. Nie przechowuj danych żądania w polach beana.
- Akcja `afterCommit` widzi **tylko jawnie dopuszczone klucze z chwili rejestracji**, nawet po zamknięciu zakresu wewnętrznego lub przy późniejszym zatwierdzeniu transakcji zewnętrznej. Poprzedni kontekst wraca także po błędzie akcji. Lambda, która sama przechwytuje cały kontekst, zachowuje go niezależnie od filtrowania. Unikaj przechwytywania sekretów i zarządzanych encji.
- Kontekst nie nadaje uprawnień i nie omija blokad zapytań. Inne wątki nie dziedziczą go automatycznie. Aby zapisać wybrane wartości wraz z wiadomością, skonfiguruj [OutboxContext](https://github.com/filipmikolajzeglen/fmz-cqrs-persistence/blob/master/README.pl.md#trwałe-metadane-wykonania) niezależnie od `afterCommit`. Nadawca Kafki przesyła wybrane wartości. Odbiorca osobno wskazuje klucze [InboxContext](https://github.com/filipmikolajzeglen/fmz-cqrs-persistence/blob/master/README.pl.md#kontekst-odebranej-wiadomości). Dane biznesowe i trwałe pola zdarzeń przekazuj jawnie.

**Integracja ręczna.** Własne implementacje `Dispatcher` muszą zaimplementować `contexts()`. Konstruktor `TransactionalCommandInterceptor` przyjmuje teraz `ExecutionContextProvider`. Przekaż tę samą instancję, którą zwraca `registry.contexts()`. Rejestr możesz zbudować przez `new DispatcherRegistry(commands, queries, Object::getClass, provider)`. Spring i Micronaut konfigurują te zależności automatycznie.

Zobacz [ExecutionContextSpec](src/test/groovy/com/filipmikolajzeglen/cqrs/core/ExecutionContextSpec.groovy) i [AfterCommitSpec](src/test/groovy/com/filipmikolajzeglen/cqrs/core/AfterCommitSpec.groovy).

[ScopedCommandExecutor](src/main/java/com/filipmikolajzeglen/cqrs/core/ScopedCommandExecutor.java) wyznacza granicę obsługi komendy przychodzącej. Metoda `executionContext(command)` zwraca nowy kontekst przed pierwszym interceptorem. Sam rejestr, zagnieżdżone dekoratory i jawne powiązania `OperationRegistration.command` przywracają kontekst wywołującego po powrocie lub wyjątku. Zwykłe komendy dziedziczą bieżący zakres. Blokada komend w zapytaniach działa przed ustaleniem kontekstu. [ScopedCommandExecutorSpec](src/test/groovy/com/filipmikolajzeglen/cqrs/core/ScopedCommandExecutorSpec.groovy)

## MDC i polityki aplikacyjne

Obie funkcje włączasz niezależnie. W przykładzie aplikacja dostarcza `ExportQuery`, zaufane źródło tożsamości `currentUser` i serwis uprawnień `permissions`. W Springu i Micronaucie zarejestruj jeden bean `MdcContext` i dowolną liczbę beanów `ExecutionPolicy`. W samym Core przekaż je bezpośrednio.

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

**Logowanie.** Przy obsłudze SLF4J MDC we wzorcu Logbacka można wypisać `%X{correlationId}` i `%X{source}`. Do logów trafiają tylko wybrane atrybuty. Wybieraj identyfikatory bez danych wrażliwych. Pomiń hasła, tokeny i dane osobowe.

- `of` używa nazwy klucza, a `with` przypisuje alias. Każde źródło i każda nazwa docelowa muszą być unikalne. Nazwy pól w logach spełniają wzorzec `[A-Za-z][A-Za-z0-9._-]{0,63}`. Dozwolone typy to `String`, `UUID`, `Boolean`, `Integer` i `Long`. Kopia w logach ma do 256 jednostek UTF-16. Znaki sterujące i separatory wierszy zastępujemy spacjami. Wartość w kontekście pozostaje bez zmian.
- Brak atrybutu ukrywa poprzednie pole MDC o tej nazwie, także przy wywołaniu bez kontekstu. Po powrocie lub wyjątku FMZ przywraca zarządzane pola. Pozostałe pozostają po stronie aplikacji. Zarezerwuj wybrane nazwy dla FMZ. `MdcContext.of()` pozostawia MDC bez zmian.
- Akcja `afterCommit` widzi w MDC tylko klucze wybrane do logowania i oznaczone `forAfterCommit`. Nowy wątek zaczyna niezależnie. Eksport przez Outbox i import przez Inbox są osobnymi decyzjami. U odbiorcy obowiązuje kontekst odtworzony dla danej wiadomości.

**Polityki.** Reguła dostaje typowany `ExecutionContext` oraz `Operation` (komendę lub zapytanie). `forOperation` obejmuje też podklasy. Lambda implementująca bezpośrednio `ExecutionPolicy` widzi każde wywołanie. Rejestr sprawdza każdą operację raz, także zagnieżdżoną, autonomiczną oraz osobno wywołane DTO i operację domenową. Sprawdzenie następuje po ustaleniu kontekstu, przed interceptorami logowania, walidacji, pamięci podręcznej i transakcji. Blokada komend w zapytaniu już działa. Pierwszy wyjątek przerywa wywołanie.

Reguły powinny być wolne od efektów ubocznych. Odrzucona operacja nie otwiera własnej transakcji. Aby wycofać pracę zewnętrznej komendy, pozwól wyjątkowi opuścić tę komendę. Sprawdzaj uprawnienia uwierzytelnionego użytkownika aplikacji. Wywołujący może podać własny kontekst, a nagłówki pochodzą z innego systemu. Te dane i MDC nie potwierdzają tożsamości. Bezpośrednie wywołanie executora poza dispatcherem omija reguły.

[MdcContextSpec](src/test/groovy/com/filipmikolajzeglen/cqrs/core/MdcContextSpec.groovy) · [ExecutionPolicySpec](src/test/groovy/com/filipmikolajzeglen/cqrs/core/ExecutionPolicySpec.groovy)

## Czy zapytanie może uruchomić komendę?

Podczas wykonywania zapytania FMZ odrzuca `dispatcher.execute(command)`, nawet gdy performer ma bezpośrednio wstrzyknięty `Dispatcher`. Zasada obejmuje zapytania zarejestrowane i autonomiczne, interceptory oraz mapowanie DTO. Działa również bez menedżera transakcji.

| Kolejność wywołań | Wynik |
| --- | --- |
| `Command → Command`, `Command → Query`, `Query → Query` | Dozwolone |
| `Query → Command`, `Command → Query → Command` | `CommandInQueryException` przed uruchomieniem interceptorów i executora komendy |

Wszystkie wbudowane dispatchery na bieżącym wątku stosują tę samą zasadę. Po powrocie lub wyjątku `perform` przywraca poprzedni kontekst. Po zakończeniu zapytania komenda może znów zapisywać dane. Jeśli wyjątek opuści zewnętrzną komendę, obowiązują zwykłe reguły wycofania transakcji.

Blokada obejmuje synchroniczne wywołania przez FMZ. Nie chroni przed bezpośrednim zapisem przez repozytorium i nie przenosi się na zadania uruchomione w innym wątku. Zobacz [QueryScopeSpec](src/test/groovy/com/filipmikolajzeglen/cqrs/core/QueryScopeSpec.groovy).

## Walidacja i transakcje

Sam `DispatcherRegistry` nie rozpoczyna transakcji ani nie sprawdza poprawności żądań. Przy dostępnej implementacji Jakarta Validation umieść ten sam interceptor walidacji na początku obu list.

```java
var validation = new ValidationInterceptor(validator);
Dispatcher dispatcher = new DispatcherDecorator(registry, List.of(validation), List.of(validation));
```

`DispatcherDecorator` przepuszcza także operacje zagnieżdżone przez interceptory. Sprawdzaj uprawnienia na każdym etapie i unikaj rekurencji w interceptorach. Spring i Micronaut rejestrują `ValidationInterceptor`, gdy dostępny jest bean `jakarta.validation.Validator`. Domyślna grupa walidacji obejmuje publiczne DTO i każdą przekazaną operację, w tym `Input<@NotNull T>` i `Choice<@NotNull T>` z ekstraktorami FMZ. Dla zagnieżdżonych obiektów użyj `@Valid`. Naruszenie reguły powoduje `ConstraintViolationException` przed interceptorem transakcji danej operacji. W operacji zagnieżdżonej transakcja zewnętrzna może już trwać. Walidator nie modyfikuje wyniku. Zobacz [testy](src/test/groovy/com/filipmikolajzeglen/cqrs/core/ValidationInterceptorSpec.groovy).

### Kiedy zewnętrzna komenda przechwytuje wyjątek

W Springu i Micronaucie zagnieżdżona komenda FMZ dołącza do bieżącej transakcji zapisu. Gdy wyjątek opuści jej interceptor transakcyjny, menedżer oznacza wspólną transakcję jako `rollback-only`. Po przechwyceniu wyjątku można wykonywać dalszy kod, ale transakcji nie da się już zatwierdzić.

| Co dzieje się dalej | Co otrzymuje wywołujący `dispatcher.execute(...)` |
| --- | --- |
| Zewnętrzna komenda przekazuje wyjątek dalej lub zamienia go na własny | Wyjątek rzucony przez komendę zewnętrzną |
| Komenda przechwytuje błąd i zwraca wynik, a transakcja ma status `rollback-only` | `CommandRollbackException` z pierwszym błędem komendy wewnętrznej w `getCause()`. Wszystkie zapisy we wspólnej transakcji są wycofywane. |
| Walidacja odrzuca DTO przed uruchomieniem interceptora transakcyjnego komendy wewnętrznej | Można obsłużyć błąd walidacji i kontynuować, o ile transakcja nadal pozwala na zapis |
| Konflikt wersji zostaje wykryty dopiero przy zatwierdzeniu | Wyjątek dostawcy JPA lub frameworka |

Obsłuż `CommandRollbackException` poza wycofywaną transakcją. Jeśli spodziewana sytuacja biznesowa ma pozwalać na dalszy zapis, zwróć ją jako wynik domenowy komendy wewnętrznej. Reguła dotyczy synchronicznych wywołań przez ten sam zarządzany interceptor. Sam `DispatcherRegistry` nie zarządza transakcjami.

Zobacz [TransactionalCommandInterceptorSpec](src/test/groovy/com/filipmikolajzeglen/cqrs/core/TransactionalCommandInterceptorSpec.groovy).

## Operacje zewnętrzne po zatwierdzeniu transakcji

W `AutonomousCommand` lub `DelegatingCommandExecutor` wywołaj `context.afterCommit(Runnable)`. Przygotuj wiadomość, gdy masz dostęp do danych. Przekaż do niej niezmienny identyfikator lub zdarzenie, aby po zatwierdzeniu nie odwoływać się do zarządzanej encji.

```java
var saved = context.execute(DatabaseCommand.create(entity));
var id = saved.getId();
context.afterCommit(() -> notifications.send(id));
return saved;
```

W zwykłym `CommandExecutor` można wstrzyknąć `com.filipmikolajzeglen.cqrs.core.AfterCommit` i wywołać `afterCommit.register(action)`. Wywołanie `dispatcher.afterCommit(action)` korzysta z tego samego mechanizmu. Spring i Micronaut udostępniają bean przy włączonej obsłudze transakcji komend.

| Sytuacja | Rezultat |
| --- | --- |
| Komenda wewnętrzna zwróciła wynik | Akcja czeka na zakończenie wspólnej transakcji, także gdy otworzyła ją aplikacja przed wywołaniem dispatchera |
| Zatwierdzenie powiodło się | Akcje wykonują się synchronicznie, w kolejności rejestracji, na wątku zatwierdzającym transakcję |
| Wycofanie, błąd zatwierdzenia lub `rollback-only` | Żadna akcja się nie wykona |
| Sam rejestr, brak aktywnej komendy transakcyjnej lub rejestracja z zapytania | `IllegalStateException` przy rejestracji. Akcja nie wykona się od razu |
| Akcja zgłasza wyjątek | Kod zatwierdzający transakcję otrzymuje `AfterCommitException` z przyczyną. Zmiany w bazie są trwałe, a kolejne akcje zostają pominięte |

W ten sposób można wykonać krótkie wywołanie zewnętrzne. Nowy zapis do bazy wymaga odrębnej transakcji. Powtórzenie całej komendy po `AfterCommitException` grozi duplikacją danych. Akcje istnieją tylko w pamięci i nie są automatycznie ponawiane. Jeśli dostarczenie wiadomości ma przetrwać awarię procesu, zapisz ją w tabeli outbox w transakcji biznesowej i wyślij w osobnym procesie.

Zobacz [AfterCommitSpec](src/test/groovy/com/filipmikolajzeglen/cqrs/core/AfterCommitSpec.groovy) i [przykład z PostgreSQL](https://github.com/filipmikolajzeglen/fmz-cqrs-example).

Jeśli wysyłka ma przetrwać restart, użyj [Transactional Outbox](https://github.com/filipmikolajzeglen/fmz-cqrs-persistence/blob/master/README.pl.md#transactional-outbox) z `fmz-cqrs-persistence`. Zapisz wiadomość przez `context.execute(EnqueueMessageCommand.of(topic, payload))` wewnątrz komendy biznesowej. Wysyłkę pozostaw procesowi obsługującemu outbox. Dodatkowa wysyłka tej samej wiadomości w `afterCommit` spowodowałaby duplikat.

## Zdarzenia integracyjne

Zdarzenie opisuje fakt, który już nastąpił. Nadaj mu stabilny kontrakt i jawny temat z wersją. Zmiana nazwy klasy Java nie zmienia tematu. W aplikacji z komendą `LogCreationCommand` można tak zdefiniować zdarzenie, zlecić publikację i powiązać je z komendą odbiorcy.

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

Zarejestruj subskrypcję jako bean. Jej `EventSubscriberCommandFactory` zamienia odczytane zdarzenie na lokalną komendę. Przy włączonej Bean Validation `EventPublishCommand` waliduje także wysyłane zdarzenie. Po stronie odbiorcy pilnuj reguł w konstruktorze zdarzenia i waliduj lokalną komendę. Fabryka nie powinna wykonywać operacji zewnętrznych. Wszystkie repliki jednego odbiorcy używają tego samego identyfikatora. Każdy niezależny efekt wymaga własnego identyfikatora.

Core definiuje kontrakty. [Persistence](https://github.com/filipmikolajzeglen/fmz-cqrs-persistence/blob/master/README.pl.md#transactional-inbox) obsługuje Outbox, Inbox i opcjonalne adaptery Kafki. Publikacja zwraca stały identyfikator po dodaniu wiadomości do kolejki. Nie czeka na brokera. [Spring](https://github.com/filipmikolajzeglen/fmz-cqrs-spring/blob/master/README.pl.md#transactional-inbox) i [Micronaut](https://github.com/filipmikolajzeglen/fmz-cqrs-micronaut/blob/master/README.pl.md#transactional-inbox) rejestrują executory przy integracji z JPA. Przy Micronaut Serde dodaj `@Serdeable` do zdarzenia.

## Strategie wyniku

| `ResultStrategy` | Wynik | Zachowanie |
| --- | --- | --- |
| `single()` | `T` | Dokładnie jeden rekord, inaczej wyjątek |
| `optional()` | `Optional<T>` | Zero lub jeden rekord, odrzuca wiele dopasowań |
| `all()` | `List<T>` | Wszystkie dopasowania |
| `exist()` | `Boolean` | Czy istnieje dopasowanie |
| `count()` | `Long` | Liczba dopasowań |
| `first()` | `Optional<T>` | Pierwsze dopasowanie, również przy wielu wynikach |
| `paged(page, size)` | `PagedResult<T>` | Strona numerowana od zera z liczbą elementów i stron |
| `sliced(offset, limit)` | `SliceResult<T>` | Przesunięcie i informacja o kolejnych wierszach |
| `cursor(limit[, token])` | `CursorResult<T>` | Sąsiednie strony według kluczy sortowania |

```java
// Get a single result (throws if not exactly one)
MyEntity entity = dispatcher.perform(myQuery, ResultStrategy.single());

// Get all results as a list
List<MyEntity> entities = dispatcher.perform(myQuery, ResultStrategy.all());

// Get a paged result
PagedResult<MyEntity> page = dispatcher.perform(myQuery, ResultStrategy.paged(0, 10));
```

Numery stron i przesunięcia są nieujemne. Rozmiary stron i limity muszą być dodatnie. Przesunięcie musi mieścić się w `int`. Wycinek i strona kursorowa potrzebują miejsca na dodatkowy wiersz. Po zastosowaniu przesunięcia w bazie performer wywołuje `expandPage(content, total)` albo `expandSlice(content, hasNext)`.

## Paginacja kursorowa w obu kierunkach


```java
CursorResult<MyEntity> first = dispatcher.perform(query, ResultStrategy.cursor(20));
if (first.hasNext()) {
    var second = dispatcher.perform(query, ResultStrategy.cursor(20, first.getNextCursor()));
    if (second.hasPrevious()) {
        var back = dispatcher.perform(query, ResultStrategy.cursor(20, second.getPreviousCursor()));
    }
}
```


Token zawiera kierunek. Przy każdym wywołaniu zachowaj zapytanie, filtry i sortowanie. Poprzedni kursor wskazuje zakres **przed pierwszym widocznym wierszem**, a następny **za ostatnim widocznym wierszem**. Obie strony zachowują kolejność prezentacji. Brak sąsiedniej strony oznacza `null`. Sprawdzaj `hasPrevious()` oraz `hasNext()`. Zacznij od `cursor(limit)`. Wersja dwuargumentowa odrzuca `null` i pusty token. Po zmianie limitu otrzymasz najbliższe wiersze z wybranej strony granicy.

`CursorResult` zawiera niemodyfikowalną listę, limit i dwa opcjonalne kierunki. Nie podaje liczby wszystkich wyników ani numeru strony. Każde wywołanie czyta aktualne dane. Zmiana kluczy sortowania może przesunąć rekord na inną stronę.


[Performer JPA](https://github.com/filipmikolajzeglen/fmz-cqrs-persistence) obsługuje paginację po kluczach. Własny visitor implementuje `visitCursor` dla `ResultStrategyType.CURSOR`. Performer odczytuje `getCursor()` i `getLimit()`, następnie wywołuje `expandCursor(content, previousCursor, nextCursor)` w kolejności prezentacji. Dla źródła obsługującego tylko ruch naprzód nadal można użyć `expandCursor(content, nextCursor)`. Samo `expand(list)` nie zna granicy. [Testy kursora](src/test/groovy/com/filipmikolajzeglen/cqrs/core/CursorResultStrategySpec.groovy)

## Sortowanie i DTO

`all`, `first`, `paged`, `sliced` i `cursor` obsługują sortowanie. Wywołuj metody w kolejności priorytetów. Dla każdego żądania twórz nową strategię.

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

[FMZ Assemblers](https://github.com/filipmikolajzeglen/fmz-assemblers) dostarcza `QueryAssembler`, `CommandAssembler` i `VoidCommandAssembler`. Jako publiczny executor lub performer zarejestruj assembler wejścia i wstrzyknij do niego assembler wyniku. `DelegatingQueryPerformer` i `DelegatingCommandExecutor` dostają kontekst z rejestru. `transformed(...)` zachowuje typ wyniku, sortowanie i oba kursory. Dostęp do danych zapewniają `DatabaseQuery`, `DatabaseCommand` i `DatabaseSuperCommand` z persistence.

## Mentoring

Paweł 'nivertius' Płazieński — [Perfectable](https://source.perfectable.org/)

## Prawa do operacji wewnętrznych

```java
interface Readers extends AccessGroup {}

@Access(groups = Readers.class)
final class ExampleEntityQuery extends Query<ExampleEntity> {}

var rights = AccessGrants.none().allowGroup(Readers.class);
var policy = AccessRules.forUser(() -> rights)
      .operation(ExampleEntityUpdateCommand.class)
      .build();
```

Reguła dopuszcza odczyt i odrzuca aktualizację, dopóki bieżący zestaw praw nie obejmuje tej komendy. W aplikacji przekazuj zaufanego dostawcę praw, np. `AccessRules.forUser(permissions::current)`. `@Access` bez grup wymaga bezpośredniego przyznania. `AccessGrants.fromRoles` odczytuje `@Grants` z klas ról. Brak deklaracji oznacza odmowę. Dokładne typy nie dziedziczą uprawnień. `@SameAccessAs` oraz `sameAccessAs` służą do pojedynczego aliasu wewnątrz backendu. Zduplikowane lub sprzeczne wpisy są błędami.

Zarejestruj politykę w dispatcherze albo przekaż ją jako wewnętrzną regułę `ClientSettings` w [FMZ Security](https://github.com/filipmikolajzeglen/fmz-security). Uwzględnij też zagnieżdżone operacje techniczne. Dane z MDC i metadane zdarzeń nie są źródłem uprawnień.
