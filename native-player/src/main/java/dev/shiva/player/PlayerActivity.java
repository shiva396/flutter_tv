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
    private int generation;
    String lastChoice;
    private MediaPlayer player;
    private boolean failed;
    private AlertDialog soundMenu;
    private static final String SINGULARITY = "1ba07bbb-1456-4293-99a6-833fa450eda0";

    private File localFilm(String id) {
        File dir = getExternalFilesDir(Environment.DIRECTORY_MOVIES);
        if (dir == null) return null;
        File file = new File(dir, id + ".mp4");
        return file.isFile() && file.length() > 0 ? file : null;
    }
    private float gain = 1;
    private VideoView video;
    private TextView bar;
    private ProgressBar timeline;
    private TextView captions;
    private boolean ready;
    private Uri source;
    private String title;
    private String bookmark;
    private final Runnable hide = () -> {
        bar.setVisibility(View.GONE);
        timeline.setVisibility(View.GONE);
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
        Toast.makeText(this,add ? "Added to My list" : "Removed from My list",Toast.LENGTH_SHORT).show();
    }

    private List<OpenFilms> filtered(List<OpenFilms> films, boolean pins) {
        List<OpenFilms> matches = new ArrayList<>();
        for (OpenFilms film : films) if (pins ? isSaved(film) : position(film)>0) matches.add(film);
        for (String key : getPreferences(0).getAll().keySet()) {
            if (!key.startsWith("archive.ia-")) continue;
            String id = key.substring(8);
            OpenFilms film = new OpenFilms(id,getPreferences(0).getString(key,"Film"),"Internet Archive",id.substring(3),null);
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

    void open(OpenFilms film) {
        lastChoice = film.id;
        remember(film);
        int request = ++generation;
        worker.execute(() -> {
            try {
                File file = film.id.indexOf('-') == 8 && film.id.length() == 36 ? localFilm(film.id) : null;
                Uri uri = file == null ? film.resolve() : Uri.fromFile(file);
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
        if (shelf != null) shelf.close();
        shelf = null;
        failed = false;
        source = uri;
        title = name;
        bookmark = key;
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        VideoView view = new VideoView(this);
        video = view;
        root.addView(view, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        captions = text("", 21);
        captions.setGravity(Gravity.CENTER);
        captions.setShadowLayer(4,1,1,Color.BLACK);
        FrameLayout.LayoutParams subtitle = new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);
        subtitle.bottomMargin = 94;
        root.addView(captions,subtitle);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        timeline = new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        timeline.setProgressTintList(android.content.res.ColorStateList.valueOf(0xffff3452));
        timeline.setVisibility(View.GONE);
        panel.addView(timeline,-1,10);
        bar = text("Loading  ·  " + name, 18);
        bar.setMaxLines(3);
        bar.setBackgroundColor(0xde031510);
        panel.addView(bar,-1,-2);
        root.addView(panel,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
        setContentView(root);
        view.setOnErrorListener((mp, what, extra) -> {
            if (video == view) {
                android.util.Log.w("BingeWatch", "Playback error " + what + "/" + extra);
                ready = false;
                failed = true;
                view.removeCallbacks(checkpoint);
                bar.removeCallbacks(hide);
                bar.setVisibility(View.VISIBLE);
                bar.setText("Unable to play   ·   OK to retry   ·   Back for films");
            }
            return true;
        });
        view.setOnPreparedListener(mp -> {
            if (video != view) return;
            ready = true;
            player = mp;
            mp.setOnTimedTextListener((sender, cue) -> {
                if (player == sender) captions.setText(cue == null ? "" : cue.getText());
            });
            mp.setVolume(gain, gain);
            int position = key == null ? 0 : getPreferences(0).getInt(key, 0);
            if (position > 0 && position < mp.getDuration()) view.seekTo(position);
            android.util.Log.i("BingeWatch", "Ready ms=" + mp.getDuration() + " resume=" + position);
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
        view.setVideoURI(uri);
        view.requestFocus();
    }

    private String time(int ms) {
        return String.format(Locale.ROOT, "%d:%02d", ms / 60000, ms / 1000 % 60);
    }

    private void status(int position) {
        bar.removeCallbacks(hide);
        bar.setVisibility(View.VISIBLE);
        timeline.setMax(Math.max(1,video.getDuration()));
        timeline.setProgress(position);
        timeline.setVisibility(View.VISIBLE);
        bar.setText(title + "     " + time(position) + " / " + time(video.getDuration()) +
            (video.isPlaying() ? "     OK  Pause     ◀  10s  ▶     ▲▼  5 min     Menu  Audio"
                               : "     OK  Play     ▼  Sound & captions"));
        if (video.isPlaying()) bar.postDelayed(hide, 3200);
    }

    private void save() {
        if (!ready || bookmark == null) return;
        int ms = video.getCurrentPosition();
        if (ms > 0) getPreferences(0).edit().putInt(bookmark, ms).apply();
    }

    private void release() {
        if (video == null) return;
        save();
        ready = false;
        video.removeCallbacks(checkpoint);
        bar.removeCallbacks(hide);
        player = null;
        if (soundMenu != null) {
            soundMenu.dismiss();
            soundMenu = null;
        }
        video.stopPlayback();
        video = null;
        bar = null;
        captions = null;
        timeline = null;
    }

    private void options() {
        if (!ready || player == null) return;
        final MediaPlayer current = player;
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        try {
            TrackInfo[] tracks = current.getTrackInfo();
            for (int i = 0; i < tracks.length; i++) {
                int type = tracks[i].getTrackType();
                if (type != TrackInfo.MEDIA_TRACK_TYPE_AUDIO &&
                        type != TrackInfo.MEDIA_TRACK_TYPE_SUBTITLE &&
                        type != TrackInfo.MEDIA_TRACK_TYPE_TIMEDTEXT) continue;
                int index = i;
                boolean audio = type == TrackInfo.MEDIA_TRACK_TYPE_AUDIO;
                String lang = tracks[i].getLanguage();
                String language = lang == null || lang.equals("und") ? "Original" :
                    Locale.forLanguageTag(lang).getDisplayLanguage(Locale.ENGLISH);
                boolean active = current.getSelectedTrack(type) == index;
                labels.add((active ? "✓  " : "") + (audio ? "Audio" : "Captions") +
                        "   ·   " + language + "   #" + (index + 1));
                actions.add(() -> { if (!active) current.selectTrack(index); });
                if (!audio && active) {
                    labels.add("Captions off");
                    actions.add(() -> { current.deselectTrack(index); captions.setText(""); });
                }
            }
        } catch (RuntimeException ignored) { /* Some TV decoders do not expose tracks. */ }
        for (int percent : new int[]{100, 50, 0}) {
            float value = percent / 100f;
            labels.add((gain == value ? "✓  " : "") + "Player volume   ·   " + percent + "%");
            actions.add(() -> {
                current.setVolume(value, value);
                gain = value;
            });
        }
        labels.add("Play from beginning");
        actions.add(() -> {
            current.seekTo(0);
            if (bookmark != null) getPreferences(0).edit().remove(bookmark).apply();
        });
        soundMenu = new AlertDialog.Builder(this).setTitle("Sound & captions").setItems(
                labels.toArray(new String[0]), (dialog, which) -> {
                    if (current != player || !ready) return;
                    try { actions.get(which).run(); }
                    catch (RuntimeException e) {
                        Toast.makeText(this, "Unsupported by this decoder", Toast.LENGTH_SHORT).show();
                    }
                }).show();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (video == null) return super.dispatchKeyEvent(event);
        int key = event.getKeyCode();
        int delta;
        switch (key) {
            case KeyEvent.KEYCODE_MENU:
            case KeyEvent.KEYCODE_SETTINGS:
            case KeyEvent.KEYCODE_CAPTIONS:
            case KeyEvent.KEYCODE_MEDIA_AUDIO_TRACK:
            case KeyEvent.KEYCODE_INFO:
                if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) options();
                return true;
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                delta = 30000; break;
            case KeyEvent.KEYCODE_MEDIA_REWIND:
                delta = -30000; break;
            case KeyEvent.KEYCODE_MEDIA_STOP:
                if (event.getAction() == KeyEvent.ACTION_DOWN) returnToList();
                return true;
            case KeyEvent.KEYCODE_MEDIA_PLAY:
            case KeyEvent.KEYCODE_MEDIA_PAUSE:
                if (!ready || (key == KeyEvent.KEYCODE_MEDIA_PLAY) == video.isPlaying()) return true;
                delta = 0; break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: delta = 10000; break;
            case KeyEvent.KEYCODE_DPAD_LEFT: delta = -10000; break;
            case KeyEvent.KEYCODE_DPAD_UP: delta = 300000; break;
            case KeyEvent.KEYCODE_DPAD_DOWN: delta = -300000; break;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE: delta = 0; break;
            default: return super.dispatchKeyEvent(event);
        }
        if (event.getAction() != KeyEvent.ACTION_DOWN || event.getRepeatCount() > 0) return true;
        if (ready && delta < 0 && key == KeyEvent.KEYCODE_DPAD_DOWN && !video.isPlaying()) {
            options();
            return true;
        }
        if (!ready) {
            if (failed && delta == 0) play(source, title, bookmark);
            return true;
        }
        int position = video.getCurrentPosition();
        if (delta != 0) {
            position = Math.max(0, Math.min(video.getDuration() - 1000, position + delta));
            video.seekTo(position);
        } else if (video.isPlaying()) {
            video.pause();
            save();
            video.removeCallbacks(checkpoint);
        } else {
            video.start();
            video.removeCallbacks(checkpoint);
            video.postDelayed(checkpoint, 30000);
        }
        status(position);
        return true;
    }

    private void returnToList() {
        release();
        menu();
    }

    @Override public void onBackPressed() {
        if (video != null) returnToList();
        else if (shelf != null && shelf.secondary()) home();
        else finish();
    }

    @Override protected void onDestroy() {
        generation++;
        if (shelf != null) shelf.close();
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
