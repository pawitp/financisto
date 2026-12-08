package ru.orangesoftware.financisto.sync;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import okhttp3.FormBody;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.BufferedSource;

/**
 * HTTP for sync and sign-in. Every address must be https, except loopback (for tests: only debug
 * builds let Android send cleartext there, see src/debug/res/xml/network_security_config.xml).
 */
final class SyncHttp {

    /** Answers are small JSON objects; a larger one is refused rather than read into memory. */
    static final long MAX_RESPONSE = 1024 * 1024;

    private static volatile OkHttpClient sharedClient;

    final OkHttpClient client;

    SyncHttp(OkHttpClient client) {
        this.client = client;
    }

    static SyncHttp get() {
        OkHttpClient c = sharedClient;
        if (c == null) {
            synchronized (SyncHttp.class) {
                c = sharedClient;
                if (c == null) {
                    c = new OkHttpClient.Builder()
                            .connectTimeout(20, TimeUnit.SECONDS)
                            .readTimeout(60, TimeUnit.SECONDS)
                            .writeTimeout(120, TimeUnit.SECONDS)
                            .followRedirects(false)
                            .build();
                    sharedClient = c;
                }
            }
        }
        return new SyncHttp(c);
    }

    static void requireSecure(HttpUrl url) throws IOException {
        if (url.isHttps()) {
            return;
        }
        String host = url.host();
        if ("localhost".equals(host) || "127.0.0.1".equals(host) || "::1".equals(host)) {
            return;
        }
        throw new IOException("Only https addresses are allowed: " + url.redact());
    }

    JSONObject getJson(HttpUrl url) throws IOException {
        requireSecure(url);
        Request request = new Request.Builder().url(url).header("Accept", "application/json").build();
        return execute(request);
    }

    JSONObject postForm(String url, Map<String, String> fields) throws IOException {
        HttpUrl u = HttpUrl.get(url);
        requireSecure(u);
        FormBody.Builder form = new FormBody.Builder();
        for (Map.Entry<String, String> e : fields.entrySet()) {
            if (e.getValue() != null && !e.getValue().isEmpty()) {
                form.add(e.getKey(), e.getValue());
            }
        }
        Request request = new Request.Builder().url(u).header("Accept", "application/json").post(form.build()).build();
        return execute(request);
    }

    JSONObject send(HttpUrl url, String method, RequestBody body, String accessToken) throws IOException {
        requireSecure(url);
        Request request = new Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("Authorization", "Bearer " + accessToken)
                .method(method, body)
                .build();
        return execute(request);
    }

    private JSONObject execute(Request request) throws IOException {
        try (Response response = client.newCall(request).execute()) {
            ResponseBody body = response.body();
            String text = "";
            if (body != null) {
                BufferedSource source = body.source();
                if (source.request(MAX_RESPONSE + 1)) {
                    throw new IOException("The response from " + request.url().redact() + " is too large");
                }
                text = source.readUtf8();
            }
            if (!response.isSuccessful()) {
                throw new HttpStatusException(response.code(), text);
            }
            try {
                return text.isEmpty() ? new JSONObject() : new JSONObject(text);
            } catch (JSONException e) {
                throw new IOException("Expected JSON from " + request.url().redact(), e);
            }
        }
    }

    static final class HttpStatusException extends IOException {
        final int code;
        final String body;

        HttpStatusException(int code, String body) {
            super("HTTP " + code + (body != null && !body.isEmpty() ? ": " + abbreviate(body) : ""));
            this.code = code;
            this.body = body;
        }

        /** The OAuth error code of a token endpoint error, such as invalid_grant. */
        String oauthError() {
            try {
                return new JSONObject(body).optString("error", "");
            } catch (JSONException e) {
                return "";
            }
        }

        private static String abbreviate(String s) {
            return s.length() > 200 ? s.substring(0, 200) + "…" : s;
        }
    }
}
