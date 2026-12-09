package com.jssr.demo.standalone;

import java.io.IOException;
import java.util.List;
import java.util.regex.Pattern;

import com.jssr.core.Jssr;

/** Composition root: wires the Java-only application and exposes its lifecycle. */
public final class NotesApplication
  implements AutoCloseable {
    final NotesServer server;

    public NotesApplication(int port)
      throws IOException {
        this(
          port,
          new InMemoryNoteRepository());
    }

    public NotesApplication(
      int port,
      NoteRepository repository)
      throws IOException {
        // Discover annotated components once, before serving requests.
        Jssr.registerPackage(NotesApplication.class);
        var controller = new NotesController(
          new NotesService(repository),
          Jssr::render);
        var stylesheet = new StaticResourceHandler(
          NotesApplication.class,
          "/style.css",
          "text/css");
        var router = new HttpRouter(
          List.of(
            new HttpRouter.Route(
              "GET",
              Pattern.compile("/"),
              controller::list),
            new HttpRouter.Route(
              "GET",
              Pattern.compile("/style\\.css"),
              stylesheet),
            new HttpRouter.Route(
              "POST",
              Pattern.compile("/notes"),
              controller::add),
            new HttpRouter.Route(
              "POST",
              Pattern.compile("/notes/[0-9]+/delete"),
              controller::delete)));
        server = new NotesServer(
          port,
          router);
    }

    public void start() {
        server.start();
    }

    public int port() {
        return server.port();
    }

    @Override
    public void close() {
        server.close();
    }

    public static void main(String[] args)
      throws IOException {
        int port = args.length == 0
          ? 8082
          : Integer.parseInt(args[0]);
        NotesApplication app = new NotesApplication(port);
        Runtime.getRuntime()
          .addShutdownHook(
            new Thread(app::close));
        app.start();
        System.out.println(
          "Little Notes is running at http://localhost:" + app.port());
    }
}
