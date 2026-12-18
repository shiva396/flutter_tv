package dev.shiva.player;

import android.net.Uri;
import java.util.*;
import org.json.*;

/** Cinemeta supplies identity and episode numbers. Archive supplies candidate media. */
final class Discovery {
    private static final String API = "https://v3-cinemeta.strem.io/";
    private Discovery() {}

    static List<OpenFilms> lookup(String query,boolean series) throws Exception {
        String type = series ? "series" : "movie";
        JSONArray hits = OpenFilms.fetch(API+"catalog/"+type+"/top/search="+Uri.encode(query)+".json")
            .getJSONArray("metas");
        List<OpenFilms> rows = new ArrayList<>();
        for (int i=0;i<hits.length() && rows.size()<10;i++) {
            JSONObject hit = hits.getJSONObject(i);
            String key = hit.optString("id"), name = hit.optString("name");
            if (!key.matches("tt[0-9]{5,12}") || name.isEmpty()) continue;
            OpenFilms card = new OpenFilms(type+":"+key,name,
                (series ? "Series" : "Movie")+"   ·   "+hit.optString("releaseInfo","")+"   ·   Cinemeta",null,null);
            card.metadata(hit);
            card.poster = "https://images.metahub.space/poster/small/"+key+"/img";
            rows.add(card);
        }
        return rows;
    }

    static Map<Integer,Map<String,String>> seasons(OpenFilms show) throws Exception {
        JSONArray episodes = OpenFilms.fetch(API+"meta/series/"+show.id.substring(7)+".json")
            .getJSONObject("meta").getJSONArray("videos");
        Map<Integer,Map<String,String>> result = new TreeMap<>();
        for (int i=0;i<episodes.length();i++) {
            JSONObject episode=episodes.getJSONObject(i);
            int s=episode.optInt("season",-1), n=episode.optInt("episode",episode.optInt("number",-1));
            if (s<1 || n<1) continue;
            String key=String.format(Locale.ROOT,"S%02dE%02d",s,n);
            result.computeIfAbsent(s,k -> new TreeMap<>()).put(key,key+"    "+episode.optString("name",""));
        }
        return result;
    }

    static boolean isTitle(OpenFilms item) {
        return item.id.startsWith("movie:") || item.id.startsWith("series:");
    }
}
