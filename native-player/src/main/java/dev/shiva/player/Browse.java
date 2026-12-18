package dev.shiva.player;

import android.os.Environment;
import java.io.*;
import java.util.*;
import org.json.*;

/** Kept only while browsing. No poster bitmaps or episode widgets in this index. */
final class Browse {
    static final class Entry {
        String id, title, year="", overview="", rating="";
        List<String> genres=new ArrayList<>();
        List<Edition> files=new ArrayList<>();
        long added;

        boolean series() { return !files.get(0).episode.isEmpty(); }

        String details() {
            List<String> parts=new ArrayList<>();
            if (!year.isEmpty()) parts.add(year);
            if (!series()) {
                int minutes=files.get(0).minutes;
                if (minutes>0) parts.add(minutes/60+"h "+minutes%60+"m");
            } else parts.add(files.size()+" episode"+(files.size()==1 ? "" : "s"));
            parts.addAll(genres.subList(0,Math.min(3,genres.size())));
            return String.join("    •    ",parts);
        }

        OpenFilms card(Edition edition) {
            String name=title+(edition.episode.isEmpty() ? "" : "  "+edition.episode);
            OpenFilms film=new OpenFilms("ia-"+edition.key+(edition.episode.isEmpty() ? "" : ":"+edition.episode),
                name,details(),edition.key,null);
            film.checkedFile=edition.file;
            film.poster="https://images.metahub.space/background/medium/"+id+"/img";
            film.entry=this;
            film.artworkId=id;
            if(!series())film.runtime=OpenFilms.duration(edition.minutes);
            Set<String> known=new HashSet<>(edition.languages);
            if(!series() && !known.isEmpty())film.tags.add(known.size()==1?edition.languages.get(0)+" audio":known.size()+" languages");
            for(String genre:genres.subList(0,Math.min(3,genres.size())))film.tags.add("#"+genre);
            return film;
        }

        List<Edition> matching(String language) {
            if (language.isEmpty()) return files;
            List<Edition> matches=new ArrayList<>();
            for (Edition f:files) if (f.languages.contains(language)) matches.add(f);
            return matches;
        }
    }

    static final class Edition {
        final String key,file,episode;
        final int minutes;
        final List<String> languages=new ArrayList<>();
        Edition(JSONObject row) throws JSONException {
            key=row.getString("key");
            file=row.getString("file");
            episode=row.optString("episode","");
            minutes=row.optInt("seconds")/60;
            JSONArray codes=row.optJSONArray("audio");
            if (codes!=null) for(int i=0;i<codes.length();i++) {
                String code=codes.optString(i).trim();
                if (code.isEmpty() || code.equals("und")) continue;
                String label=PlayerActivity.languageName(code);
                if (!label.trim().isEmpty()) languages.add(label);
            }
        }
    }

    final List<Entry> titles=new ArrayList<>();
    final Set<String> genres=new TreeSet<>(), languages=new TreeSet<>();
    final Map<String,List<OpenFilms>> collections=new LinkedHashMap<>();
    final File dir;

    private void collections(PlayerActivity host,Map<String,Entry> entries) {
        try(InputStream in=host.getResources().openRawResource(R.raw.collections);
            Scanner scanner=new Scanner(in,"UTF-8").useDelimiter("\\A")) {
            JSONArray groups=new JSONArray(scanner.next());
            for(int n=0;n<groups.length();n++) {
                JSONObject group=groups.getJSONObject(n);
                List<OpenFilms> list=new ArrayList<>();
                JSONArray items=group.getJSONArray("titles");
                for(int i=0;i<items.length();i++) {
                    JSONObject data=items.getJSONObject(i);
                    String id=data.getString("id");
                    Entry existing=entries.get(id);
                    if(existing!=null && !existing.files.isEmpty() && !existing.series()) {
                        list.add(existing.card(existing.files.get(0)));
                        continue;
                    }
                    OpenFilms film=new OpenFilms("movie:"+id,data.getString("name"),
                        data.getString("year")+"    •    Find sources",null,null);
                    film.metadata(data);
                    for(String tag:film.tags)genres.add(tag.substring(1));
                    film.artworkId=id;
                    film.poster="https://images.metahub.space/background/medium/"+id+"/img";
                    list.add(film);
                }
                collections.put(group.getString("group"),list);
            }
        } catch(IOException | JSONException e) {
            android.util.Log.w("BingeWatch","Unable to read collections",e);
        }
    }

    List<OpenFilms> find(String query) {
        List<OpenFilms> found=new ArrayList<>();
        String text=normalize(query);
        if(text.isEmpty())return found;
        for(List<OpenFilms> group:collections.values()) for(OpenFilms film:group) {
            String title=normalize(film.name);
            if(title.equals(text))found.add(0,film);
            else if(title.contains(text) && found.size()<12)found.add(film);
        }
        return found;
    }

    private static String normalize(String text) {
        return text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]","").replace("youbeforeme","mebeforeyou");
    }

    Browse(PlayerActivity host) {
        dir=host.getExternalFilesDir(Environment.DIRECTORY_MOVIES);
        if (dir==null) {collections(host,Collections.emptyMap());return;}
        Map<String,Entry> entries=new HashMap<>();
        read("browse.jsonl",row -> {
            Entry entry=new Entry();
            entry.id=row.getString("id");
            entry.title=row.getString("name");
            entry.year=row.optString("year");
            entry.overview=row.optString("overview");
            entry.rating=row.optString("rating");
            JSONArray list=row.optJSONArray("genres");
            if (list!=null) for (int i=0;i<list.length();i++) entry.genres.add(list.getString(i));
            entries.put(entry.id,entry);
        });
        long now=System.currentTimeMillis()/1000;
        read("checked.jsonl",row -> {
            long at=row.getLong("at");
            if (!CatalogMatch.recentCheck(now,at,0)) return;
            String id=row.getString("id");
            if (!id.matches("tt[0-9]{5,12}")) return;
            Edition edition=new Edition(row);
            if (!CatalogMatch.checkedFile(edition.key,edition.file,edition.episode)) return;
            String filmId="ia-"+edition.key+(edition.episode.isEmpty()?"":":"+edition.episode);
            if (host.checked.rejected(filmId,edition.file,at)) return;
            Entry entry=entries.get(id);
            if (entry==null) {
                entry=new Entry();
                entry.id=id;
                entry.title=row.getString("title").replaceFirst(" +S[0-9]+E[0-9]+$","");
                entries.put(id,entry);
            }
            entry.added=Math.max(entry.added,at);
            entry.files.add(edition);
            languages.addAll(edition.languages);
        });
        for (Entry entry:entries.values()) if (!entry.files.isEmpty()) {
            titles.add(entry);
            genres.addAll(entry.genres);
        }
        collections(host,entries);
        titles.sort(Comparator.comparingLong((Entry e)->e.added).reversed().thenComparing(e->e.title));
    }

    private interface Handler { void accept(JSONObject row) throws JSONException; }
    private void read(String file,Handler handler) {
        File path=new File(dir,file);
        if (path.length()>4194304) return;
        try (BufferedReader reader=new BufferedReader(new InputStreamReader(new FileInputStream(path),"UTF-8"))) {
            String line;
            while (!Thread.currentThread().isInterrupted() && (line=reader.readLine())!=null) {
                try {handler.accept(new JSONObject(line));} catch (JSONException ignored) {}
            }
        } catch (IOException ignored) { /* optional local index */ }
    }
}
