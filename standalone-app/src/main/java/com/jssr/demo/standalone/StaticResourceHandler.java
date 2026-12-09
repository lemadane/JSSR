package com.jssr.demo.standalone;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

/** Serves one explicitly configured classpath resource. */
public final class StaticResourceHandler
  implements HttpHandler {
    final String content;
    final String contentType;

    public StaticResourceHandler(
      Class<?> owner,
      String resource,
      String contentType)
      throws IOException {
        this.contentType = contentType;
        try (var stream = owner.getResourceAsStream(
          resource)) {
            if (stream == null) {
                throw new IOException(
                  "Missing resource: " + resource);
            }
            content = new String(
              stream.readAllBytes(),
              StandardCharsets.UTF_8);
        }
    }

    @Override
    public void handle(HttpExchange exchange)
      throws IOException {
        HttpResponses.send(
          exchange,
          200,
          contentType,
          content);
    }
}
