package dev.shiva.player;

import android.app.AlertDialog;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

/** TV catalog. Thumbnails are bounded and released when the catalog closes. */
final class Shelf {
    private final PlayerActivity host;
    private final float scale;
    private final LinearLayout rows;
    private final TextView heading, summary, hint, search;
    private final ImageView hero;
    private final ExecutorService images = Executors.newFixedThreadPool(2);
    private final LruCache<String, Bitmap> cache = new LruCache<>(14);
    private final Map<String,List<ImageView>> pending = new HashMap<>();
    private final List<OpenFilms> library = new ArrayList<>();
    private String query = "";
    private int page = 1, searchId;
    private boolean closed;
    private static final int RED = 0xffff3452, WHITE = 0xfff6f7fa, MUTED = 0xffb5bac7;

    Shelf(PlayerActivity host, List<OpenFilms> classics, List<OpenFilms> open) {
        this.host = host;
        scale = host.getResources().getDisplayMetrics().widthPixels / 1280f;
        library.addAll(classics);
        rows = column();
        if (open != null) library.addAll(open);
        LinearLayout root = column();
        root.setBackgroundColor(0xff090a0e);
        root.setPadding(px(44),px(16),px(44),0);
        LinearLayout nav = new LinearLayout(host);
        nav.setGravity(Gravity.CENTER_VERTICAL);
        nav.addView(label("BINGE WATCH",31,RED),new LinearLayout.LayoutParams(0,-2,1));
        nav.addView(button("Home", () -> host.home()));
        search = button("Search", this::keyboard);
        nav.addView(search);
        nav.addView(button("My list", () -> {
            query = "";
            searchId++;
            rowsClear();
            List<OpenFilms> saved = host.saved(library);
            row("My list", saved, true);
            if (saved.isEmpty()) rows.addView(label("Press and hold OK on a film to save it here.",22,MUTED));
        }));
        if (new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT).setType("video/*")
                .resolveActivity(host.getPackageManager()) != null) nav.addView(button("Files", host::pickFile));
        root.addView(nav,-1,px(55));
        FrameLayout banner = new FrameLayout(host);
        hero = new ImageView(host);
        hero.setScaleType(ImageView.ScaleType.CENTER_CROP);
        banner.addView(hero,new FrameLayout.LayoutParams(px(640),-1,Gravity.END));
        View shade = new View(host);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xff090a0e,0xff090a0e,0x12090a0e}));
        banner.addView(shade,-1,-1);
        LinearLayout caption = column();
        caption.setGravity(Gravity.CENTER_VERTICAL);
        heading = label("",40,WHITE);
        heading.setMaxLines(2);
        summary = label("",19,MUTED);
        hint = label("",18,WHITE);
        caption.addView(heading);
        caption.addView(summary);
        caption.addView(hint);
        banner.addView(caption,px(730),-1);
        root.addView(banner,-1,px(210));
        ScrollView scroll = new ScrollView(host);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFocusable(false);
        scroll.addView(rows);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        host.setContentView(root);
        List<OpenFilms> progress = host.progress(library);
        if (!progress.isEmpty()) row("Continue watching",progress,false);
        row("Featured",classics,true);
        if (open != null) row("Open films   /   Blender Studio",open,false);
        else rows.addView(loading = label("Loading Blender Studio…",20,MUTED));
        if (open != null) credits();
        if (host.lastChoice != null) {
            View match = rows.findViewWithTag(host.lastChoice);
            if (match != null) match.requestFocus();
        }
    }

    private void credits() {
        rows.addView(label("Internet Archive   /   (CC) Blender Foundation | studio.blender.org   /   Singularity resized · stereo · CC BY-SA",16,MUTED));
    }

    private TextView loading;
    private boolean secondary;
    boolean secondary() { return secondary; }
    void error() { hint.setText("No compatible stream. Choose another film."); }
    void loaded(List<OpenFilms> open) {
        if (closed || loading == null) return;
        if (open == null) {
            loading.setText("Blender offline    ·    Select Home to retry");
            return;
        }
        library.addAll(open);
        if (secondary) return;
        rows.removeView(loading);
        row("Open films   /   Blender Studio",open,false);
        credits();
    }
    private void rowsClear() {
        host.cancelOpen();
        secondary = true;
        rows.removeAllViews();
        hero.setTag(null);
        hero.setImageDrawable(null);
        heading.setText("My list");
        summary.setText("Your saved films");
        hint.setText("Back to browse");
    }
    private int px(int n) { return Math.round(n * scale); }
    private LinearLayout column() {
        LinearLayout box = new LinearLayout(host);
        box.setOrientation(LinearLayout.VERTICAL);
        return box;
    }

    private TextView label(String value, int size, int color) {
        TextView text = new TextView(host);
        text.setText(value);
        text.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(size));
        text.setTextColor(color);
        text.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        text.setMaxLines(1);
        text.setEllipsize(TextUtils.TruncateAt.END);
        text.setPadding(0,px(6),0,px(6));
        return text;
    }

    private TextView button(String title, Runnable run) {
        TextView v = label(title,21,WHITE);
        v.setPadding(px(20),px(9),px(20),px(9));
        v.setGravity(Gravity.CENTER);
        v.setFocusable(true);
        v.setBackgroundColor(0xff171a22);
        v.setOnFocusChangeListener((item,active) -> {
            v.setTextColor(active ? Color.BLACK : WHITE);
            v.setBackgroundColor(active ? WHITE : 0xff171a22);
        });
        v.setOnClickListener(item -> run.run());
        return v;
    }

    private void select(OpenFilms film) {
        heading.setText(film.name);
        summary.setText(film.details);
        int minutes = host.position(film)/60000;
        hint.setText("▶   " + (minutes > 0 ? "Resume at " + minutes + " min" : "Play") +
            (host.isSaved(film) ? "     ✓  My list" : "     +  Hold OK to save"));
        poster(film, hero);
    }

    void row(String title, List<OpenFilms> films, boolean focus) {
        if (films.isEmpty()) return;
        rows.addView(label(title,22,WHITE));
        HorizontalScrollView strip = new HorizontalScrollView(host);
        strip.setFocusable(false);
        strip.setHorizontalScrollBarEnabled(false);
        LinearLayout cards = new LinearLayout(host);
        strip.addView(cards);
        rows.addView(strip,-1,px(163));
        for (OpenFilms film : films) {
            LinearLayout card = column();
            card.setTag(film.id);
            card.setFocusable(true);
            card.setPadding(px(3),px(3),px(3),px(3));
            ImageView image = new ImageView(host);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setBackgroundColor(0xff232734);
            card.addView(image,-1,px(110));
            poster(film,image);
            TextView name = label(film.name,18,WHITE);
            name.setPadding(px(8),px(4),px(8),px(4));
            card.addView(name,-1,px(36));
            card.setBackgroundColor(0xff171922);
            card.setOnFocusChangeListener((v,active) -> {
                card.setBackgroundColor(active ? WHITE : 0xff171922);
                name.setTextColor(active ? Color.BLACK : WHITE);
                if (active) select(film);
            });
            card.setOnClickListener(v -> {
                hint.setText("Opening stream…");
                host.open(film);
            });
            card.setOnLongClickListener(v -> {
                host.toggleSaved(film);
                select(film);
                return true;
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(230),px(152));
            lp.rightMargin = px(13);
            cards.addView(card,lp);
        }
        if (focus) cards.getChildAt(0).requestFocus();
    }

    private void poster(OpenFilms film, ImageView target) {
        String url = film.poster;
        target.setTag(url);
        Bitmap saved = url == null ? null : cache.get(url);
        target.setImageBitmap(saved);
        if (url == null) {
            target.setBackgroundColor(0xff2c1e37);
            return;
        }
        target.setBackgroundColor(0xff171a22);
        if (saved != null || closed) return;
        if (pending.containsKey(url)) {
            pending.get(url).add(target);
            return;
        }
        List<ImageView> views = new ArrayList<>();
        views.add(target);
        pending.put(url,views);
        images.execute(() -> {
            Bitmap bitmap = load(url);
            host.runOnUiThread(() -> {
                if (closed) return;
                pending.remove(url);
                if (bitmap != null) cache.put(url,bitmap);
                for (ImageView view : views)
                    if (url.equals(view.getTag())) view.setImageBitmap(bitmap);
            });
        });
    }

    private Bitmap load(String url) {
        try {
            URLConnection c = new URL(url).openConnection();
            c.setReadTimeout(7000);
            c.setConnectTimeout(5000);
            try (InputStream in = c.getInputStream(); ByteArrayOutputStream buf = new ByteArrayOutputStream()) {
                byte[] chunk = new byte[4096];
                for (int n; (n = in.read(chunk)) != -1;) {
                    if (buf.size()+n > 512000) return null;
                    buf.write(chunk,0,n);
                }
                byte[] bytes = buf.toByteArray();
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
                options.inJustDecodeBounds = false;
                options.inPreferredConfig = Bitmap.Config.RGB_565;
                options.inSampleSize = 1;
                while (Math.max(options.outWidth,options.outHeight)/options.inSampleSize > 400)
                    options.inSampleSize *= 2;
                return BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
            }
        } catch (IOException ignored) { return null; }
    }

    private void keyboard() {
        LinearLayout box = column();
        TextView input = label(query,24,WHITE);
        input.setHint("Enter a title");
        input.setHintTextColor(MUTED);
        box.addView(input);
        AlertDialog dialog = new AlertDialog.Builder(host).setView(box).create();
        for (String letters : new String[]{"ABCDEFGHI","JKLMNOPQR","STUVWXYZ0","123456789"}) {
            LinearLayout line = new LinearLayout(host);
            for (char letter : letters.toCharArray()) {
                line.addView(button(String.valueOf(letter), () -> {
                    if (input.length()<60) input.append(String.valueOf(letter));
                }),new LinearLayout.LayoutParams(0,-2,1));
            }
            box.addView(line);
        }
        LinearLayout actions = new LinearLayout(host);
        actions.addView(button("Space", () -> { if (input.length()<60) input.append(" "); }));
        actions.addView(button("Delete", () -> {
            if (input.length()>0) input.setText(input.getText().subSequence(0,input.length()-1));
        }));
        actions.addView(button("Clear", () -> input.setText("")));
        actions.addView(button("Search", () -> {
            dialog.dismiss();
            search(input.getText().toString().trim(),1);
        }));
        box.addView(actions);
        dialog.show();
        dialog.getWindow().setLayout(px(780),-2);
    }

    void search(String title, int number) {
        if (title.isEmpty()) {host.home();return;}
        query = title;
        page = number;
        int token = ++searchId;
        rowsClear();
        heading.setText(title);
        summary.setText("Searching Internet Archive…");
        hint.setText("Back to browse");
        hero.setTag(null);
        hero.setImageDrawable(null);
        List<OpenFilms> matches = new ArrayList<>();
        for (OpenFilms film : library)
            if (film.name.toUpperCase(Locale.ROOT).contains(title)) matches.add(film);
        row("Library",matches,true);
        host.worker.execute(() -> {
            List<OpenFilms> found;
            try { found = OpenFilms.search(title,number); }
            catch (Exception e) {
                host.runOnUiThread(() -> {
                    if (!closed && searchId == token) {
                        rows.addView(label("Archive unavailable. Search again to retry.",20,MUTED));
                        if (matches.isEmpty()) summary.setText("Search unavailable");
                    }
                });
                return;
            }
            host.runOnUiThread(() -> {
                if (closed || searchId != token) return;
                if (found.isEmpty()) {
                    rows.addView(label("No eligible Archive matches on this page.",20,MUTED));
                    if (matches.isEmpty()) summary.setText("Try another title");
                }
                row("Internet Archive   /   Page " + page,found,matches.isEmpty());
                LinearLayout paging = new LinearLayout(host);
                if (page>1) paging.addView(button("Previous", () -> search(title,number-1)));
                if (!found.isEmpty()) paging.addView(button("Next page", () -> search(title,number+1)));
                rows.addView(paging);
            });
        });
    }

    void close() {
        closed = true;
        images.shutdownNow();
        cache.evictAll();
    }
}
