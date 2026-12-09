package com.jssr.demo.standalone;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Exercises dependency substitution and extension without JSSR or a test framework. */
final class NotesDesignTest {
    static void run() throws Exception {
        repositoryContract(new InMemoryNoteRepository());
        repositoryContract(new AlternateRepository());
        serviceRules();
        injectedRendererAndRoute();
    }

    static void repositoryContract(NoteRepository repository) {
        var first = repository.add("One");
        var snapshot = repository.findAll();
        var second = repository.add("Two");
        require(first.id() > 0 && second.id() > 0 && first.id() != second.id(), "Unique positive IDs");
        require(first.text().equals("One") && second.text().equals("Two"), "Preserve stored text");
        require(snapshot.size() == 1, "Reads are detached snapshots");
        require(repository.delete(first.id()), "Delete existing note");
        require(!repository.delete(first.id()), "Repeated deletion reports absence");
        require(repository.findAll().equals(List.of(second)), "Other notes survive deletion");
    }

    static void serviceRules() {
        NoteRepository repository = new AlternateRepository();
        var service = new NotesService(repository);
        require(!service.add(" ").accepted(), "Reject blank text");
        require(!service.add("a".repeat(501)).accepted(), "Reject excessive text");
        require(repository.findAll().isEmpty(), "Invalid notes never reach storage");
        require(service.add("  First idea  ").accepted(), "Accept trimmed text");
        require(service.add("Second IDEA").accepted(), "Accept another note");
        var found = service.search("idea");
        require(found.size() == 2 && found.get(0).text().equals("Second IDEA"), "Newest first search");
        require(found.get(1).text().equals("First idea"), "Normalize input");
    }

    static void injectedRendererAndRoute() throws Exception {
        var service = new NotesService(new AlternateRepository());
        service.add("Injected note");
        var controller = new NotesController(service, page -> "Custom renderer: " + page.notes().get(0).text());
        var router = new HttpRouter(List.of(
                new HttpRouter.Route("GET", Pattern.compile("/"), controller::list),
                new HttpRouter.Route("GET", Pattern.compile("/health"),
                        exchange -> HttpResponses.send(exchange, 200, "text/plain", "Ready"))));
        try (var server = new NotesServer(0, router)) {
            server.start();
            var client = HttpClient.newHttpClient();
            String base = "http://127.0.0.1:" + server.port();
            var page = client.send(HttpRequest.newBuilder(URI.create(base + "/")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            require(page.statusCode() == 200 && page.body().equals("Custom renderer: Injected note"),
                    "Controller accepts a replacement renderer");
            var health = client.send(HttpRequest.newBuilder(URI.create(base + "/health")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            require(health.statusCode() == 200 && health.body().equals("Ready"),
                    "Router supports added handlers without changing dispatch logic");
        }
    }

    static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    /** A different storage implementation exercising the public repository contract. */
    static final class AlternateRepository implements NoteRepository {
        final Map<Long, Note> notes = new LinkedHashMap<>();
        long nextId = 100;

        @Override
        public synchronized List<Note> findAll() {
            return new ArrayList<>(notes.values());
        }

        @Override
        public synchronized Note add(String text) {
            var note = new Note(++nextId, text);
            notes.put(note.id(), note);
            return note;
        }

        @Override
        public synchronized boolean delete(long id) {
            return notes.remove(id) != null;
        }
    }
}
