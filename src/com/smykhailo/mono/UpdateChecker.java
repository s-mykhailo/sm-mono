package com.smykhailo.mono;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * No Gradle/Material/OkHttp here (see build.sh - plain SDK tools, no dependencies), so this
 * uses HttpURLConnection + org.json instead, and a plain callback instead of a suspend fun.
 */
public final class UpdateChecker {

    public static final class AvailableUpdate {
        public final String version;
        public final String url;

        public AvailableUpdate(String version, String url) {
            this.version = version;
            this.url = url;
        }
    }

    public interface Callback {
        void onResult(AvailableUpdate update);
    }

    private static final String LATEST_RELEASE_URL =
            "https://api.github.com/repos/s-mykhailo/sm-mono/releases/latest";
    private static final String TAG_PREFIX = "v";

    private UpdateChecker() {}

    /** Calls back on the main thread with the newer release, or null on any error / when up to date.
     *  Never throws - a failed version check must stay invisible to the user. */
    public static void checkForUpdate(String currentVersion, Callback callback) {
        new Thread(() -> {
            AvailableUpdate result = fetch(currentVersion);
            new Handler(Looper.getMainLooper()).post(() -> callback.onResult(result));
        }).start();
    }

    private static AvailableUpdate fetch(String currentVersion) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(LATEST_RELEASE_URL).openConnection();
            conn.setRequestProperty("Accept", "application/vnd.github+json");
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(10000);
            if (conn.getResponseCode() != 200) return null;

            StringBuilder sb = new StringBuilder();
            try (BufferedReader r = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) sb.append(line);
            }

            JSONObject json = new JSONObject(sb.toString());
            String tag = json.optString("tag_name", "");
            String htmlUrl = json.optString("html_url", "");
            if (!tag.startsWith(TAG_PREFIX) || htmlUrl.isEmpty()) return null;

            String latestVersion = tag.substring(TAG_PREFIX.length());
            if (isNewer(latestVersion, currentVersion)) {
                return new AvailableUpdate(latestVersion, htmlUrl);
            }
            return null;
        } catch (Exception e) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static boolean isNewer(String latest, String current) {
        String[] l = latest.split("\\.");
        String[] c = current.split("\\.");
        int n = Math.max(l.length, c.length);
        for (int i = 0; i < n; i++) {
            int lv = part(l, i);
            int cv = part(c, i);
            if (lv != cv) return lv > cv;
        }
        return false;
    }

    private static int part(String[] parts, int i) {
        if (i >= parts.length) return 0;
        try {
            return Integer.parseInt(parts[i]);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
