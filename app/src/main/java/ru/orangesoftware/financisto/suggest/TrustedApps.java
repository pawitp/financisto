package ru.orangesoftware.financisto.suggest;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The apps the user allowed to suggest changes, each remembered by package name and the SHA-256
 * of its signing certificates, so that another app installed under the same name is not trusted.
 */
public final class TrustedApps {

    private static final String PREFS = "suggestions";
    private static final String KEY = "trusted_apps";
    /** Between the package name and the certificates in a stored entry. */
    private static final char SEPARATOR = ' ';

    private TrustedApps() {
    }

    /**
     * The app's signing certificates as sorted SHA-256 hex digests joined with commas, or null
     * if the app is not installed or has none.
     */
    public static String certificates(Context context, String packageName) {
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES);
            SigningInfo signing = info.signingInfo;
            if (signing == null) {
                return null;
            }
            Signature[] signatures = signing.getApkContentsSigners();
            if (signatures == null || signatures.length == 0) {
                return null;
            }
            List<String> digests = new ArrayList<>();
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            for (Signature s : signatures) {
                digests.add(hex(sha256.digest(s.toByteArray())));
            }
            Collections.sort(digests);
            return String.join(",", digests);
        } catch (PackageManager.NameNotFoundException | NoSuchAlgorithmException e) {
            return null;
        }
    }

    public static boolean isTrusted(Context context, String packageName, String certificates) {
        return certificates != null && entries(context).contains(entry(packageName, certificates));
    }

    public static void trust(Context context, String packageName, String certificates) {
        Set<String> entries = new HashSet<>();
        for (String e : entries(context)) {
            if (!packageOf(e).equals(packageName)) {
                entries.add(e);
            }
        }
        entries.add(entry(packageName, certificates));
        prefs(context).edit().putStringSet(KEY, entries).apply();
    }

    public static void remove(Context context, String packageName) {
        Set<String> entries = new HashSet<>();
        for (String e : entries(context)) {
            if (!packageOf(e).equals(packageName)) {
                entries.add(e);
            }
        }
        prefs(context).edit().putStringSet(KEY, entries).apply();
    }

    /** The allowed apps' package names, sorted. */
    public static List<String> packages(Context context) {
        List<String> packages = new ArrayList<>();
        for (String e : entries(context)) {
            packages.add(packageOf(e));
        }
        Collections.sort(packages);
        return packages;
    }

    /** The app's name as the launcher shows it, or its package name if it is not installed. */
    public static String label(Context context, String packageName) {
        PackageManager pm = context.getPackageManager();
        try {
            ApplicationInfo info = pm.getApplicationInfo(packageName, 0);
            return pm.getApplicationLabel(info).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return packageName;
        }
    }

    /**
     * A certificate digest for reading: the first 16 bytes in groups of four hex digits, separated
     * by spaces so that a line breaks between groups.
     */
    public static String fingerprint(String certificates) {
        String first = certificates.split(",")[0];
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(first.length(), 32); i += 4) {
            if (i > 0) {
                sb.append(' ');
            }
            sb.append(first, i, Math.min(i + 4, first.length()));
        }
        return sb.append(first.length() > 32 ? " …" : "").toString().toUpperCase(java.util.Locale.ROOT);
    }

    private static Set<String> entries(Context context) {
        return new HashSet<>(prefs(context).getStringSet(KEY, Collections.emptySet()));
    }

    private static String entry(String packageName, String certificates) {
        return packageName + SEPARATOR + certificates;
    }

    private static String packageOf(String entry) {
        int i = entry.indexOf(SEPARATOR);
        return i < 0 ? entry : entry.substring(0, i);
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static String hex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(Character.forDigit((b >> 4) & 0xf, 16)).append(Character.forDigit(b & 0xf, 16));
        }
        return sb.toString();
    }
}
