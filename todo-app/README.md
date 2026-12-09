# Todo App Demo (JSSR Subproject)

A tiny Spring Boot MVC todo demo rendered with JSSR components.

## Run

From the repository root:

```bash
./gradlew :todo-app:bootRun
```

Open: http://localhost:8080/todos

## What It Demonstrates

- JSSR component rendering in Spring MVC responses
- Record-based UI components (`TodoPage`, `TodoRow`)
- In-memory todo state with add + toggle actions
- Server-rendered HTML forms without front-end build tooling

## Component Registration

This demo uses the unreleased discovery feature from the local project dependency.
`TodoAppApplication` enables it once:

```java
@SpringBootApplication
@EnableJssr
public class TodoAppApplication {
    // Existing main method starts Spring Boot.
}
```

Import `EnableJssr` from `com.jssr.spring`. It registers public component records
in `com.jssr.demo.todo` and its subpackages at startup and installs the MVC converter.
`TodoPage`, `TodoList`, `TodoRow`, and the other components need no static registration
blocks. Do not also call `JssrComponent.registerPackage(...)` in this Spring demo.

For applications without Spring, use the one-time startup call instead; see
[component registration options](../README.md#component-registration-choose-one-setup).
Neither discovery option is included in the published `1.3.0` artifact yet.

The demo currently uses interface-based records. Annotated records using
`com.jssr.annotation.JssrComponent` can be mixed into the same component tree and
will be discovered by the same `@EnableJssr` setup. The declaration annotation is
separate from the application startup annotation; see
[the two component styles and processor setup](../README.md#component-declaration-interface-or-annotation).
