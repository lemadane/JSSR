# Phone Book — Spring Boot + annotated JSSR components

A runnable contact directory using `@com.jssr.annotation.JssrComponent` records. Search by name, phone, or email; add, edit, and delete contacts using ordinary HTML forms. No JavaScript, database, or additional UI libraries are needed. Contacts are kept in memory and reset on restart.

## Run

From the repository root, with JDK 17 or newer:

```sh
./gradlew :phonebook-app:bootRun
```

Open http://localhost:8081. The app binds to loopback and uses port 8081 so it can run alongside the todo demo on port 8080.

To build and run the executable Spring Boot JAR:

```sh
./gradlew :phonebook-app:bootJar
java -jar phonebook-app/build/libs/phonebook-app-1.0.0-SNAPSHOT.jar
```

## Annotation-based components

All four UI records use the annotation, without implementing the JSSR interface:

```java
import java.util.List;

import com.jssr.annotation.JssrComponent;

@JssrComponent
public record ContactList(List<Contact> contacts) {
    public String render() {
        return """
                <table>
                    @for (contact : contacts) {
                        <ContactRow contact="${contact}" />
                    }
                </table>
                """;
    }
}
```

`PhoneBookApplication` declares `@EnableJssr` once. It discovers the annotated records in the application package and installs the Spring MVC converter. Components need no manual registration, and controllers return `PhoneBookPage` directly (or inside `ResponseEntity`).

The component tree is `PhoneBookPage` → `ContactList` → `ContactRow`, with `ContactForm` interpolated directly into the page. `Contact` is an ordinary data record. Dynamic links and form actions use `SafeUrl`; user text is escaped by JSSR.

The demo uses `implementation project(':')` and `annotationProcessor project(':')` to use this checkout's JSSR implementation and validate component declarations at compile time. These annotation features are included in the 1.4.0 source build, pending publication, and are not available in the 1.3.0 artifact. Spring Boot supplies the web server; no dependencies were added to the JSSR core.

## Tests

```sh
./gradlew :phonebook-app:test
```

[PhoneBookE2ETest](src/test/java/com/jssr/demo/phonebook/PhoneBookE2ETest.java) starts a real HTTP server on a random port and checks rendering and CSS, contact CRUD and search, invalid inputs and missing contacts, and HTML escaping.

The four HTTP tests cover the annotated component tree, contact CRUD and search,
validation and missing IDs, and HTML escaping. Run all repository checks with
`./gradlew check --rerun-tasks`.

For the same annotation style without Spring or `@EnableJssr`, see
[Little Notes](../standalone-app/README.md). For the interface declaration style,
see the [todo app](../todo-app/README.md).
