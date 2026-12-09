package com.jssr.demo.standalone;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import com.sun.net.httpserver.HttpExchange;

final class HttpResponses {
    HttpResponses() {}

    static void send(
      HttpExchange exchange,
      int status,
      String type,
      String text)
      throws IOException {
        byte[] bytes = text.getBytes(
          StandardCharsets.UTF_8);
        exchange.getResponseHeaders()
          .set(
            "Content-Type",
            type + "; charset=UTF-8");
        exchange.sendResponseHeaders(
          status,
          bytes.length);
        exchange.getResponseBody()
          .write(bytes);
    }

    static void redirect(
      HttpExchange exchange,
      String location)
      throws IOException {
        exchange.getResponseHeaders()
          .set(
            "Location",
            location);
        exchange.sendResponseHeaders(
          303,
          -1);
    }
}
