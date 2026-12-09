# Little Notes — Java-only JSSR web app

A standalone web application using `@com.jssr.annotation.JssrComponent` records and the JDK's `HttpServer`. Add, search, and delete notes with ordinary HTML forms. No Spring, `@EnableJssr`, JavaScript, or third-party runtime or test libraries are used. The only application dependency is JSSR itself.

## Run

From the repository root with JDK 17 or newer:

```sh
./gradlew :standalone-app:run
```

Open http://localhost:8082. The server binds to loopback, so it can run alongside the todo and phone book demos. Notes are kept in memory and reset on restart.

To choose another port:

```sh
./gradlew :standalone-app:run --args='8090'
```

Build a distribution and run without Gradle:

```sh
./gradlew :standalone-app:installDist
standalone-app/build/install/standalone-app/bin/standalone-app
```

The distribution includes the application JAR, JSSR JAR, and launch scripts. A Java 17+ runtime is still required. Stop the app with Ctrl+C.

## How discovery works without Spring

`NotesApplication` calls this once before starting the server:

```java
Jssr.registerPackage(NotesApplication.class);
```

JSSR discovers annotated records in that package and its subpackages. There is no per-component registration and no `@EnableJssr`. This explicit startup call is required in this non-Spring example.

Both `NotesPage` and `NoteCard` are annotated records:

```java
import com.jssr.annotation.JssrComponent;

@JssrComponent
public record NoteCard(Note note) {
    public String render() {
        return """
                <article>
                  ${note.text}
                </article>
                """;
    }
}
```

The page uses nested `<NoteCard note="${note}" />` tags. `NotesApplication` injects `Jssr::render` into `NotesController`. The controller builds a `NotesPage` and invokes that renderer; `HttpResponses` writes the result as UTF-8. User text is escaped automatically, and dynamic form actions use `SafeUrl`.

The Gradle annotation processor validates component declarations at compile time. This example uses the local JSSR 1.4.0 project, pending publication; annotation support is not included in version 1.3.0. JSSR's optional Spring integration is not loaded, and the runtime classpath contains only this app and JSSR.

## Tests

```sh
./gradlew :standalone-app:check
```

The `e2eTest` task runs [NotesE2ETest](src/test/java/com/jssr/demo/standalone/NotesE2ETest.java), a plain Java test program using the JDK HTTP client against a real server on a random port. Failed assertions fail the Gradle build. It covers page and stylesheet rendering, annotation discovery through nested tags, add/search/delete, UTF-8 and HTML escaping, input validation, body size limits, and HTTP routing. No JUnit dependency is needed. The standard Gradle `test` task is intentionally
skipped; it depends on `e2eTest`, which also runs as part of `check`.
[NotesDesignTest](src/test/java/com/jssr/demo/standalone/NotesDesignTest.java) adds
repository contract, service, renderer substitution, and route-extension checks.

Run all repository checks with `./gradlew check --rerun-tasks`.

## Responsibilities and extension points

`NotesApplication` is the composition root: it selects implementations, declares routes,
registers JSSR components once, and delegates lifecycle operations to `NotesServer`.

| Responsibility | Implementation |
| --- | --- |
| HTTP listener and executor lifecycle | `NotesServer` |
| Route matching, 404/405 responses, expected request errors | `HttpRouter` |
| HTTP adaptation for note use cases | `NotesController` |
| Validation, normalization, search ordering | `NotesService` |
| Storage contract / default implementation | `NoteRepository` / `InMemoryNoteRepository` |
| URL-encoded form decoding and request limits | `UrlEncodedForms` |
| HTTP response encoding | `HttpResponses` |
| Static stylesheet delivery | `StaticResourceHandler` |
| HTML templates | `NotesPage`, `NoteCard` |

This applies SOLID through focused responsibilities and explicit extension points:

- Add routes by supplying `HttpRouter.Route` entries; the dispatcher stays unchanged.
- Replace storage by implementing the three-method `NoteRepository` contract and
  supplying it to `NotesApplication(int, NoteRepository)`. `NotesService` depends on
  that interface rather than a particular storage implementation.
- Replace rendering by passing a `Function<NotesPage, String>` to `NotesController`.
  The default composition supplies `Jssr::render`.
- HTTP handlers use the JDK's small `HttpHandler` interface. No dependency injection
  framework or third-party library is needed.

SOLID is design guidance, not a measurable “100%” certification. Repository contracts
are documented and tested against two implementations. The same three HTTP scenarios
run against both, for six scenarios total. Additional checks cover service rules,
renderer substitution, and adding a route without modifying the dispatcher.

## Source conventions

HTML templates use multiline attributes and consistent nesting. Keep `${draft}`
adjacent to the textarea tags so formatting does not insert whitespace into its value.
Explicitly declared internal members use package visibility rather than `private` in
this example. This exposes them to other classes in the package; it does not make them
public APIs or imply that removing access modifiers is a SOLID requirement.

Gradle outputs under `build/` and any `builds/` directories are ignored at every level.
Edit files in `src/`, then restart the application to load rebuilt classes.

For Spring examples, see the [annotated phone book](../phonebook-app/README.md) and
[interface-based todo app](../todo-app/README.md).
