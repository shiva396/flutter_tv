package dev.shiva.player;
public class CatalogCheck {
    public static void main(String[] args) {
        long now=2000000;
        assert CatalogMatch.recentCheck(now,now-604800,0);
        assert !CatalogMatch.recentCheck(now,now-604801,0);
        assert !CatalogMatch.recentCheck(now,now+301,0);
        assert !CatalogMatch.recentCheck(now,now,now);
        assert CatalogMatch.recentCheck(now,now,now-1);
        for(boolean played:new boolean[]{true,false}) {
            assert CatalogMatch.Evidence.ALL.includes(played);
            assert CatalogMatch.Evidence.PLAYED.includes(played)==played;
            assert CatalogMatch.Evidence.SAMPLE.includes(played)!=played;
        }
        assert CatalogMatch.rank("Vikram","Vikram. Vedha. 2017","2022") < 0;
        assert CatalogMatch.rank("Home Alone","Home Alone 2","1990") < 0;
        assert CatalogMatch.rank("Home Alone","Home Alone (1990) Featurettes","1990") < 0;
        assert CatalogMatch.rank("Stranger Things","Stranger Things The First Shadow Broadway","") < 0;
        assert CatalogMatch.rank("Vikram","Vikram (2022) Tamil","2022") > 0;
        assert CatalogMatch.rank("Bethlehem Kudumba Unit","Bethlehem. Kudumba. Unit. 2026.1080p","2026") > 0;
        assert CatalogMatch.episode("Title.S 03 E 04.720p").equals("S03E04");
        assert CatalogMatch.episode("Movie 2026").isEmpty();
        assert CatalogMatch.seriesRank("Dark","Dark S 01 E 01 Dual Audio","2017","S01E10") > 0;
        assert CatalogMatch.seriesRank("Dark","Dark Season 02","2017","S02E08") > 0;
        assert CatalogMatch.seriesRank("Dark","Dark Matter Season 02","2017","S02E08") < 0;
        assert CatalogMatch.seriesRank("Dark","Dark Season 01","2017","S02E01") < 0;
        assert CatalogMatch.seriesRank("1899","1899 (2022)","2022","S01E08") > 0;
        assert CatalogMatch.episode("Dark S01E01/Dark - S02E08.mp4").equals("S02E08");
        assert CatalogMatch.episode("1899_T1E8_Title.mkv").equals("S01E08");
        assert CatalogMatch.mediaPath("Dark S02/Dark - S02E08.mp4");
        assert !CatalogMatch.mediaPath("folder/../file.mp4");
        assert !CatalogMatch.mediaPath("/file.mp4");
        assert !CatalogMatch.mediaPath("folder\\file.mp4");
        assert CatalogMatch.checkedFile("dark-1","folder/Dark.S01E01.mkv","S01E01");
        assert !CatalogMatch.checkedFile("dark-1","Dark.S01E02.mkv","S01E01");
        assert !CatalogMatch.checkedFile("dark-1","Dark.S01E02.mkv","");
        assert !CatalogMatch.checkedFile("../bad","movie.mp4","");
        assert !CatalogMatch.checkedFile("test","../movie.mp4","");
        assert !CatalogMatch.checkedFile("https://example.net","movie.mp4","");
        assert !CatalogMatch.mediaHeader("<!DOCTYPE html>".getBytes());
        assert CatalogMatch.mediaHeader(new byte[]{26,69,-33,-93,1,2,3,4});
        assert CatalogMatch.mediaHeader("0000ftyp".getBytes());
        System.out.println("PASS: catalog matching, episode IDs, media headers");
    }
}
