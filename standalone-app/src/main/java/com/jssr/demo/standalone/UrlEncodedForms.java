package com.jssr.demo.standalone;

import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import com.sun.net.httpserver.HttpExchange;

final class UrlEncodedForms {
    static final int MAX_BODY_BYTES = 8192;

    UrlEncodedForms() {}

    static Map<String, String> read(HttpExchange exchange)
      throws IOException {
        String type =
          exchange.getRequestHeaders()
          .getFirst("Content-Type");
        if (type == null || !type.split(
          ";",
          2)[0].trim()
            .equalsIgnoreCase("application/x-www-form-urlencoded")) {
            throw new InvalidRequestException(
              415,
              "Expected a URL-encoded form.");
        }
        byte[] body =
          exchange.getRequestBody()
          .readNBytes(MAX_BODY_BYTES + 1);
        if (body.length > MAX_BODY_BYTES) {
            throw new InvalidRequestException(
              413,
              "Form too large.");
        }
        return decode(
          new String(
            body,
            StandardCharsets.UTF_8));
    }

    static Map<String, String> decode(String encoded) {
        Map<String, String> result = new HashMap<>();
        if (encoded == null || encoded.isEmpty()) {
            return result;
        }
        try {
            for (String field : encoded.split("&")) {
                String[] pair = field.split(
                  "=",
                  2);
                result.put(
                  URLDecoder.decode(
                    pair[0],
                    StandardCharsets.UTF_8),
                  URLDecoder.decode(
                    pair.length == 2
                      ? pair[1]
                      : "",
                    StandardCharsets.UTF_8));
            }
        } catch (IllegalArgumentException ex) {
            throw new InvalidRequestException(
              400,
              "Invalid request.");
        }
        return result;
    }
}
