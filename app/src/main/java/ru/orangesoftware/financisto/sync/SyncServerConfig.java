package ru.orangesoftware.financisto.sync;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;

import okhttp3.HttpUrl;

/**
 * What the app learns from the sync server the user entered: nothing about any particular
 * server is built into the app.
 * <ol>
 * <li>{@code GET <server>/.well-known/financisto-sync} names the OAuth issuer, the client id,
 * the scopes and, optionally, the resource (RFC 8707) that access tokens must be issued for.</li>
 * <li>{@code GET <issuer>/.well-known/openid-configuration} gives the authorization and token
 * endpoints.</li>
 * </ol>
 */
public final class SyncServerConfig {

    static final String METADATA_PATH = ".well-known/financisto-sync";

    final String serverUrl;
    final String issuer;
    final String clientId;
    final String resource;
    final String scope;
    final String authorizationEndpoint;
    final String tokenEndpoint;

    SyncServerConfig(String serverUrl, String issuer, String clientId, String resource, String scope,
                     String authorizationEndpoint, String tokenEndpoint) {
        this.serverUrl = serverUrl;
        this.issuer = issuer;
        this.clientId = clientId;
        this.resource = resource;
        this.scope = scope;
        this.authorizationEndpoint = authorizationEndpoint;
        this.tokenEndpoint = tokenEndpoint;
    }

    /**
     * Normalizes what the user typed: a scheme is added if missing, and the path always ends
     * with a slash so that relative API paths resolve under it.
     */
    static HttpUrl parseServerUrl(String input) throws IOException {
        String s = input == null ? "" : input.trim();
        if (s.isEmpty()) {
            throw new IOException("No sync server set");
        }
        if (!s.contains("://")) {
            s = "https://" + s;
        }
        HttpUrl url = HttpUrl.parse(s);
        if (url == null) {
            throw new IOException("Not a valid server address: " + input);
        }
        SyncHttp.requireSecure(url);
        if (url.query() != null || url.fragment() != null) {
            throw new IOException("The server address must not have a query or fragment");
        }
        String path = url.encodedPath();
        if (!path.endsWith("/")) {
            url = url.newBuilder().encodedPath(path + "/").build();
        }
        return url;
    }

    static SyncServerConfig discover(SyncHttp http, String serverInput) throws IOException {
        HttpUrl server = parseServerUrl(serverInput);
        try {
            JSONObject meta = http.getJson(server.resolve(METADATA_PATH));
            String issuer = requireString(meta, "issuer");
            String clientId = requireString(meta, "client_id");
            String resource = meta.optString("resource", "");
            String scope = meta.optString("scope", "offline_access");

            HttpUrl issuerUrl = HttpUrl.parse(issuer);
            if (issuerUrl == null) {
                throw new IOException("The server named an invalid issuer: " + issuer);
            }
            SyncHttp.requireSecure(issuerUrl);
            String base = issuer.endsWith("/") ? issuer : issuer + "/";
            JSONObject oidc = http.getJson(HttpUrl.get(base + ".well-known/openid-configuration"));
            if (!issuer.equals(oidc.optString("issuer"))) {
                throw new IOException("The issuer's metadata names a different issuer");
            }
            String authorization = requireString(oidc, "authorization_endpoint");
            String token = requireString(oidc, "token_endpoint");
            SyncHttp.requireSecure(HttpUrl.get(authorization));
            SyncHttp.requireSecure(HttpUrl.get(token));
            return new SyncServerConfig(server.toString(), issuer, clientId, resource, scope, authorization, token);
        } catch (IllegalArgumentException e) {
            throw new IOException("Unexpected answer from the server: " + e.getMessage(), e);
        }
    }

    private static String requireString(JSONObject o, String key) throws IOException {
        String value = o.optString(key, "");
        if (value.isEmpty()) {
            throw new IOException("The server's metadata has no " + key);
        }
        return value;
    }

    HttpUrl api(String path) {
        return HttpUrl.get(serverUrl).resolve(path);
    }

    String toJson() {
        try {
            return new JSONObject()
                    .put("server_url", serverUrl)
                    .put("issuer", issuer)
                    .put("client_id", clientId)
                    .put("resource", resource)
                    .put("scope", scope)
                    .put("authorization_endpoint", authorizationEndpoint)
                    .put("token_endpoint", tokenEndpoint)
                    .toString();
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    static SyncServerConfig fromJson(String json) {
        try {
            JSONObject o = new JSONObject(json);
            return new SyncServerConfig(o.getString("server_url"), o.getString("issuer"),
                    o.getString("client_id"), o.optString("resource", ""), o.optString("scope", ""),
                    o.getString("authorization_endpoint"), o.getString("token_endpoint"));
        } catch (JSONException e) {
            return null;
        }
    }
}
