package com.jssr.demo.standalone;

import java.io.IOException;
import java.util.Objects;
import java.util.function.Function;

import com.sun.net.httpserver.HttpExchange;

/** Adapts HTTP requests to note use cases and rendered pages. */
public final class NotesController {
    final NotesService service;
    final Function<NotesPage, String> renderer;

    public NotesController(
      NotesService service,
      Function<NotesPage, String> renderer) {
        this.service = Objects.requireNonNull(service);
        this.renderer = Objects.requireNonNull(renderer);
    }

    public void list(HttpExchange exchange)
      throws IOException {
        String query = UrlEncodedForms.decode(
          exchange.getRequestURI()
            .getRawQuery())
          .getOrDefault(
            "q",
            "");
        page(
          exchange,
          200,
          query,
          "",
          "");
    }

    public void add(HttpExchange exchange)
      throws IOException {
        var result = service.add(
          UrlEncodedForms.read(exchange)
            .getOrDefault(
              "text",
              ""));
        if (!result.accepted()) {
            page(
              exchange,
              400,
              "",
              result.text(),
              result.error());
            return;
        }
        HttpResponses.redirect(
          exchange,
          "/");
    }

    public void delete(HttpExchange exchange)
      throws IOException {
        long id;
        try {
            id = Long.parseLong(
              exchange.getRequestURI()
                .getPath()
                .split("/")[2]);
        } catch (NumberFormatException ex) {
            throw new InvalidRequestException(
              400,
              "Invalid request.");
        }
        if (!service.delete(id)) {
            throw new InvalidRequestException(
              404,
              "Note not found.");
        }
        HttpResponses.redirect(
          exchange,
          "/");
    }

    void page(
      HttpExchange exchange,
      int status,
      String query,
      String draft,
      String error)
      throws IOException {
        var page = new NotesPage(
          service.search(query),
          query,
          draft,
          error);
        HttpResponses.send(
          exchange,
          status,
          "text/html",
          renderer.apply(page));
    }
}
