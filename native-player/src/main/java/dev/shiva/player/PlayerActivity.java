package dev.shiva.player;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Environment;
import java.io.File;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.*;
import android.app.AlertDialog;
import android.media.MediaPlayer;
import android.media.MediaPlayer.TrackInfo;
import java.util.*;
import java.util.concurrent.*;

/** A single SurfaceView-backed Android player, launched by the Flutter app catalog. */
public final class PlayerActivity extends Activity {
    final ExecutorService worker = Executors.newSingleThreadExecutor();
    private List<OpenFilms> catalog;
    private List<OpenFilms> recent;
    private boolean requestedFeeds;
    private final ExecutorService feeds = Executors.newSingleThreadExecutor();
    private volatile int generation;
    String lastChoice;
    CheckedCatalog checked;
    private MediaPlayer player;
    private boolean failed;
    private PopupWindow soundMenu;
    private static final String SINGULARITY = "1ba07bbb-1456-4293-99a6-833fa450eda0";

    private File localFilm(String id) {
        File dir = getExternalFilesDir(Environment.DIRECTORY_MOVIES);
        if (dir == null) return null;
        File file = new File(dir, id + ".mp4");
        return file.isFile() && file.length() > 0 ? file : null;
    }
    private float gain = 1;
    private VideoView video;
    private TextView bar, clock;
    private ImageButton action;
    private final List<ImageButton> buttons=new ArrayList<>();
    private int selected=2;
    private LinearLayout controls;
    private ProgressBar timeline;
    private TextView captions;
    private int sidecarTrack = -1, chosenCaption = -1;
    private boolean ready;
    private Uri source;
    private List<OpenFilms.Edition> versions = Collections.emptyList();
    private StreamBuffer buffer;
    private boolean direct;
    private int stallTicks, lastTick;
    private final Runnable monitor = new Runnable() {
        public void run() {
            if (video == null || failed) return;
            int now = ready ? video.getCurrentPosition() : 0;
            if (now == lastTick) stallTicks++;
            else {
                if (stallTicks >= 3) status(now);
                stallTicks = 0;
            }
            lastTick = now;
            if (stallTicks == 3) {
                bar.removeCallbacks(hide);
                bar.setText("Buffering…   ·   Menu for quality or retry");
                bar.setVisibility(View.VISIBLE);
            }
            if (stallTicks >= 10 && buffer != null) {
                direct = true;
                play(source,title,bookmark);
                return;
            }
            video.postDelayed(this,2000);
        }
    };
    private String title;
    private String bookmark;
    private final Runnable hide = () -> {
        bar.setVisibility(View.GONE);
        timeline.setVisibility(View.GONE);
        controls.setVisibility(View.GONE);
        captionOffset(42);
    };
    private final Runnable checkpoint = new Runnable() {
        @Override public void run() {
            if (video == null || !ready || !video.isPlaying()) return;
            save();
            video.postDelayed(this, 30000);
        }
    };

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        checked = new CheckedCatalog(this);
        if (android.os.Build.VERSION.SDK_INT >= 33)
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::back);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        menu();
    }

    private TextView text(String value, int size) {
        TextView v = new TextView(this);
        v.setText(value);
        v.setTextSize(size);
        v.setTextColor(Color.WHITE);
        v.setPadding(22, 14, 22, 14);
        return v;
    }

    private String previousQuery;
    private Shelf shelf;
    private boolean fetching;
    void cancelOpen() { generation++; }
    private List<OpenFilms> library() {
        List<OpenFilms> films = new ArrayList<>();
        if (localFilm(SINGULARITY) != null) {
            OpenFilms local = new OpenFilms(SINGULARITY, "Singularity",
                "2026    ·    7 min    ·    On this TV    ·    Blender Foundation    ·    CC BY-SA", null, null);
            local.poster = "https://video.blender.org/lazy-static/thumbnails/38b6e48a-40e7-4c46-801f-9a46baf9c02a.jpg";
            films.add(local);
        }
        films.add(OpenFilms.classic("friday","His Girl Friday","1940   ·   Comedy   ·   88 min",
            "HisGirlFriday","MoviePowderPresentsHisGirlFriday_512kb.mp4"));
        films.add(OpenFilms.classic("bill","Steamboat Bill, Jr.","1928   ·   Comedy   ·   69 min",
            "SteamboatBillJr","Steamboat_Bill.Jr_512kb.mp4"));
        films.add(OpenFilms.classic("general","The General","1926   ·   Adventure   ·   79 min",
            "TheGeneral1926","The_General_1926_720p_512kb.mp4"));
        films.add(OpenFilms.classic("bunny","Big Buck Bunny","2008   ·   10 min   ·   Blender Foundation   ·   CC BY 3.0",
            "BigBuckBunny_328","BigBuckBunny_512kb.mp4"));
        File dir = getExternalFilesDir(Environment.DIRECTORY_MOVIES);
        File[] streams = dir == null ? null : dir.listFiles(f -> f.isFile() &&
                f.getName().matches("[A-Za-z0-9 _-]{1,80}[.]strm"));
        if (streams != null) {
            Arrays.sort(streams);
            for (File stream : streams) {
                String name = stream.getName().replaceFirst("[.]strm$", "");
                films.add(new OpenFilms("stream:" + name,name,"Personal stream",null,null));
            }
        }
        File[] files = dir == null ? null : dir.listFiles(f -> f.isFile() &&
                f.getName().matches("[A-Za-z0-9 _-]{1,80}[.]mp4") &&
                !f.getName().matches("[a-f0-9-]{36}[.]mp4"));
        if (files != null) {
            Arrays.sort(files);
            for (File file : files) {
                String name = file.getName().replaceFirst("[.]mp4$", "");
                films.add(new OpenFilms("file:" + name, name, "On this TV", null, Uri.fromFile(file).toString()));
            }
        }
        return films;
    }

    int position(OpenFilms film) { return getPreferences(0).getInt(film.id, 0); }
    boolean isSaved(OpenFilms film) { return getPreferences(0).getBoolean("pin."+film.id,false); }

    void remember(OpenFilms film) {
        if (film.id.startsWith("ia-")) getPreferences(0).edit()
            .putString("archive."+film.id,film.name).apply();
    }

    void toggleSaved(OpenFilms film) {
        remember(film);
        boolean add = !isSaved(film);
        getPreferences(0).edit().putBoolean("pin."+film.id,add).apply();
        if (Discovery.isTitle(film)) getPreferences(0).edit()
            .putString("title."+film.id,add ? film.name : null)
            .putString("info."+film.id,add ? film.details : null).apply();
        if (film.id.startsWith("yt-")) getPreferences(0).edit()
            .putString("channel."+film.id,add ? film.name : null).apply();
        Toast.makeText(this,add ? "Added to My list" : "Removed from My list",Toast.LENGTH_SHORT).show();
    }

    private List<OpenFilms> filtered(List<OpenFilms> films, boolean pins) {
        List<OpenFilms> matches = new ArrayList<>();
        for (OpenFilms film : films) if (pins ? isSaved(film) : position(film)>0) matches.add(film);
        for (String key : getPreferences(0).getAll().keySet()) {
            if (pins && key.matches("channel[.]yt-[A-Za-z0-9_-]{11}")) {
                String saved = key.substring(8);
                if (matches.stream().noneMatch(item -> item.id.equals(saved)))
                    matches.add(Channels.video(saved.substring(3),getPreferences(0).getString(key,"Film"),"Saved"));
            }
            if (pins && key.matches("title[.](movie|series):tt[0-9]+")) {
                String id = key.substring(6);
                OpenFilms entry = new OpenFilms(id,getPreferences(0).getString(key,"Film"),
                        getPreferences(0).getString("info."+id,"Cinemeta"),null,null);
                entry.poster = "https://images.metahub.space/poster/small/"+id.split(":")[1]+"/img";
                matches.add(entry);
            }
            if (!key.startsWith("archive.ia-")) continue;
            String id = key.substring(8);
            OpenFilms film = new OpenFilms(id,getPreferences(0).getString(key,"Film"),"Internet Archive",id.substring(3).split(":",2)[0],null);
            if (pins ? isSaved(film) : position(film)>0) matches.add(film);
        }
        return matches;
    }
    List<OpenFilms> saved(List<OpenFilms> films) { return filtered(films,true); }
    List<OpenFilms> progress(List<OpenFilms> films) { return filtered(films,false); }

    void home() {
        lastChoice = null;
        menu();
    }

    private void menu() {
        release();
        generation++;
        if (shelf != null) shelf.close();
        shelf = new Shelf(this,library(),catalog);
        if (recent != null) shelf.updates(recent);
        else if (!requestedFeeds) {
            requestedFeeds = true;
            refreshFeeds();
        }
        loadCatalog();
    }

    private void refreshFeeds() {
        feeds.execute(() -> {
            List<OpenFilms> result = Channels.updates();
            runOnUiThread(() -> {
                if (isDestroyed() || isFinishing()) return;
                recent = result;
                if (shelf != null) shelf.updates(result);
            });
        });
    }

    private void loadCatalog() {
        if (catalog != null || fetching) return;
        fetching = true;
        worker.execute(() -> {
            List<OpenFilms> result;
            try { result = OpenFilms.list(); }
            catch (Exception e) { result = null; }
            List<OpenFilms> loaded = result;
            runOnUiThread(() -> {
                fetching = false;
                if (isDestroyed() || isFinishing()) return;
                catalog = loaded;
                if (catalog != null && localFilm(SINGULARITY) != null)
                    catalog.removeIf(f -> f.id.equals(SINGULARITY));
                if (shelf != null) shelf.loaded(catalog);
            });
        });
    }

    static void external(Activity activity, Uri url) {
        Intent intent = new Intent(Intent.ACTION_VIEW,url);
        try {
            activity.startActivity(new Intent(intent).setPackage("com.phlox.tvwebbrowser"));
        } catch (android.content.ActivityNotFoundException missing) {
            try { activity.startActivity(intent); }
            catch (android.content.ActivityNotFoundException absent) {
                Toast.makeText(activity,"Browser unavailable",Toast.LENGTH_LONG).show();
            }
        }
    }

    private boolean current(int request) {
        return request == generation && shelf != null && !isFinishing() && !isDestroyed();
    }

    private void browse(OpenFilms film,int request) {
        if (film.id.startsWith("movie:")) {
            findSources(film,"",request);
            return;
        }
        shelf.message("Loading episodes…");
        worker.execute(() -> {
            try {
                Map<Integer,Map<String,String>> seasons = Discovery.seasons(film);
                if (seasons.isEmpty()) throw new java.io.IOException();
                runOnUiThread(() -> {
                    if (!current(request)) return;
                    shelf.message("OK    Choose season");
                    List<Integer> keys = new ArrayList<>(seasons.keySet());
                    String[] names = new String[keys.size()];
                    for (int i=0;i<names.length;i++) names[i]="Season " + keys.get(i);
                    new AlertDialog.Builder(this).setTitle(film.name).setItems(names,(d,s) -> {
                        Map<String,String> entries = seasons.get(keys.get(s));
                        List<String> ids = new ArrayList<>(entries.keySet());
                        new AlertDialog.Builder(this).setTitle(names[s]).setItems(
                            entries.values().toArray(new String[0]),(dialog,index) ->
                                findSources(film,ids.get(index),request)).show();
                    }).show();
                });
            } catch (Exception unavailable) {
                runOnUiThread(() -> { if (current(request)) shelf.message("Episode guide unavailable. Try the Archive row."); });
            }
        });
    }

    private void findSources(OpenFilms film,String episode,int request) {
        shelf.message("Finding versions…");
        worker.execute(() -> {
            try {
                java.util.regex.Matcher date = java.util.regex.Pattern.compile("[12][0-9]{3}").matcher(film.details);
                String year = date.find() ? date.group() : "";
                List<OpenFilms> candidates = OpenFilms.search(film.name,1,year,episode);
                List<OpenFilms> found = new ArrayList<>();
                Map<String,List<OpenFilms.Edition>> matched = new HashMap<>();
                if (episode.isEmpty()) {
                    for (OpenFilms item : candidates)
                        if (CatalogMatch.rank(film.name,item.name,year)>0) found.add(item);
                } else {
                    Map<String,Integer> scores = new HashMap<>();
                    for (OpenFilms item : candidates)
                        scores.put(item.id,CatalogMatch.seriesRank(film.name,item.name,year,episode));
                    candidates.sort(Comparator.comparingInt(item -> -scores.get(item.id)));
                    for (OpenFilms item : candidates) {
                        if (generation!=request) return;
                        if (scores.get(item.id)<0 || found.size()>=2) break;
                        try {
                            List<OpenFilms.Edition> files = item.editions();
                            files.removeIf(file -> !episode.equals(file.episode));
                            if (files.isEmpty()) continue;
                            found.add(item);
                            matched.put(item.id,files);
                        } catch (Exception unavailable) {
                            // A stale or restricted listing should not hide the next source.
                        }
                    }
                }
                if (found.isEmpty()) throw new java.io.IOException();
                runOnUiThread(() -> {
                    if (!current(request)) return;
                    shelf.message("Choose a source   ·   Check year & language");
                    String[] names = new String[found.size()];
                    for (int i=0;i<names.length;i++) names[i]=found.get(i).name;
                    new AlertDialog.Builder(this).setTitle(film.name+"  "+episode).setItems(names,(d,i) ->
                        loadVersions(found.get(i),episode,++generation,matched.get(found.get(i).id),film.name)).show();
                });
            } catch (Exception missing) {
                runOnUiThread(() -> { if (current(request)) shelf.message("No source confirmed. Try another title or check Archive."); });
            }
        });
    }

    private void loadVersions(OpenFilms film,String episode,int request,
                              List<OpenFilms.Edition> verified,String title) {
        shelf.message("Checking files…");
        worker.execute(() -> {
            try {
                List<OpenFilms.Edition> files = verified == null ? film.editions() : verified;
                if (!episode.isEmpty()) files.removeIf(file -> !episode.equals(file.episode));
                if (files.isEmpty()) throw new java.io.IOException();
                runOnUiThread(() -> {
                    if (!current(request)) return;
                    shelf.message("OK    Select video quality");
                    String[] labels = new String[files.size()];
                    for (int i=0; i<labels.length; i++) labels[i] = files.get(i).label;
                    new AlertDialog.Builder(this).setTitle("Select video quality")
                        .setItems(labels,(dialog,index) -> {
                            if (!current(request)) return;
                            OpenFilms.Edition chosen = files.get(index);
                            shelf.message("Checking video…");
                            worker.execute(() -> {
                                boolean ready = OpenFilms.reachable(chosen);
                                runOnUiThread(() -> {
                                    if (!current(request)) return;
                                    if (!ready) {
                                        shelf.message("Video check failed. OK to try another version.");
                                        return;
                                    }
                                    String ep = episode.isEmpty() ? chosen.episode : episode;
                                    String key = film.id + (ep.isEmpty() ? "" : ":" + ep);
                                    String name = title + (ep.isEmpty() || title.endsWith(ep) ? "" : "  "+ep);
                                    getPreferences(0).edit().putString("archive."+key,name).apply();
                                    versions = new ArrayList<>(files);
                                    versions.removeIf(v -> !chosen.episode.equals(v.episode) ||
                                        (chosen.seconds>0 && v.seconds>0 && Math.abs(v.seconds-chosen.seconds)>60));
                                    play(chosen.url,name,key);
                                });
                            });
                        }).show();
                });
            } catch (Exception missing) {
                runOnUiThread(() -> { if (current(request)) shelf.message("No compatible file for this selection."); });
            }
        });
    }

    private void openChecked(OpenFilms film,int request) {
        shelf.message("Rechecking the selected file…");
        worker.execute(() -> {
            try {
                List<OpenFilms.Edition> files = film.editions();
                OpenFilms.Edition chosen = files.stream().filter(v -> v.filename.equals(film.checkedFile))
                    .findFirst().orElseThrow(java.io.IOException::new);
                if (!OpenFilms.reachable(chosen)) throw new java.io.IOException();
                files.removeIf(v -> !chosen.episode.equals(v.episode) ||
                    (v.seconds>0 && chosen.seconds>0 && Math.abs(v.seconds-chosen.seconds)>60));
                runOnUiThread(() -> {
                    if (!current(request)) return;
                    versions = files;
                    play(chosen.url,film.name,film.id);
                });
            } catch (Exception unavailable) {
                runOnUiThread(() -> {
                    if (!current(request)) return;
                    shelf.message("File unavailable. Check other versions.");
                    int split=film.id.indexOf(':');
                    loadVersions(film,split<0 ? "" : film.id.substring(split+1),request,null,film.name);
                });
            }
        });
    }

    void open(OpenFilms film) {
        versions = Collections.emptyList();
        // The hi352l starts faster with its native progressive HTTP reader.
        direct = getPreferences(0).getBoolean("direct",true);
        lastChoice = film.id;
        remember(film);
        int request = ++generation;
        if (film.checkedFile != null) { openChecked(film,request); return; }
        if (film.id.startsWith("yt-")) {
            startActivity(new Intent(this, TubeActivity.class).putExtra("video",film.id.substring(3)));
            return;
        }
        if (Discovery.isTitle(film)) { browse(film,request); return; }
        if (film.id.startsWith("ia-")) {
            int split = film.id.indexOf(':');
            loadVersions(film,split<0 ? "" : film.id.substring(split+1),request,null,film.name);
            return;
        }
        worker.execute(() -> {
            try {
                File file = film.id.indexOf('-') == 8 && film.id.length() == 36 ? localFilm(film.id) : null;
                Uri uri;
                if (film.id.startsWith("stream:")) {
                    File dir = getExternalFilesDir(Environment.DIRECTORY_MOVIES);
                    if (dir == null) throw new java.io.IOException("Movies unavailable");
                    uri = OpenFilms.readStream(new File(dir,film.id.substring(7) + ".strm"));
                } else uri = file == null ? film.resolve() : Uri.fromFile(file);
                runOnUiThread(() -> {
                    if (request == generation && !isFinishing()) play(uri,film.name,film.id);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (request == generation && shelf != null) shelf.error();
                });
            }
        });
    }

    void pickFile() {
        Intent open = new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType("video/*");
        try { startActivityForResult(open,1); }
        catch (android.content.ActivityNotFoundException e) {
            Toast.makeText(this,"No file picker installed",Toast.LENGTH_SHORT).show();
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == 1 && result == RESULT_OK && data != null &&
                "content".equals(data.getScheme())) play(data.getData(), "Local video", null);
    }

    private void play(Uri uri, String name, String key) {
        release();
        generation++;
        if (shelf != null) {
            previousQuery = shelf.activeQuery();
            shelf.close();
        }
        shelf = null;
        failed = false;
        source = uri;
        title = name;
        bookmark = key;
        String filename = versions.stream().filter(v -> v.url.equals(uri))
                .map(v -> v.filename).findFirst().orElse(null);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        VideoView view = new VideoView(this);
        video = view;
        root.addView(view, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        captions = text("",17+getPreferences(0).getInt("captionSize",1)*4);
        captions.setGravity(Gravity.CENTER);
        captions.setShadowLayer(4,1,1,Color.BLACK);
        FrameLayout.LayoutParams subtitle = new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);
        subtitle.bottomMargin = px(190);
        root.addView(captions,subtitle);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        timeline = new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        timeline.setProgressTintList(android.content.res.ColorStateList.valueOf(0xffff3452));
        timeline.setVisibility(View.GONE);

        bar = text("Loading  ·  " + name, 18);
        bar.setMaxLines(3);
        bar.setPadding(px(38),px(16),px(38),px(10));
        bar.setBackground(new android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0x7706090e,0xdd06090e}));
        panel.addView(bar,-1,-2);
        timeline.setPadding(px(38),0,px(38),0);
        timeline.setBackgroundColor(0xea06090e);
        panel.addView(timeline,-1,px(10));
        controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        controls.setPadding(px(22),px(10),px(22),px(22));
        controls.setBackgroundColor(0xf206090e);
        buttons.clear();
        LinearLayout left=new LinearLayout(this), transport=new LinearLayout(this), right=new LinearLayout(this);
        left.setGravity(Gravity.CENTER_VERTICAL);
        transport.setGravity(Gravity.CENTER);
        right.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        controls.addView(left,new LinearLayout.LayoutParams(0,-2,1));
        controls.addView(transport,-2,-2);
        controls.addView(right,new LinearLayout.LayoutParams(0,-2,1));
        left.addView(control(R.drawable.back_arrow,"Back to library",52,this::returnToList));
        clock=text("",17);
        clock.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,px(18));
        clock.setPadding(px(10),0,0,0);
        clock.setSingleLine();
        left.addView(clock);
        transport.addView(control(R.drawable.replay_ten,"Rewind 10 seconds",60,()->seekBy(-10000)));
        action=control(R.drawable.play,"Play",74,this::togglePlayback);
        transport.addView(action);
        transport.addView(control(R.drawable.forward_ten,"Forward 10 seconds",60,()->seekBy(10000)));
        right.addView(control(R.drawable.sound,"Audio",52,()->tracks(true)));
        right.addView(control(R.drawable.captions,"Subtitles",52,()->tracks(false)));
        right.addView(control(R.drawable.tune,"Playback settings",52,this::options));
        controls.setVisibility(View.GONE);
        panel.addView(controls,-1,-2);
        root.addView(panel,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
        setContentView(root);
        lastTick = stallTicks = 0;
        view.setOnErrorListener((mp, what, extra) -> {
            if (video == view) {
                android.util.Log.w("BingeWatch", "Playback error " + what + "/" + extra);
                if (buffer != null && !buffer.started()) {
                    direct = true;
                    view.post(() -> { if (video == view) play(uri,name,key); });
                    return true;
                }
                ready = false;
                failed = true;
                checked.failed(key,filename);
                view.removeCallbacks(checkpoint);
                bar.removeCallbacks(hide);
                bar.setVisibility(View.VISIBLE);
                controls.setVisibility(View.GONE);
                bar.setText("Unable to play   ·   OK to retry   ·   Menu for quality   ·   Back for films");
            }
            return true;
        });
        view.setOnPreparedListener(mp -> {
            if (video != view) return;
            ready = true;
            stallTicks = 0;
            player = mp;
            mp.setOnTimedTextListener((sender, cue) -> {
                if (player == sender) captions.setText(cue == null ? "" : cue.getText());
            });
            chosenCaption = -1;
            addSubtitles(mp,key);
            // HiSilicon can stall when switching its audio decoder before
            // the first frame. Wait for the clock to advance before restoring.
            view.postDelayed(new Runnable() {
                int first = -1;
                @Override public void run() {
                    if (video != view || player != mp || !ready) return;
                    int now = view.getCurrentPosition();
                    if (first >= 0 && now > first && view.isPlaying()) {
                        restoreTracks(mp);
                        checked.record(key,name,filename,mp);
                    }
                    else {
                        first = now;
                        view.postDelayed(this,500);
                    }
                }
            },8000);
            mp.setVolume(gain, gain);
            int position = key == null ? 0 : getPreferences(0).getInt(key, 0);
            if (position > 0 && position < mp.getDuration()) view.seekTo(position);
            android.util.Log.i("BingeWatch", "Ready " + mp.getVideoWidth() + "x" + mp.getVideoHeight() + " ms=" + mp.getDuration() + " resume=" + position);
            view.start();
            view.postDelayed(checkpoint, 30000);
            status(position);
        });
        view.setOnCompletionListener(mp -> {
            if (view != video) return;
            if (key != null) getPreferences(0).edit().remove(key).apply();
            ready = false;
            returnToList();
        });
        Uri playback = uri;
        if (!direct) for (OpenFilms.Edition edition : versions) {
            if (!edition.url.equals(uri) || edition.bytes <= 0) continue;
            try {
                buffer = new StreamBuffer(new java.net.URL(uri.toString()),edition.bytes);
                playback = Uri.parse(buffer.address());
            } catch (java.io.IOException unavailable) { direct = true; }
            break;
        }
        view.setVideoURI(playback);
        if (!versions.isEmpty()) view.postDelayed(monitor,2000);
        view.requestFocus();
    }

    // Match only files in our app-specific Movies directory. Use the catalog ID
    // for network films, since display titles may contain path separators.
    private void addSubtitles(MediaPlayer mp, String key) {
        sidecarTrack = -1;
        if (key == null) return;
        String stem = key.replaceFirst("^(file|stream):", "");
        if (!stem.matches("[A-Za-z0-9 _.\\-]{1,164}")) return;
        File dir = getExternalFilesDir(Environment.DIRECTORY_MOVIES);
        if (dir == null) return;
        File srt = new File(dir,stem + ".srt");
        if (!srt.isFile()) return;
        if (srt.length() == 0 || srt.length() > 2 * 1024 * 1024) {
            Toast.makeText(this,"Choose a non-empty SRT up to 2 MiB",Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            int before = mp.getTrackInfo().length;
            mp.addTimedTextSource(srt.getPath(),MediaPlayer.MEDIA_MIMETYPE_TEXT_SUBRIP);
            sidecarTrack = before;
        } catch (java.io.IOException | RuntimeException unavailable) {
            Toast.makeText(this,"Could not load external subtitles",Toast.LENGTH_SHORT).show();
        }
    }

    static String languageName(String tag) {
        if (tag == null || tag.equals("und")) return "Original";
        switch (tag) {
            case "ger": return "German";
            case "fre": return "French";
            case "dut": return "Dutch";
            case "spa": return "Spanish";
            case "tam": return "Tamil";
            case "mal": return "Malayalam";
            case "eng": return "English";
            case "hin": return "Hindi";
            case "tel": return "Telugu";
            case "kan": return "Kannada";
            default: return Locale.forLanguageTag(tag).getDisplayLanguage(Locale.ENGLISH);
        }
    }

    private String time(int ms) {
        int seconds = Math.max(0,ms/1000);
        return seconds>=3600 ? String.format(Locale.ROOT,"%d:%02d:%02d",seconds/3600,seconds/60%60,seconds%60)
            : String.format(Locale.ROOT,"%d:%02d",seconds/60,seconds%60);
    }

    static float uiScale(android.content.Context context) {
        android.util.DisplayMetrics metrics=context.getResources().getDisplayMetrics();
        return Math.min(metrics.widthPixels/1280f,metrics.heightPixels/720f);
    }

    private int px(int value) {
        return Math.round(uiScale(this)*value);
    }

    private ImageButton control(int icon,String label,int size,Runnable run) {
        ImageButton button=new ImageButton(this);
        int padding=px(size>=60?15:12);
        button.setPadding(padding,padding,padding,padding);
        button.setScaleType(ImageView.ScaleType.FIT_CENTER);
        button.setImageResource(icon);
        button.setContentDescription(label);
        button.setFocusable(true);
        button.setFocusableInTouchMode(true);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(px(size),px(size));
        lp.setMargins(px(7),0,px(7),0);
        button.setLayoutParams(lp);
        android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();
        bg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        bg.setColor(0x2828303a);
        button.setBackground(bg);
        button.setOnFocusChangeListener((v,focused)->{
            bg.setColor(focused ? Color.WHITE : 0x2828303a);
            button.setColorFilter(focused ? 0xff090b0f : Color.WHITE);
        });
        button.setOnClickListener(v->{if(video!=null && ready)run.run();});
        buttons.add(button);
        return button;
    }

    private void focusControl(int index) {
        selected=Math.max(0,Math.min(buttons.size()-1,index));
        buttons.get(selected).requestFocus();
        scheduleHide();
    }

    private void scheduleHide() {
        bar.removeCallbacks(hide);
        if (video.isPlaying() && (soundMenu==null || !soundMenu.isShowing()))
            bar.postDelayed(hide,6200);
    }

    private final Runnable refreshTime=new Runnable() {
        @Override public void run() {
            if (video==null || !ready || controls.getVisibility()!=View.VISIBLE) return;
            updateTime(video.getCurrentPosition());
            if (video.isPlaying()) video.postDelayed(this,1000);
        }
    };

    private void updateTime(int position) {
        int duration=video.getDuration();
        timeline.setMax(Math.max(1,duration));
        timeline.setProgress(position);
        clock.setText(time(position)+" / "+(duration>0 ? time(duration) : "LIVE"));
    }

    private void captionOffset(int pixels) {
        FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)captions.getLayoutParams();
        if (lp.bottomMargin==px(pixels)) return;
        lp.bottomMargin=px(pixels);
        captions.setLayoutParams(lp);
    }

    private void status(int position) {
        captionOffset(190);
        boolean opening=controls.getVisibility()!=View.VISIBLE;
        bar.setVisibility(View.VISIBLE);
        controls.setVisibility(View.VISIBLE);
        timeline.setVisibility(View.VISIBLE);
        action.setImageResource(video.isPlaying() ? R.drawable.pause : R.drawable.play);
        action.setContentDescription(video.isPlaying() ? "Pause" : "Play");
        bar.setSingleLine();
        bar.setEllipsize(android.text.TextUtils.TruncateAt.END);
        bar.setText(title);
        updateTime(position);
        video.removeCallbacks(refreshTime);
        if (video.isPlaying()) video.postDelayed(refreshTime,1000);
        if (opening) focusControl(2);
        scheduleHide();
    }

    private void togglePlayback() {
        if (video.isPlaying()) {
            video.removeCallbacks(monitor);
            video.pause();
            save();
            video.removeCallbacks(checkpoint);
        } else {
            video.start();
            if (!versions.isEmpty()) video.postDelayed(monitor,2000);
            video.removeCallbacks(checkpoint);
            video.postDelayed(checkpoint,30000);
        }
        status(video.getCurrentPosition());
    }

    private void seekBy(int delta) {
        if (video.getDuration()<=0) {
            Toast.makeText(this,"Seeking unavailable for this stream",Toast.LENGTH_SHORT).show();
            return;
        }
        int position=Math.max(0,Math.min(video.getDuration()-1000,video.getCurrentPosition()+delta));
        video.seekTo(position);
        status(position);
    }

    private void save() {
        if (!ready || bookmark == null) return;
        int ms = video.getCurrentPosition();
        if (ms > 0) getPreferences(0).edit().putInt(bookmark, ms).apply();
    }

    private void release() {
        if (video == null) return;
        save();
        video.removeCallbacks(monitor);
        if (buffer != null) { buffer.close(); buffer = null; }
        ready = false;
        video.removeCallbacks(checkpoint);
        video.removeCallbacks(refreshTime);
        bar.removeCallbacks(hide);
        player = null;
        if (soundMenu != null) {
            soundMenu.dismiss();
            soundMenu = null;
        }
        video.stopPlayback();
        video = null;
        controls = null;
        action=null;
        buttons.clear();
        clock=null;
        bar = null;
        captions = null;
        timeline = null;
    }

    // HiSilicon can report timed text under the subtitle type. Never
    // deselect a stale index after switching tracks on the same decoder.
    private void chooseTrack(MediaPlayer mp, TrackInfo[] tracks, int index) {
        int type = tracks[index].getTrackType();
        boolean audio = type == TrackInfo.MEDIA_TRACK_TYPE_AUDIO;
        if (!audio && chosenCaption >= 0 && chosenCaption < tracks.length &&
                tracks[chosenCaption].getTrackType() != type) {
            mp.deselectTrack(chosenCaption);
            chosenCaption = -1;
        }
        mp.selectTrack(index);
        if (!audio) {
            captions.setText("");
            chosenCaption = index;
        }
        if (bookmark != null) getPreferences(0).edit()
            .putString((audio ? "audio." : "cc.") + bookmark,index + "/" + type + "/" + tracks[index].getLanguage()).apply();
    }

    private void restoreTracks(MediaPlayer mp) {
        if (bookmark == null) return;
        try {
            TrackInfo[] tracks = mp.getTrackInfo();
            for (int i = 0; i < tracks.length; i++) {
                int type = tracks[i].getTrackType();
                String key = (type == TrackInfo.MEDIA_TRACK_TYPE_AUDIO ? "audio." : "cc.") + bookmark;
                String expected = i + "/" + type + "/" + tracks[i].getLanguage();
                if (expected.equals(getPreferences(0).getString(key,""))) chooseTrack(mp,tracks,i);
            }
        } catch (RuntimeException unavailable) {
            android.util.Log.w("BingeWatch","Saved track unavailable");
        }
    }

    private void choices(String heading,List<String> labels,int active,java.util.function.IntConsumer onSelect) {
        if (video==null) return;
        bar.removeCallbacks(hide);
        VideoView owner=video;
        int index=heading.equals("Audio language")?4:heading.equals("Subtitles")?5:6;
        if(ready) {
            status(video.getCurrentPosition());
            focusControl(index);
            bar.removeCallbacks(hide);
        }
        View anchor=ready?buttons.get(index):bar;
        Runnable open=()->{
            if(video!=owner || !anchor.isAttachedToWindow())return;
            soundMenu=ChoicePanel.show(anchor,true,heading,labels,active,i->{
                if(video!=owner)return;
                try {onSelect.accept(i);}
                catch(RuntimeException unsupported) {
                    Toast.makeText(this,"This stream does not support that option",Toast.LENGTH_SHORT).show();
                }
            },()->{
                soundMenu=null;
                if(video==owner && ready)focusControl(index);
            });
        };
        if(anchor.getWidth()==0 || anchor.isLayoutRequested())anchor.post(open);
        else open.run();
    }

    private void quality() {
        if (versions.isEmpty()) {
            if (ready) Toast.makeText(this,player.getVideoWidth()+" × "+player.getVideoHeight()+
                "   ·   Only one version available",Toast.LENGTH_SHORT).show();
            return;
        }
        int active=-1;
        List<String> labels=new ArrayList<>();
        for (OpenFilms.Edition file:versions) {
            if (file.url.equals(source)) active=labels.size();
            labels.add(file.label.replaceFirst("^S[0-9]+E[0-9]+ +· +",""));
        }
        labels.add(direct ? "Retry with buffer" : "Retry direct stream");
        choices("Quality   ·   "+(direct ? "Direct" : "Buffered"),labels,active,i -> {
            if (i==versions.size()) {
                direct=!direct;
                getPreferences(0).edit().putBoolean("direct",direct).apply();
                play(source,title,bookmark);
            } else if (failed || !versions.get(i).url.equals(source)) play(versions.get(i).url,title,bookmark);
        });
    }

    private void tracks(boolean audio) {
        if (!ready || player==null) return;
        MediaPlayer current=player;
        List<String> labels=new ArrayList<>();
        List<Integer> indices=new ArrayList<>();
        int active=-1;
        if (!audio) {labels.add("Off"); indices.add(-1); active=0;}
        try {
            TrackInfo[] tracks=current.getTrackInfo();
            for (int i=0;i<tracks.length;i++) {
                int type=tracks[i].getTrackType();
                if (audio ? type!=TrackInfo.MEDIA_TRACK_TYPE_AUDIO :
                    type!=TrackInfo.MEDIA_TRACK_TYPE_SUBTITLE && type!=TrackInfo.MEDIA_TRACK_TYPE_TIMEDTEXT) continue;
                String name=i==sidecarTrack && !audio ? "External SRT" : languageName(tracks[i].getLanguage());
                boolean isActive=!audio && chosenCaption>=0 ? chosenCaption==i : current.getSelectedTrack(type)==i;
                if (isActive) active=indices.size();
                indices.add(i);
                labels.add(name+"     ·     Track "+(i+1));
            }
            if (indices.size()==(audio ? 0 : 1)) {
                Toast.makeText(this,audio ? "No selectable audio tracks" : "No subtitles in this version",Toast.LENGTH_SHORT).show();
                return;
            }
            int previous=active;
            choices(audio ? "Audio language" : "Subtitles",labels,active,i -> {
                if (current!=player || i==previous) return;
                if (indices.get(i)<0) {
                    if (previous>0) current.deselectTrack(indices.get(previous));
                    chosenCaption=-1;
                    captions.setText("");
                    if (bookmark!=null) getPreferences(0).edit().remove("cc."+bookmark).apply();
                } else chooseTrack(current,tracks,indices.get(i));
            });
        } catch (RuntimeException ignored) {
            Toast.makeText(this,"Track list unavailable",Toast.LENGTH_SHORT).show();
        }
    }

    private void options() {
        if (!ready || player==null) {quality(); return;}
        choices("Playback",Arrays.asList("Audio language","Subtitles","Subtitle size",
            "Quality & connection","Player volume   ·   "+Math.round(gain*100)+"%",
            "Start over","Exit to library"),-1,i -> {
                switch (i) {
                    case 0: tracks(true); break;
                    case 1: tracks(false); break;
                    case 2:
                        choices("Subtitle size",Arrays.asList("Small","Medium","Large","Extra large"),
                            getPreferences(0).getInt("captionSize",1),size -> {
                                getPreferences(0).edit().putInt("captionSize",size).apply();
                                captions.setTextSize(17+size*4);
                            });
                        break;
                    case 3: quality(); break;
                    case 4:
                        choices("Player volume",Arrays.asList("100%","75%","50%","25%","Mute"),
                            Math.round((1-gain)*4),level -> {
                                float next=1-level/4f;
                                player.setVolume(next,next);
                                gain=next;
                            });
                        break;
                    case 5:
                        choices("Start from the beginning?",Arrays.asList("Keep watching","Start over"),-1,answer -> {
                            if (answer==1) {
                                video.seekTo(0);
                                if (bookmark!=null) getPreferences(0).edit().remove(bookmark).apply();
                                status(0);
                            }
                        });
                        break;
                    case 6: returnToList(); break;
                }
            });
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (video==null) return (shelf!=null && shelf.typing(event)) || super.dispatchKeyEvent(event);
        int key=event.getKeyCode();
        boolean press=event.getAction()==KeyEvent.ACTION_DOWN && event.getRepeatCount()==0;
        switch (key) {
            case KeyEvent.KEYCODE_MENU:
            case KeyEvent.KEYCODE_SETTINGS:
            case KeyEvent.KEYCODE_INFO:
                if (press) options();
                return true;
            case KeyEvent.KEYCODE_CAPTIONS:
            case KeyEvent.KEYCODE_MEDIA_AUDIO_TRACK:
                if (press) tracks(key==KeyEvent.KEYCODE_MEDIA_AUDIO_TRACK);
                return true;
            case KeyEvent.KEYCODE_MEDIA_STOP:
                if (press) returnToList();
                return true;
            case KeyEvent.KEYCODE_MEDIA_PLAY:
            case KeyEvent.KEYCODE_MEDIA_PAUSE:
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                if (press && ready && (key==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE ||
                    (key==KeyEvent.KEYCODE_MEDIA_PLAY)!=video.isPlaying())) togglePlayback();
                return true;
            case KeyEvent.KEYCODE_MEDIA_REWIND:
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                if (press && ready) seekBy(key==KeyEvent.KEYCODE_MEDIA_REWIND ? -10000 : 10000);
                return true;
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (!press) return true;
                boolean ok=key==KeyEvent.KEYCODE_ENTER || key==KeyEvent.KEYCODE_DPAD_CENTER;
                if (!ready) {
                    if (failed && ok) play(source,title,bookmark);
                } else if (controls.getVisibility()!=View.VISIBLE) status(video.getCurrentPosition());
                else if (ok) buttons.get(selected).performClick();
                else if (key==KeyEvent.KEYCODE_DPAD_LEFT) focusControl(selected-1);
                else if (key==KeyEvent.KEYCODE_DPAD_RIGHT) focusControl(selected+1);
                else focusControl(key==KeyEvent.KEYCODE_DPAD_UP ? 2 : 4);
                return true;
            default: return super.dispatchKeyEvent(event);
        }
    }

    private void returnToList() {
        versions = Collections.emptyList();
        release();
        menu();
        if (previousQuery != null) shelf.search(previousQuery,1);
        previousQuery = null;
    }

    @Override public boolean onKeyUp(int code, KeyEvent event) {
        if (code != KeyEvent.KEYCODE_BACK || android.os.Build.VERSION.SDK_INT >= 33)
            return super.onKeyUp(code,event);
        if (!event.isCanceled()) back();
        return true;
    }

    private void back() {
        if (video!=null && ready && controls.getVisibility()==View.VISIBLE) {bar.removeCallbacks(hide);hide.run();}
        else if (video != null) returnToList();
        else if (shelf!=null && shelf.dismissSearch()) return;
        else if (shelf != null && shelf.secondary()) home();
        else finish();
    }

    @Override protected void onDestroy() {
        generation++;
        if (shelf != null) shelf.close();
        feeds.shutdownNow();
        worker.shutdownNow();
        release();
        super.onDestroy();
    }

    @Override protected void onPause() {
        if (video != null) returnToList();
        else generation++;
        super.onPause();
    }
}
