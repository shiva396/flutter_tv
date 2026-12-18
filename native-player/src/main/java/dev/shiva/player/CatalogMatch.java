package dev.shiva.player;

import java.util.Locale;
import java.util.regex.*;

/** Local ranking only. The title and year are hints, never proof of playable content. */
final class CatalogMatch {
    private CatalogMatch() {}

    enum Evidence {
        ALL("Recent checks"), PLAYED("Played on this TV"), SAMPLE("Sample checks");

        final String label;
        Evidence(String label) { this.label=label; }

        boolean includes(boolean played) {
            return this==ALL || (this==PLAYED)==played;
        }
    }

    static boolean recentCheck(long now,long at,long failedAt) {
        return at>0 && at<=now+300 && at>=now-7L*86400 && failedAt<at;
    }
    private static final Pattern EXTRA = Pattern.compile(
        "\\b(trailers?|featurettes?|review|reaction|teaser|soundtrack|behind the scenes|broadway|fan edit|fan made|making of|interview|commentary)\\b");
    private static final Pattern EP = Pattern.compile(
        "(?i)(?:^|[^a-z0-9])(?:s(?:eason)?|t)[ ._-]*0*(\\d{1,3})[ ._-]*e(?:pisode|p)?[ ._-]*0*(\\d{1,4})(?!\\d)");
    private static final Pattern YEAR = Pattern.compile("\\b(?:19|20)\\d{2}\\b");

    static String normal(String title) {
        return title.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{M}\\p{N}]+"," ").trim();
    }

    static String episode(String name) {
        Matcher m = EP.matcher(name.substring(name.lastIndexOf('/')+1));
        return m.find() ? String.format(Locale.ROOT,"S%02dE%02d",
            Integer.parseInt(m.group(1)),Integer.parseInt(m.group(2))) : "";
    }

    static boolean checkedFile(String key,String file,String episode) {
        return key.matches("[A-Za-z0-9_.-]{1,160}") && !key.contains("..") && !key.equals(".")
            && mediaPath(file) && episode.equals(episode(file));
    }

    static boolean mediaPath(String path) {
        if (!path.matches("(?i)[^\\\\\\p{Cntrl}]+[.](mp4|mkv)")) return false;
        for (String part : path.split("/"))
            if (part.isEmpty() || part.equals(".") || part.equals("..")) return false;
        return true;
    }

    // Some season collections are indexed under the first episode's title.
    // A listing is a candidate only. The actual file must carry the requested ID.
    static int seriesRank(String show,String listing,String year,String wanted) {
        String q = normal(show), title = normal(listing);
        if (rank(show,listing,"") <= 0 || !(title.equals(q) || title.startsWith(q+" "))) return -1;
        String suffix = title.substring(q.length()).trim();
        if (!year.isEmpty() && (suffix+" ").startsWith(year+" ")) suffix = suffix.substring(year.length()).trim();
        if (suffix.isEmpty() || suffix.matches("netflix( .*)?")) return 1;
        Matcher season = Pattern.compile("^(?:s(?:eason)?|t) *0*(\\d{1,3})(?!\\d)").matcher(suffix);
        if (!season.find() || Integer.parseInt(wanted.substring(1,wanted.indexOf('E'))) !=
                Integer.parseInt(season.group(1))) return -1;
        String tag = episode(suffix);
        if (tag.equals(wanted)) return 3;
        if (tag.isEmpty() || tag.endsWith("E01")) return 2;
        return -1;
    }

    static int rank(String query,String name,String year) {
        String title = normal(name), q = normal(query);
        if (q.isEmpty() || EXTRA.matcher(title).find() && !EXTRA.matcher(q).find()) return -1;
        int value = title.equals(q) ? 100 : title.startsWith(q+" ") ? 80 :
            (" "+title+" ").contains(" "+q+" ") ? 55 : 0;
        if (value==0) return 0;
        if (!year.isEmpty() && title.startsWith(q+" ")) {
            String suffix = title.substring(q.length()+1);
            if (suffix.matches("[2-9]( .*)?")) return -1;
        }
        Matcher date = YEAR.matcher(title);
        if (!year.isEmpty() && date.find()) {
            if (!date.group().equals(year)) return -1;
            value+=25;
        }
        if (title.contains("1080p")) value+=6;
        if (title.contains("720p")) value+=3;
        return value;
    }

    static boolean mediaHeader(byte[] b) {
        return b.length>=8 && ((b[0]==0x1a && b[1]==0x45 && (b[2]&255)==223 && (b[3]&255)==163)
            || (b[4]=='f' && b[5]=='t' && b[6]=='y' && b[7]=='p'));
    }
}
