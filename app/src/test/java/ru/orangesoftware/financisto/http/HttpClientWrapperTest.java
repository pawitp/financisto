package ru.orangesoftware.financisto.http;

import org.junit.Test;

import java.io.IOException;
import java.net.ServerSocket;

import okhttp3.OkHttpClient;

import static org.junit.Assert.assertThrows;

public class HttpClientWrapperTest {

    @Test
    public void should_tell_a_failed_connection() throws IOException {
        int port;
        try (ServerSocket socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        }
        // nothing listens there any more
        HttpClientWrapper client = new HttpClientWrapper(new OkHttpClient());
        assertThrows(ConnectionException.class, () -> client.getAsString("http://127.0.0.1:" + port + "/"));
    }

}
