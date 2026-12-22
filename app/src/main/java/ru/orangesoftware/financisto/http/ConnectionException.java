package ru.orangesoftware.financisto.http;

import java.io.IOException;

/** A request that got no answer: the phone is offline, or the server cannot be reached or timed out. */
public class ConnectionException extends IOException {

    public ConnectionException(IOException cause) {
        super(cause.getMessage() != null ? cause.getMessage() : cause.toString(), cause);
    }

}
