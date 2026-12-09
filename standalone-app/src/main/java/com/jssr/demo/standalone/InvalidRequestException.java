package com.jssr.demo.standalone;

/** An expected client error; programming and rendering failures are not client errors. */
final class InvalidRequestException
  extends RuntimeException {
    final int status;

    InvalidRequestException(
      int status,
      String message) {
        super(message);
        this.status = status;
    }

    int status() {
        return status;
    }
}
