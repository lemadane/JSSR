package com.jssr.demo.standalone;

import java.io.IOException;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

/** Routes are supplied by composition; adding an endpoint does not change this dispatcher. */
public final class HttpRouter
  implements HttpHandler {
    final List<Route> routes;

    public HttpRouter(List<Route> routes) {
        this.routes = List.copyOf(routes);
    }

    public record Route(
      String method,
      Pattern path,
      HttpHandler handler) {}

    @Override
    public void handle(HttpExchange exchange)
      throws IOException {
        try (exchange) {
            try {
                dispatch(exchange);
            } catch (InvalidRequestException ex) {
                HttpResponses.send(
                  exchange,
                  ex.status(),
                  "text/plain",
                  ex.getMessage());
            }
        }
    }

    void dispatch(HttpExchange exchange)
      throws IOException {
        var matching = routes.stream()
          .filter(
            route -> route.path()
              .matcher(
                exchange.getRequestURI()
                  .getPath())
              .matches())
          .toList();
        if (matching.isEmpty()) {
            HttpResponses.send(
              exchange,
              404,
              "text/plain",
              "Not found.");
            return;
        }
        for (Route route : matching) {
            if (route.method()
                .equals(
                  exchange.getRequestMethod())) {
                route.handler()
                  .handle(exchange);
                return;
            }
        }
        String allowed =
          matching.stream()
          .map(Route::method)
          .distinct()
          .collect(
            Collectors.joining(", "));
        exchange.getResponseHeaders()
          .set(
            "Allow",
            allowed);
        HttpResponses.send(
          exchange,
          405,
          "text/plain",
          "Method not allowed.");
    }
}
