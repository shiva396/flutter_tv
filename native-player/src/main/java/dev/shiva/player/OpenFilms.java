package dev.shiva.player;

import android.net.Uri;
import org.json.*;
import java.net.*;
import java.io.*;
import java.util.*;

final class OpenFilms {
    private static final String API = "https://video.blender.org/api/v1/";
    final String name, id, details;
    String poster;
    private final String direct, archiveId;

    OpenFilms(String id, String name, String info, String archiveId, String file) {
        this.id = id;
        this.name = name;
        details = info;
        this.archiveId = archiveId;
        direct = file;
        poster = archiveId == null ? null : "https://archive.org/services/img/" + archiveId;
    }

    static OpenFilms classic(String key, String name, String info, String item, String file) {
        return new OpenFilms(key, name, info, item, "https://archive.org/download/" + item + "/" + file);
    }

    OpenFilms(JSONObject item) throws JSONException {
        archiveId = direct = null;
        String path = item.optString("thumbnailPath");
        poster = path.startsWith("/lazy-static/") ? "https://video.blender.org" + path : null;
        id = UUID.fromString(item.getString("uuid")).toString();
        name = item.getString("name").split(" - Blender Open Movie")[0];
        details = "Added " + item.getString("publishedAt").split("T")[0] + "   ·   "
                + Math.round(item.getInt("duration") / 60f) + " min   ·   "
                + (item.getJSONObject("licence").getInt("id") == 1 ? "CC BY" : "CC BY-SA");
    }

    private static JSONObject fetch(String path) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(path.startsWith("https://archive.org/") ? path : API + path).openConnection();
        c.setConnectTimeout(9000);
        c.setReadTimeout(12000);
        c.setInstanceFollowRedirects(false);
        c.setRequestProperty("Accept", "application/json");
        try {
            if (c.getResponseCode() != 200) throw new IOException("Catalog unavailable");
            try (Reader in = new InputStreamReader(c.getInputStream(), "UTF-8")) {
                StringBuilder json = new StringBuilder();
                char[] buffer = new char[4096];
                for (int n; (n = in.read(buffer)) != -1;) {
                    if (json.length() + n > 524288) throw new IOException("Catalog too large");
                    json.append(buffer, 0, n);
                }
                return new JSONObject(json.toString());
            }
        } finally { c.disconnect(); }
    }

    static List<OpenFilms> list() throws Exception {
        JSONArray items = fetch("video-channels/blender_open_movies/videos?count=40&sort=-publishedAt")
                .getJSONArray("data");
        List<OpenFilms> films = new ArrayList<>();
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.getJSONObject(i);
            if (!eligible(item)) continue;
            try { films.add(new OpenFilms(item)); }
            catch (JSONException | IllegalArgumentException ignored) { /* Skip incomplete entries. */ }
        }
        if (films.isEmpty()) throw new IOException("No films");
        return films;
    }

    private static boolean eligible(JSONObject item) {
        JSONObject licence = item.optJSONObject("licence");
        int code = licence == null ? 0 : licence.optInt("id");
        String title = item.optString("name").toLowerCase(Locale.ROOT);
        return (code == 1 || code == 2) && !item.optBoolean("nsfw") && !item.optBoolean("isLive")
                && item.optInt("duration") > 90 && !title.contains("trailer")
                && !title.contains("teaser") && !title.contains("making of");
    }

    static List<OpenFilms> search(String query, int page) throws Exception {
        String terms = query.replaceAll("[^\\p{L}\\p{N} ]", " ").trim();
        if (terms.isEmpty()) return Collections.emptyList();
        String q = "collection:feature_films AND mediatype:movies AND title:(\"" + terms
                + "\") AND licenseurl:[* TO *] AND format:(h.264 OR MPEG4)";
        JSONObject data = fetch("https://archive.org/advancedsearch.php?output=json&rows=24&page=" +
                page + "&fl%5B%5D=identifier,title,year,licenseurl&q=" + Uri.encode(q))
                .getJSONObject("response");
        JSONArray docs = data.getJSONArray("docs");
        List<OpenFilms> results = new ArrayList<>();
        for (int i = 0; i < docs.length(); i++) {
            JSONObject row = docs.getJSONObject(i);
            String key = row.optString("identifier");
            String license = row.optString("licenseurl");
            if (!key.matches("[A-Za-z0-9_.-]{1,160}") || key.contains("..") ||
                !license.matches("https?://creativecommons[.]org/(publicdomain/.*|licenses/(publicdomain|by|by-sa)/.*)")) continue;
            results.add(new OpenFilms("ia-" + key, row.optString("title", key),
                    "Internet Archive   ·   " + row.optString("year", "Feature") +
                    "   ·   " + (license.contains("publicdomain") ? "Public domain mark" : "Creative Commons"),
                    key, null));
        }
        return results;
    }

    Uri resolve() throws Exception {
        if (direct != null) return Uri.parse(direct);
        if (archiveId != null) {
            JSONObject doc = fetch("https://archive.org/metadata/" + archiveId);
            JSONArray files = doc.getJSONArray("files");
            String choice = null;
            double longest = -1;
            for (int i = 0; i < files.length(); i++) {
                JSONObject file = files.getJSONObject(i);
                String name = file.optString("name");
                if (!name.endsWith(".mp4") || name.contains("/") || file.optBoolean("private")
                    || file.optInt("width") > 1920 || file.optInt("height") > 1080) continue;
                double score = file.optDouble("length", 0) + (name.endsWith("_512kb.mp4") ? 3 : 0);
                if (score > longest) { longest = score; choice = name; }
            }
            if (choice == null) throw new IOException("No supported MP4");
            return Uri.parse("https://archive.org/download/" + archiveId + "/" + Uri.encode(choice));
        }
        JSONObject detail = fetch("videos/" + id);
        if (!eligible(detail) || !id.equals(detail.getString("uuid")))
            throw new IOException("Film changed");
        JSONArray files = detail.getJSONArray("files");
        int score = Integer.MAX_VALUE;
        Uri best = null;
        for (int i = 0; i < files.length(); i++) {
            JSONObject file = files.getJSONObject(i);
            int height = file.getJSONObject("resolution").getInt("id");
            Uri url = Uri.parse(file.optString("fileUrl"));
            if (height < 144 || height > 1080 || file.optInt("width") > 1920 || !file.optBoolean("hasAudio", true)
                    || !"https".equals(url.getScheme()) || !"video.blender.org".equals(url.getHost())
                    || url.getPath() == null || !url.getPath().endsWith(".mp4")) continue;
            int distance = Math.abs(height - 480);
            if (distance < score) { best = url; score = distance; }
        }
        if (best == null) throw new IOException("No supported stream");
        return best;
    }
}
