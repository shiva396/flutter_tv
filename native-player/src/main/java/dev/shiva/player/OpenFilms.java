package dev.shiva.player;

import android.net.Uri;
import org.json.*;
import java.net.*;
import java.io.*;
import java.util.*;

final class OpenFilms {
    private static final String API = "https://video.blender.org/api/v1/";
    final String name, id, details;
    String poster, checkedFile;
    Browse.Entry entry;
    String runtime="", artworkId="";
    final List<String> tags=new ArrayList<>();

    static String duration(int minutes) {
        if(minutes<=0)return "";
        return minutes<60?minutes+"m":minutes/60+"h "+minutes%60+"m";
    }

    void metadata(JSONObject data) {
        runtime=data.optString("duration",data.optString("runtime",""));
        if(runtime.matches("[0-9]{1,4} min"))runtime=duration(Integer.parseInt(runtime.split(" ")[0]));
        JSONArray genres=data.optJSONArray("genres");
        if(genres!=null)for(int i=0;i<Math.min(3,genres.length());i++)tags.add("#"+genres.optString(i));
    }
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

    static JSONObject fetch(String path) throws Exception {
        try { return once(path); }
        catch (SocketTimeoutException | ConnectException | EOFException transientFailure) {
            if (Thread.currentThread().isInterrupted()) throw transientFailure;
            return once(path);
        }
    }

    private static JSONObject once(String path) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(path.startsWith("https://") ? path : API + path).openConnection();
        c.setConnectTimeout(9000);
        c.setReadTimeout(12000);
        c.setInstanceFollowRedirects(false);
        c.setRequestProperty("Accept", "application/json");
        try {
            if (c.getResponseCode()==502 || c.getResponseCode()==503 || c.getResponseCode()==504)
                throw new ConnectException("Temporary catalog outage");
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

    // Cache only the small search results; stream links and probes stay live.
    private static final android.util.LruCache<String,List<OpenFilms>> searches = new android.util.LruCache<>(5);
    private static long refreshed;
    static List<OpenFilms> search(String query, int page) throws Exception {
        return search(query,page,"");
    }

    static List<OpenFilms> search(String query, int page, String year) throws Exception {
        return search(query,page,year,"");
    }

    static List<OpenFilms> search(String query,int page,String year,String episode) throws Exception {
        String filter = "";
        if (!episode.isEmpty()) {
            int n = Integer.parseInt(episode.substring(1,episode.indexOf('E')));
            filter = String.format(Locale.ROOT,
                " AND (title:(S%02d OR \"S %02d\" OR \"S %d\" OR \"Season %d\" OR \"Season %02d\" OR S%02dE01 OR Netflix%s) OR subject:Netflix)",
                n,n,n,n,n,n,year.isEmpty() ? "" : " OR "+year);
            year = "";
        }
        String terms = query.replaceAll("[^\\p{L}\\p{N} ]", " ").trim();
        if (terms.isEmpty()) return Collections.emptyList();
        long now = android.os.SystemClock.elapsedRealtime();
        if (now-refreshed>120000) { searches.evictAll(); refreshed=now; }
        String cacheKey = terms.toLowerCase(Locale.ROOT)+"#"+page+filter;
        List<OpenFilms> cached = searches.get(cacheKey);
        if (cached!=null) return ranked(cached,query,year);
        String q = "mediatype:movies AND title:(\"" + terms
                + "\")" + filter + " AND (format:\"Matroska\" OR format:\"h.264\" OR format:MPEG4) AND item_size:[150000000 TO 60000000000]";
        JSONObject data = fetch("https://archive.org/advancedsearch.php?output=json&sort%5B%5D=downloads%20desc&rows=" + (episode.isEmpty()?24:100) + "&page=" +
                page + "&fl%5B%5D=identifier,title,year&q=" + Uri.encode(q))
                .getJSONObject("response");
        JSONArray docs = data.getJSONArray("docs");
        List<OpenFilms> results = new ArrayList<>();
        for (int i = 0; i < docs.length(); i++) {
            JSONObject row = docs.getJSONObject(i);
            String key = row.optString("identifier");
            if (!key.matches("[A-Za-z0-9_.-]{1,160}") || key.contains("..")) continue;

            results.add(new OpenFilms("ia-" + key,row.optString("title",key),
                "Internet Archive   ·   " + row.optString("year","Video") + "   ·   Check available versions",key,null));
        }
        if (!results.isEmpty()) searches.put(cacheKey,results);
        return ranked(results,query,year);
    }

    private static List<OpenFilms> ranked(List<OpenFilms> source,String query,String year) {
        List<OpenFilms> results = new ArrayList<>(source);
        results.removeIf(item -> CatalogMatch.rank(query,item.name,year)<0);
        results.sort(Comparator.comparingInt((OpenFilms f) -> CatalogMatch.rank(query,f.name,year)).reversed());
        return results;
    }

    static final class Edition {
        final Uri url;
        final String label, episode, filename;
        final int seconds, height;
        final long bytes;
        Edition(String id, String name, JSONObject file) {
            filename = name;
            url = Uri.parse("https://archive.org/download/" + id + "/" + Uri.encode(name,"/"));
            bytes = file.optLong("size",0);
            seconds = file.optInt("length",0);
            height = file.optInt("height",0);
            episode = CatalogMatch.episode(name);
            label = (episode.isEmpty() ? "" : episode + "   ·   ") + (height > 0 ? height + "p" : "Video") + "   ·   " +
                name.substring(name.length()-3).toUpperCase(Locale.ROOT) +
                (seconds > 0 ? "   ·   " + seconds/60 + " min" : "") +
                "   ·   " + file.optLong("size",0)/1048576 + " MiB";
        }
    }

    static boolean reachable(Edition media) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection)new URL(media.url.toString()).openConnection();
            c.setRequestProperty("Range","bytes=0-63");
            c.setConnectTimeout(6500);
            c.setReadTimeout(6500);
            if (c.getResponseCode()!=206 || !"https".equals(c.getURL().getProtocol())) return false;
            byte[] header = new byte[8];
            try (DataInputStream input = new DataInputStream(c.getInputStream())) {
                input.readFully(header);
                return CatalogMatch.mediaHeader(header);
            }
        } catch (IOException e) { return false; }
        finally { if (c != null) c.disconnect(); }
    }

    List<Edition> editions() throws Exception {
        JSONObject doc = fetch("https://archive.org/metadata/" + archiveId);
        if (doc.getJSONObject("metadata").optBoolean("access-restricted-item"))
            throw new IOException("Restricted item");
        JSONArray files = doc.getJSONArray("files");
        List<Edition> versions = new ArrayList<>();
        for (int i = 0; i < files.length(); i++) {
            JSONObject file = files.getJSONObject(i);
            String name = file.optString("name");
            if (!CatalogMatch.mediaPath(name) || file.optBoolean("private")
                || file.optInt("width") > 1920 || file.optInt("height") > 1080) continue;
            versions.add(new Edition(archiveId,name,file));
        }
        versions.sort(Comparator.comparingInt((Edition v) -> v.seconds/60)
                .thenComparingInt(v -> v.height).reversed());
        if (versions.isEmpty()) throw new IOException("No supported video");
        return versions;
    }

    static Uri readStream(File file) throws IOException {
        // Single HTTPS link, read only after the user selects the card.
        try (InputStream input = new FileInputStream(file)) {
            byte[] data = new byte[4097];
            int size = 0, count;
            while (size < data.length && (count = input.read(data,size,data.length-size)) > 0)
                size += count;
            if (size == data.length) throw new IOException("Playlist too long");
            String link = new String(data,0,size,java.nio.charset.StandardCharsets.UTF_8).trim();
            URI url = URI.create(link);
            if (!"https".equals(url.getScheme()) || url.getHost()==null || url.getUserInfo()!=null)
                throw new IOException("Expected an HTTPS stream");
            return Uri.parse(link);
        }
    }

    Uri resolve() throws Exception {
        if (direct != null) return Uri.parse(direct);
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
            int distance = Math.abs(height - 720);
            if (distance < score) { best = url; score = distance; }
        }
        if (best == null) throw new IOException("No supported stream");
        return best;
    }
}
