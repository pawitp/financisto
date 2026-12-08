package ru.orangesoftware.financisto.sync;

import android.content.Context;
import android.net.Uri;
import android.util.Base64;

import org.json.JSONObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * OAuth 2.0 for a native app (RFC 8252): authorization code with PKCE (S256) in the user's
 * browser, as a public client with no secret. The redirect is a private-use URI scheme made from
 * the application id, so no host name is built into the app. A long-lived refresh token, sealed
 * with a Keystore key, lets the sync job get fresh access tokens in the background.
 */
public final class SyncAuth {

    static final String REDIRECT_PATH = "/oauth2redirect";

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Object LOCK = new Object();

    private static String accessToken;
    private static long accessTokenExpiry;

    private SyncAuth() {
    }

    public static String redirectUri(Context context) {
        return context.getPackageName() + ":" + REDIRECT_PATH;
    }

    /** Thrown when the user has to sign in again: the refresh token was refused or is gone. */
    static final class SignInRequiredException extends IOException {
        SignInRequiredException(String message) {
            super(message);
        }
    }

    /**
     * Looks up the server's settings and returns the address to open in the browser. Blocks:
     * call it off the main thread.
     */
    public static Uri beginSignIn(Context context, String serverInput) throws IOException {
        return beginSignIn(context, SyncHttp.get(), serverInput);
    }

    static Uri beginSignIn(Context context, SyncHttp http, String serverInput) throws IOException {
        SyncServerConfig config = SyncServerConfig.discover(http, serverInput);
        String state = randomToken(32);
        String verifier = randomToken(48);
        SyncSettings.setPendingSignIn(context, state, verifier, config);
        Uri.Builder uri = Uri.parse(config.authorizationEndpoint).buildUpon()
                .appendQueryParameter("response_type", "code")
                .appendQueryParameter("client_id", config.clientId)
                .appendQueryParameter("redirect_uri", redirectUri(context))
                .appendQueryParameter("state", state)
                .appendQueryParameter("code_challenge", codeChallenge(verifier))
                .appendQueryParameter("code_challenge_method", "S256");
        if (!config.scope.isEmpty()) {
            uri.appendQueryParameter("scope", config.scope);
        }
        if (!config.resource.isEmpty()) {
            uri.appendQueryParameter("resource", config.resource);
        }
        return uri.build();
    }

    /**
     * Handles the browser's redirect back to the app: checks it belongs to the sign-in this app
     * started, then trades the code for tokens. Blocks: call it off the main thread.
     */
    public static void completeSignIn(Context context, Uri redirect) throws IOException {
        completeSignIn(context, SyncHttp.get(), redirect);
    }

    static void completeSignIn(Context context, SyncHttp http, Uri redirect) throws IOException {
        String expectedState = SyncSettings.getPendingState(context);
        String verifier = SyncSettings.getPendingVerifier(context);
        SyncServerConfig config = SyncSettings.getPendingConfig(context);
        if (expectedState == null || verifier == null || config == null) {
            throw new IOException("No sign-in is in progress");
        }
        String state = redirect.getQueryParameter("state");
        if (!expectedState.equals(state)) {
            throw new IOException("The sign-in answer does not match the request");
        }
        SyncSettings.clearPendingSignIn(context);
        String error = redirect.getQueryParameter("error");
        if (error != null) {
            String description = redirect.getQueryParameter("error_description");
            throw new IOException(description != null ? error + ": " + description : error);
        }
        // RFC 9207: when the server names itself, it must be the issuer we sent the user to.
        String iss = redirect.getQueryParameter("iss");
        if (iss != null && !iss.equals(config.issuer)) {
            throw new IOException("The sign-in answer came from another issuer");
        }
        String code = redirect.getQueryParameter("code");
        if (code == null || code.isEmpty()) {
            throw new IOException("The sign-in answer has no code");
        }
        Map<String, String> form = new LinkedHashMap<>();
        form.put("grant_type", "authorization_code");
        form.put("code", code);
        form.put("redirect_uri", redirectUri(context));
        form.put("client_id", config.clientId);
        form.put("code_verifier", verifier);
        form.put("resource", config.resource);
        JSONObject tokens = http.postForm(config.tokenEndpoint, form);
        String refresh = tokens.optString("refresh_token", "");
        if (refresh.isEmpty()) {
            throw new IOException("The server gave no refresh token (scope " + config.scope + ")");
        }
        synchronized (LOCK) {
            SyncSettings.signedIn(context, config, seal(refresh));
            remember(tokens);
        }
    }

    /** A valid access token, refreshed if it is about to expire. */
    static String accessToken(Context context, SyncHttp http) throws IOException {
        synchronized (LOCK) {
            if (accessToken != null && System.currentTimeMillis() < accessTokenExpiry) {
                return accessToken;
            }
            return refresh(context, http);
        }
    }

    /** Forgets the access token, after the server refused it. */
    static void invalidateAccessToken() {
        synchronized (LOCK) {
            accessToken = null;
            accessTokenExpiry = 0;
        }
    }

    private static String refresh(Context context, SyncHttp http) throws IOException {
        SyncServerConfig config = SyncSettings.getConfig(context);
        String sealed = SyncSettings.getEncryptedRefreshToken(context);
        if (config == null || sealed == null) {
            throw new SignInRequiredException("Not signed in");
        }
        String refreshToken;
        try {
            refreshToken = SecretBox.get().decrypt(sealed);
        } catch (GeneralSecurityException e) {
            throw new SignInRequiredException("The saved sign-in can no longer be read");
        }
        Map<String, String> form = new LinkedHashMap<>();
        form.put("grant_type", "refresh_token");
        form.put("refresh_token", refreshToken);
        form.put("client_id", config.clientId);
        form.put("resource", config.resource);
        JSONObject tokens;
        try {
            tokens = http.postForm(config.tokenEndpoint, form);
        } catch (SyncHttp.HttpStatusException e) {
            String error = e.oauthError();
            if ("invalid_grant".equals(error) || "invalid_client".equals(error) || "unauthorized_client".equals(error)) {
                throw new SignInRequiredException("The sign-in has expired or was revoked (" + error + ").");
            }
            throw e;
        }
        // Refresh tokens may rotate: keep the new one before using the access token.
        String rotated = tokens.optString("refresh_token", "");
        if (!rotated.isEmpty() && !rotated.equals(refreshToken)) {
            SyncSettings.setEncryptedRefreshToken(context, seal(rotated));
        }
        return remember(tokens);
    }

    private static String remember(JSONObject tokens) throws IOException {
        String token = tokens.optString("access_token", "");
        if (token.isEmpty()) {
            throw new IOException("The server gave no access token");
        }
        long expiresIn = tokens.optLong("expires_in", 300);
        accessToken = token;
        // Renew a minute early so a token never expires mid-upload.
        accessTokenExpiry = System.currentTimeMillis() + Math.max(0, expiresIn - 60) * 1000L;
        return token;
    }

    private static String seal(String token) throws IOException {
        try {
            return SecretBox.get().encrypt(token);
        } catch (GeneralSecurityException e) {
            throw new IOException("Could not protect the sign-in token", e);
        }
    }

    /** Forgets the sign-in on this device. */
    static void forget() {
        synchronized (LOCK) {
            accessToken = null;
            accessTokenExpiry = 0;
            SecretBox.get().destroy();
        }
    }

    static String randomToken(int bytes) {
        byte[] b = new byte[bytes];
        RANDOM.nextBytes(b);
        return Base64.encodeToString(b, Base64.URL_SAFE | Base64.NO_PADDING | Base64.NO_WRAP);
    }

    static String codeChallenge(String verifier) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
            return Base64.encodeToString(hash, Base64.URL_SAFE | Base64.NO_PADDING | Base64.NO_WRAP);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
