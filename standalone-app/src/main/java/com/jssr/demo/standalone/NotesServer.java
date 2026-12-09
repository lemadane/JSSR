package com.jssr.demo.standalone;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

/** Owns the HTTP listener and its executor, independent of application routes. */
public final class NotesServer
  implements AutoCloseable {
    final HttpServer server;
    final ExecutorService executor;

    public NotesServer(
      int port,
      HttpHandler handler)
      throws IOException {
        server = HttpServer.create(
          new InetSocketAddress(
            "127.0.0.1",
            port),
          0);
        executor = Executors.newFixedThreadPool(4);
        server.setExecutor(executor);
        server.createContext(
          "/",
          handler);
    }

    public void start() {
        server.start();
    }

    public int port() {
        return server.getAddress()
          .getPort();
    }

    @Override
    public void close() {
        server.stop(0);
        executor.shutdownNow();
    }
}
