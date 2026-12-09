# Contributing to JSSR

Thank you for your interest in contributing to **JSSR (Java Server-Side Rendering)**! We welcome contributions that maintain our high standards for security, performance, and code quality.

---

## Code of Conduct

All contributors are expected to uphold respectful, inclusive, and professional collaboration across all project interactions.

---

## How to Report Bugs

Before creating a bug report, check existing open issues to avoid duplicates.

When submitting a bug report:
1. Use the **Bug Report** issue template.
2. Provide a clear, descriptive title.
3. Include your Java runtime version (`java -version`), OS, and Gradle version.
4. Supply a minimal reproducible code example or test case demonstrating the bug.
5. If reporting an error, include the un-truncated stack trace.

> [!CAUTION]
> **Security Vulnerabilities**: Do NOT submit security vulnerabilities through public GitHub issues. Follow the private disclosure process in [SECURITY.md](SECURITY.md).

---

## Allocation & Performance Constraints

JSSR is designed for zero-dependency, ultra-fast SSR workloads in production environments. Any code changes must respect the following strict performance constraints:

1. **Zero Runtime Reflection Overhead**: All component reflection must be cached via `ClassValue<ComponentMetadata>`. No repeated reflection calls (`getRecordComponents`, `getMethod`) on render passes.
2. **Minimal Garbage Collection / Memory Allocation**: Avoid allocating transient maps, regex objects, or array buffers during `interpolateVariables` or `render()`.
3. **Single-Pass Parsing**: Scanning and interpolation must complete in a single pass over the template string.
4. **Zero Production Runtime Dependencies**: `jssr-core` must retain ZERO third-party runtime dependencies.

---

## Pull Request Standards

All Pull Requests (PRs) must meet the following criteria before approval:

### 1. Architectural Guidelines
- **Record-First Design**: UI components are immutable public Java records that implement `com.jssr.core.JssrComponent` or use `@com.jssr.annotation.JssrComponent`.
- **Fail-Closed Security**: Any ambiguous or potentially unsafe context interpolation must fail closed with an explicit `IllegalArgumentException`.
- **Explicit Type Escaping**: Use `SafeUrl`, `BooleanAttribute`, `HtmlAttribute`, or `RawHtml` for specialized contexts; never allow plain `String` to produce raw HTML or dynamic attributes.

### 2. Testing Requirements
- Every new feature or bug fix MUST include corresponding tests in the affected project. Core tests belong in `src/test/java`; example tests belong in that example’s `src/test/java`.
- Security fixes MUST include regression test cases proving payload neutralization.
- Run the full test suite locally against both Spring Boot 3.4.2 and Spring Boot 4.0.0 before submitting a PR:
  ```bash
  ./gradlew check --rerun-tasks
  ./gradlew check -PspringBootVersion=4.0.0 --rerun-tasks
  ```
- All automated test matrix jobs across Java 17, 21, and 25 $\times$ Spring Boot 3.4.2 & 4.0.0 must pass in CI.

### 3. Code Style & Conventions
- Follow standard Java code formatting conventions.
- Maintain clean docstrings for public APIs (`JssrComponent`, `SafeUrl`, `RawHtml`, `BooleanAttribute`, `HtmlAttribute`).
- Keep lines concise and avoid unnecessary code churn.

---

## Development Setup

1. **Clone the repository**:
   ```bash
   git clone https://github.com/lemadane/JSSR.git
   cd JSSR
   ```
2. **Ensure Java 17+ is installed**:
   ```bash
   export JAVA_HOME=/path/to/jdk-17
   ```
3. **Build and test**:
   ```bash
   ./gradlew build
   ./gradlew check
   ```

## Component Discovery Changes

Keep non-Spring discovery in the core dependent only on JDK APIs. Spring discovery
belongs in the optional `com.jssr.spring` integration. Both mechanisms run at
application startup, not during rendering; neither should instantiate discovered
records or run their static initializers.

Run the full regression suite after changing discovery:

```bash
./gradlew check
```

Relevant coverage includes `ComponentDiscoveryTest`, `StandaloneDiscoveryE2ETest`,
`JssrComponentRegistrarTest`, `AutoRegistrationE2ETest`, and
`RealBootJarIntegrationTest`, plus the todo, phone book, and standalone demo tests. Preserve checks for public
records, recursive package discovery, duplicate names, repeated registration,
class directories, JARs without directory entries, and custom class loaders.

Keep [the setup guide](README.md#component-registration-choose-one-setup), the
[todo](todo-app/README.md#component-registration), [phone book](phonebook-app/README.md),
and [standalone](standalone-app/README.md) documentation, and the
[changelog](CHANGELOG.md) consistent. Do not describe
unreleased discovery APIs as available in a previously published artifact.

Both component declaration styles must share rendering and escaping behavior.
Cover mixed component trees in both rendering modes and direct annotated Spring MVC
responses. `AnnotationComponentsTest` exercises parity; `AnnotationProcessorTest`
compiles consumer code against the packaged JAR, checking processor discovery and
invalid contracts. Keep processor dependencies limited to JDK APIs and document that
annotation users must enable processing for compile-time checks.

## Example Applications and Formatting

Keep the standalone example and its tests dependent only on JSSR and JDK APIs.
`standalone-app:check` runs the plain-Java `e2eTest` task; the usual JUnit/TestNG `test`
task is intentionally skipped. Keep repository substitution and HTTP behavior checks
when changing its storage, routing, or rendering boundaries.

The Spring examples use their own Boot 3.4.2 dependencies. The `springBootVersion`
property changes the library and executable-JAR integration fixture, not those demos.

In the standalone templates, place HTML attributes on separate lines and preserve
whitespace-sensitive values such as textarea content. Internal declarations use package
visibility by project preference; do not reintroduce `private` there during formatting.
This convention is specific to the example, not a core-library access policy.

Do not commit generated outputs: `build/` and `builds/` directories are ignored at all
levels. Keep example READMEs, the root example table, and the changelog in
sync when adding or changing run commands or startup registration.
