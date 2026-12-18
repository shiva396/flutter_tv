package dev.shiva.player;

import java.util.*;
import java.io.*;
import java.net.*;
import android.util.Xml;
import org.xmlpull.v1.XmlPullParser;

final class Channels {
    private Channels() {}

    static OpenFilms video(String id, String title, String details) {
        OpenFilms film = new OpenFilms("yt-" + id,title,details + "   ·   YouTube",null,null);
        film.poster = "https://i.ytimg.com/vi/" + id + "/mqdefault.jpg";
        return film;
    }

    static final List<OpenFilms> TAMIL = Arrays.asList(
        video("aPDWkYjNdrw","Dear Tenant  ·  E1","Tamil   ·   Saregama Dice"),
        video("G7fudSKQsCY","Dear Tenant  ·  E2","Tamil   ·   Saregama Dice"),
        video("u_DWtNyJEP8","Tiramisu  ·  E1","Tamil   ·   JFW Originals"),
        video("akWwfGUAg2k","Fire","Tamil   ·   Vicky Cinemas"),
        video("m5vBOSCYxjA","Mappillai","Tamil   ·   Sun Life")
    );

    static final List<OpenFilms> HINDI = Arrays.asList(
        video("3HP-Lcsslyg","Zora","Hindi   ·   Trimurti Films"),
        video("IxVhU_Qli-o","Simran","Hindi   ·   T-Series"),
        video("NTfbAIAoc7Y","Family Kirana Store  ·  S3 E1","Hindi   ·   TVF"),
        video("p-7tRYYXZeI","Family Kirana Store  ·  S3 E2","Hindi   ·   TVF"),
        video("tWUNkqapKmk","Very Parivarik  ·  S2 E1","Hindi   ·   TVF")
    );

    static final List<OpenFilms> WORLD = Arrays.asList(
        video("tOcJ-ZTbs70","Armed","English   ·   Sci-fi   ·   Flix For Free"),
        video("HiV4mL3h-eg","Digital Circus: Sideshow  ·  E1","Animation   ·   GLITCH"),
        video("PVy-bcTsO8A","The Amazing Digital Circus  ·  E9","Animation   ·   GLITCH")
    );

    // Atom is a rolling upload window. Limit posters and skip promotional clips.
    static List<OpenFilms> updates() {
        List<OpenFilms> films = new ArrayList<>();
        feed(films,"UC3DP32LdUEsDqZT7gx3VGnQ","Tamil · Vicky Cinemas","tamil full movie");
        feed(films,"UCNJcSUSzUeFm8W9P7UUlSeQ","Hindi · TVF","\\bep(?:isode)?[ .-]*[0-9]");
        feed(films,"UCgfcqu6AlTobWNcVp5yM86w","English · Flix For Free","full .*movie");
        feed(films,"UCtrovMbRR6h_XLMfdbhqb1A","Tamil · Saregama Dice","\\bep(?:isode)?[ .-]*[0-9]");
        return films;
    }

    private static void feed(List<OpenFilms> films,String channel,String label,String pattern) {
        if (Thread.currentThread().isInterrupted()) return;
        HttpURLConnection con = null;
        try {
            con = (HttpURLConnection)new URL("https://www.youtube.com/feeds/videos.xml?channel_id=" + channel).openConnection();
            con.setConnectTimeout(4500);
            con.setReadTimeout(5000);
            con.setInstanceFollowRedirects(false);
            if (con.getResponseCode()!=200) return;
            try (InputStream in = new BufferedInputStream(con.getInputStream())) {
                XmlPullParser xml = Xml.newPullParser();
                xml.setInput(in,"UTF-8");
                String id = null, title = null;
                int count = 0;
                for (int event = xml.next(); event != XmlPullParser.END_DOCUMENT; event = xml.next()) {
                    String name = xml.getName();
                    if (event == XmlPullParser.START_TAG) {
                        if ("entry".equals(name)) { id = null; title = null; }
                        if ("videoId".equals(name)) id = xml.nextText();
                        if ("title".equals(name) && xml.getDepth()==3) title = xml.nextText();
                    } else if (event == XmlPullParser.END_TAG && "entry".equals(name)
                            && id != null && id.matches("[A-Za-z0-9_-]{11}") && title != null
                            && title.matches("(?i).*" + pattern + ".*")
                            && !title.matches("(?i).*(shorts|trailer|promo|teaser|best scenes|clip|#|out now).*")) {
                        films.add(video(id,title,label));
                        if (++count==5) return;
                    }
                }
            }
        } catch (IOException | org.xmlpull.v1.XmlPullParserException ignored) {
            // Keep the other channels available when one publisher is offline.
        } finally {
            if (con != null) con.disconnect();
        }
    }
}
