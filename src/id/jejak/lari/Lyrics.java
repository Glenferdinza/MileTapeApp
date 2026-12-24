package id.jejak.lari;

import android.content.Context;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.regex.*;
import org.json.*;

/** Pengambil dan pengurai lirik dari LRCLIB (lrclib.net) dengan cache lokal offline. */
final class Lyrics {
    static final class Line {
        final long timeMs; // -1 jika lirik polos tanpa stempel waktu
        final String text;
        Line(long timeMs, String text) { this.timeMs = timeMs; this.text = text; }
    }

    static final class Result {
        final List<Line> lines = new ArrayList<>();
        final boolean synced;
        Result(boolean synced) { this.synced = synced; }
    }

    private static final Pattern LRC_LINE = Pattern.compile("^\\[(\\d{1,3}):(\\d{2})(?:\\.(\\d{1,3}))?](.*)$");
    private static final String UA = "JejakLari/1.3 (https://github.com/tranxuanthang/lrclib)";

    static Result fetch(Context c, String title, String artist, int durationSec, boolean forceRefresh) throws IOException, JSONException {
        File cache = cacheFile(c, title, artist);
        if (!forceRefresh && cache.exists()) {
            try {
                JSONObject cached = new JSONObject(readFile(cache));
                Result r = parseObj(cached);
                if (r != null) return r;
            } catch (Exception ignored) { }
        }

        JSONObject obj = null;
        String t = title == null ? "" : title.trim();
        String a = artist == null || artist.equals("Artis tidak diketahui") ? "" : artist.trim();

        if (!t.isEmpty() && !a.isEmpty()) {
            StringBuilder u = new StringBuilder("https://lrclib.net/api/get?track_name=").append(enc(t))
                    .append("&artist_name=").append(enc(a));
            if (durationSec > 0) u.append("&duration=").append(durationSec);
            try {
                obj = new JSONObject(get(u.toString()));
            } catch (IOException ignored) { }
        }

        if (obj == null || !hasLyrics(obj)) {
            String q = (t + " " + a).trim();
            if (!q.isEmpty()) {
                JSONArray arr = new JSONArray(get("https://lrclib.net/api/search?q=" + enc(q)));
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject cand = arr.optJSONObject(i);
                    if (cand != null && hasLyrics(cand)) { obj = cand; break; }
                }
            }
        }

        if (obj == null || !hasLyrics(obj)) return null;
        writeFile(cache, obj.toString());
        return parseObj(obj);
    }

    /** LRCLIB dulu karena ada stempel waktunya, lalu lirik polos dari YouTube Music. */
    static Result fetch(Context c, MusicService.Song s, boolean force) throws IOException, JSONException {
        IOException bad = null; Result r = null;
        try { r = fetch(c, s.title, s.artist, (int) (s.dur / 1000), force); } catch (IOException e) { bad = e; }
        if (r != null || s.vid == null) { if (bad != null) throw bad; return r; }
        String t = YtMusic.lyrics(c, s.vid).trim();
        if (t.isEmpty()) { if (bad != null) throw bad; return null; }
        JSONObject o = new JSONObject().put("plainLyrics", t);
        writeFile(cacheFile(c, s.title, s.artist), o.toString());
        return parseObj(o);
    }

    private static boolean hasLyrics(JSONObject o) {
        return !nonEmpty(o.optString("syncedLyrics", "")).isEmpty() || !nonEmpty(o.optString("plainLyrics", "")).isEmpty();
    }

    private static String nonEmpty(String s) {
        if (s == null || "null".equals(s)) return "";
        return s.trim();
    }

    private static Result parseObj(JSONObject o) {
        String synced = nonEmpty(o.optString("syncedLyrics", ""));
        if (!synced.isEmpty()) {
            Result r = new Result(true);
            for (String raw : synced.split("\\r?\\n")) {
                Matcher m = LRC_LINE.matcher(raw.trim());
                if (!m.matches()) continue;
                long min = Long.parseLong(m.group(1));
                long sec = Long.parseLong(m.group(2));
                String frac = m.group(3);
                long ms = 0;
                if (frac != null) {
                    if (frac.length() == 1) ms = Long.parseLong(frac) * 100;
                    else if (frac.length() == 2) ms = Long.parseLong(frac) * 10;
                    else ms = Long.parseLong(frac.substring(0, 3));
                }
                String txt = m.group(4).trim();
                if (!txt.isEmpty()) r.lines.add(new Line((min * 60 + sec) * 1000 + ms, txt));
            }
            if (!r.lines.isEmpty()) return r;
        }
        String plain = nonEmpty(o.optString("plainLyrics", ""));
        if (!plain.isEmpty()) {
            Result r = new Result(false);
            for (String raw : plain.split("\\r?\\n")) {
                r.lines.add(new Line(-1, raw.trim()));
            }
            return r;
        }
        return null;
    }

    static int activeIndex(List<Line> lines, long posMs) {
        int idx = -1;
        for (int i = 0; i < lines.size(); i++) {
            long t = lines.get(i).timeMs;
            if (t >= 0 && t <= posMs) idx = i;
            else if (t > posMs) break;
        }
        return idx;
    }

    private static File cacheFile(Context c, String title, String artist) {
        File dir = new File(c.getFilesDir(), "lyrics");
        if (!dir.exists()) dir.mkdirs();
        String key = (title == null ? "" : title.toLowerCase(Locale.US)) + "|" + (artist == null ? "" : artist.toLowerCase(Locale.US));
        return new File(dir, sha1(key) + ".json");
    }

    private static String sha1(String s) {
        try {
            byte[] b = MessageDigest.getInstance("SHA-1").digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte x : b) sb.append(String.format(Locale.US, "%02x", x));
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(s.hashCode());
        }
    }

    private static String get(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(12000);
        c.setReadTimeout(20000);
        c.setRequestProperty("User-Agent", UA);
        try {
            int code = c.getResponseCode();
            if (code < 200 || code >= 300) throw new IOException("HTTP " + code);
            try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = r.readLine()) != null) sb.append(line);
                return sb.toString();
            }
        } finally {
            c.disconnect();
        }
    }

    private static String readFile(File f) throws IOException {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null) sb.append(line);
            return sb.toString();
        }
    }

    private static void writeFile(File f, String content) throws IOException {
        try (OutputStream out = new FileOutputStream(f)) {
            out.write(content.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static String enc(String s) {
        try { return URLEncoder.encode(s, "UTF-8"); } catch (UnsupportedEncodingException e) { return s; }
    }
}
