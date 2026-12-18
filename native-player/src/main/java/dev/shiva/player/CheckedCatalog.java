package dev.shiva.player;

import android.content.SharedPreferences;
import android.os.Environment;
import android.media.MediaPlayer;
import android.media.MediaPlayer.TrackInfo;
import java.io.*;
import java.util.*;
import org.json.*;

/** Only public Archive file identities are cached. Never store arbitrary playback URLs. */
final class CheckedCatalog {
    static final int PAGE = 12;
    private static final String PREFIX = "played.";
    private final SharedPreferences prefs;
    private final File directory;

    CheckedCatalog(PlayerActivity host) {
        prefs = host.getSharedPreferences("checked",0);
        directory = host.getExternalFilesDir(Environment.DIRECTORY_MOVIES);
    }

    private static String terms(JSONArray codes) {
        if (codes == null || codes.length()==0) return "—";
        Set<String> names = new LinkedHashSet<>();
        for (int i=0;i<codes.length();i++) {
            String code = codes.optString(i,"und");
            String language=PlayerActivity.languageName(code);
            names.add("und".equals(code) ? "Unknown" : language.isEmpty() ? code : language);
        }
        return String.join(", ", names);
    }

    // Called after the clock advances on a playing surface, never on prepare alone.
    void record(String id,String title,String file,MediaPlayer player) {
        if (id==null || !id.startsWith("ia-") || file==null) return;
        try {
            JSONArray audio = new JSONArray(), subs = new JSONArray();
            for (TrackInfo track : player.getTrackInfo()) {
                switch (track.getTrackType()) {
                    case TrackInfo.MEDIA_TRACK_TYPE_AUDIO: audio.put(track.getLanguage()); break;
                    case TrackInfo.MEDIA_TRACK_TYPE_SUBTITLE:
                    case TrackInfo.MEDIA_TRACK_TYPE_TIMEDTEXT: subs.put(track.getLanguage()); break;
                    default: break;
                }
            }
            if (audio.length()==0 || player.getVideoWidth()<=0 || player.getVideoHeight()<=0) return;
            String[] parts = id.substring(3).split(":",2);
            JSONObject data = new JSONObject().put("key",parts[0]).put("title",title)
                .put("file",file).put("episode",parts.length==2 ? parts[1] : "")
                .put("seconds",player.getDuration()/1000)
                .put("resolution",player.getVideoWidth()+"x"+player.getVideoHeight())
                .put("audio",audio).put("subs",subs).put("at",System.currentTimeMillis()/1000);
            prefs.edit().putString(PREFIX+id,data.toString()).remove("failed."+id+"#"+file).apply();
        } catch (JSONException | RuntimeException ignored) { /* Track metadata is optional. */ }
    }

    boolean rejected(String id,String file,long at) {
        return prefs.getLong("failed."+id+"#"+file,0)>=at;
    }

    void failed(String id,String file) {
        if (file==null) return;
        prefs.edit().remove(PREFIX+id).putLong("failed."+id+"#"+file,System.currentTimeMillis()/1000).apply();
    }

    // Keep aggregate counts and only materialize cards for the visible page.
    static final class Page {
        final List<OpenFilms> cards=new ArrayList<>();
        final Map<String,Map<Integer,Integer>> shows=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        int total, movies;
    }

    Page page(String query,String group,int season,int offset,CatalogMatch.Evidence evidence) {
        Page matches = new Page();
        Set<String> seen = new HashSet<>();
        long now = System.currentTimeMillis()/1000;
        Map<String,?> all=prefs.getAll();
        List<String> keys=new ArrayList<>(all.keySet());
        Collections.sort(keys);
        for (String key : keys) {
            if (evidence.includes(true) && key.startsWith(PREFIX))
                add(String.valueOf(all.get(key)),true,query,now,seen,matches,offset,group,season);
            if (Thread.currentThread().isInterrupted()) return matches;
        }
        if (!evidence.includes(false) || directory==null) return matches;
        File index = new File(directory,"checked.jsonl");
        if (index.length()>4194304) return matches;
        try (BufferedReader input = new BufferedReader(new InputStreamReader(new FileInputStream(index),"UTF-8"))) {
            String line;
            while (!Thread.currentThread().isInterrupted() && (line=input.readLine())!=null)
                add(line,false,query,now,seen,matches,offset,group,season);
        } catch (IOException ignored) { /* Offline TV history works without the optional index. */ }
        return matches;
    }

    private void add(String line,boolean nativePlay,String query,long now,Set<String> seen,
                     Page matches,int offset,String group,int season) {
        try {
            JSONObject row = new JSONObject(line);
            long at = row.getLong("at");
            JSONArray audio=row.optJSONArray("audio");
            if (audio==null || audio.length()==0) return;
            String key=row.getString("key"), file=row.getString("file"), ep=row.optString("episode","");
            String title=row.getString("title");
            if (!title.toUpperCase(Locale.ROOT).contains(query.toUpperCase(Locale.ROOT)) ||
                !CatalogMatch.checkedFile(key,file,ep)) return;
            String id="ia-"+key+(ep.isEmpty() ? "" : ":"+ep);
            long failedAt=prefs.getLong("failed."+id+"#"+file,0);
            if (!CatalogMatch.recentCheck(now,at,failedAt) || !seen.add(id)) return;
            if (ep.isEmpty()) {
                matches.movies++;
                if (group!=null && !group.isEmpty()) return;
            } else {
                String show=title.endsWith(ep) ? title.substring(0,title.length()-ep.length()).trim() : title;
                int number=Integer.parseInt(ep.substring(1,ep.indexOf('E')));
                matches.shows.computeIfAbsent(show,k -> new TreeMap<>()).merge(number,1,Integer::sum);
                if (group!=null && (!group.equalsIgnoreCase(show) || season!=number)) return;
            }
            if (matches.total++<offset || matches.cards.size()>=PAGE) return;
            String details=(nativePlay ? "Played here" : "Sample decoded")+"   ·   "+row.getString("resolution")
                +"   ·   Audio  "+terms(row.optJSONArray("audio"))+"   ·   Subs  "+terms(row.optJSONArray("subs"));
            OpenFilms film=new OpenFilms(id,title,details,key,null);
            film.checkedFile=file;
            film.runtime=OpenFilms.duration(row.optInt("seconds")/60);
            String imdb=row.optString("id");
            if(imdb.matches("tt[0-9]{5,12}"))film.artworkId=imdb;
            matches.cards.add(film);
        } catch (JSONException ignored) { /* Skip a malformed record without losing the shelf. */ }
    }
}
