package com.jssr.demo.standalone;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/** Executable HTTP tests: no test framework or third-party dependencies. */
public final class NotesE2ETest {
    final HttpClient client = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();
    final String base;

    NotesE2ETest(int port) {
        base = "http://127.0.0.1:" + port;
    }

    public static void main(String[] args) throws Exception {
        NotesDesignTest.run();
        for (NoteRepository repository : java.util.List.of(
                new InMemoryNoteRepository(), new NotesDesignTest.AlternateRepository())) {
            try (var app = new NotesApplication(0, repository)) {
                app.start();
                var tests = new NotesE2ETest(app.port());
                tests.rendering();
                tests.notesFlow();
                tests.validationAndRouting();
            }
        }
        System.out.println("Passed 6 HTTP scenarios plus repository, service, renderer, and routing checks.");
    }

    void rendering() throws Exception {
        var page = get("/");
        status(page, 200);
        require(page.headers().firstValue("Content-Type").orElse("").contains("text/html"),
                "HTML content type");
        require(page.body().contains("Little Notes") && page.body().contains("No notes found"),
                "Initial empty page");
        require(!page.body().contains("${") && !page.body().contains("@for"), "Rendered template");
        var css = get("/style.css");
        status(css, 200);
        require(css.headers().firstValue("Content-Type").orElse("").contains("text/css"),
                "CSS content type");
    }

    void notesFlow() throws Exception {
        String note = "Remember <Friends> & \"Family\" — café";
        var created = post("/notes", "text=" + encode(note));
        status(created, 303);
        require(created.headers().firstValue("Location").orElse("").equals("/"),
                "Redirect after add");
        var page = get("/?q=REMEMBER");
        status(page, 200);
        require(page.body().contains("&lt;Friends&gt; &amp; &quot;Family&quot; — café"),
                "Escaped UTF-8 note");
        require(!page.body().contains("<NoteCard") && !page.body().contains("<Friends>"),
                "Nested annotation discovery");
        require(get("/?q=unmatched").body().contains("No notes found"), "Search filtering");
        require(get("/?q=" + encode("\"<&")).body().contains("value=\"&quot;&lt;&amp;\""),
                "Search attribute escaping");
        var matcher = Pattern.compile("action=\"(/notes/[0-9]+/delete)\"").matcher(page.body());
        require(matcher.find(), "Delete action rendered");
        String delete = matcher.group(1);
        status(get(delete), 405);
        require(get("/").body().contains("Remember"), "GET cannot delete");
        status(post(delete, ""), 303);
        require(get("/").body().contains("No notes found"), "Deleted note absent");
        status(post(delete, ""), 404);
    }

    void validationAndRouting() throws Exception {
        status(post("/notes", "text=+"), 400);
        var invalid = post("/notes", "text=" + encode("a".repeat(501)));
        status(invalid, 400);
        require(invalid.body().contains("Enter a note") && invalid.body().contains("a".repeat(501)),
                "Validation preserves draft");
        status(post("/notes", "text=%ZZ"), 400);
        status(post("/notes", "text=" + "a".repeat(8200)), 413);
        var wrongType = client.send(
                HttpRequest.newBuilder(URI.create(base + "/notes"))
                        .header("Content-Type", "text/plain")
                        .POST(HttpRequest.BodyPublishers.ofString("hello"))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        status(wrongType, 415);
        var wrongMethod = get("/notes");
        status(wrongMethod, 405);
        require(wrongMethod.headers().firstValue("Allow").orElse("").equals("POST"),
                "Allowed method header");
        status(get("/missing"), 404);
        status(get("/style.css/missing"), 404);
        require(get("/").body().contains("No notes found"), "Invalid requests do not create notes");
    }

    HttpResponse<String> get(String path) throws Exception {
        return client.send(
                HttpRequest.newBuilder(URI.create(base + path))
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    HttpResponse<String> post(String path, String body) throws Exception {
        return client.send(
                HttpRequest.newBuilder(URI.create(base + path))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(body))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    static void status(HttpResponse<String> response, int expected) {
        require(response.statusCode() == expected,
                "Expected HTTP " + expected + ", got " + response.statusCode());
    }

    static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
