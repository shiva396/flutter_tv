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
    private final LinearLayout chips;
    private final ExecutorService images = Executors.newFixedThreadPool(2);
    private final LruCache<String, Bitmap> cache = new LruCache<>(14);
    private final Map<String,List<ImageView>> pending = new HashMap<>();
    private final List<OpenFilms> library = new ArrayList<>();
    private String query = "";
    private CatalogMatch.Evidence evidence=CatalogMatch.Evidence.ALL;
    private final TextView readyFilter;
    private int page = 1, searchId;
    private volatile boolean closed;
    private final ExecutorService discovery = Executors.newFixedThreadPool(2);
    private final List<Future<?>> lookups = new ArrayList<>();
    private static final int RED = 0xffff3452, WHITE = 0xfff6f7fa, MUTED = 0xffb5bac7;

    private Browse index;
    private final LinearLayout nav, body;
    private final FrameLayout banner;
    private final TextView eyebrow, dots, movies, series, genres, language;
    private final ScrollView scroll;
    private List<OpenFilms> features=Collections.emptyList();
    private int slide;
    private String type="", genre="", audio="";
    private LinearLayout keypad;
    private final FrameLayout stage;
    private final ExecutorService covers=Executors.newSingleThreadExecutor();
    private volatile String requestedCover;
    private Runnable artwork;
    private View firstCard;
    private static final int BG=0xff080b11;

    Shelf(PlayerActivity host, List<OpenFilms> classics, List<OpenFilms> open) {
        this.host = host;
        scale = PlayerActivity.uiScale(host);
        library.addAll(classics);
        library.addAll(Channels.TAMIL);
        library.addAll(Channels.HINDI);
        library.addAll(Channels.WORLD);
        if (open!=null) library.addAll(open);
        LinearLayout root=column();
        root.setBackgroundColor(BG);
        nav=new LinearLayout(host);
        nav.setPadding(px(48),0,px(42),0);
        nav.setGravity(Gravity.CENTER_VERTICAL);
        TextView brand=label("BINGE WATCH",30,RED);
        brand.setTypeface(Typeface.create("sans-serif-condensed",Typeface.BOLD));
        brand.setLetterSpacing(.035f);
        nav.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
        movies=button("Movies",()->filterType("Movies"));
        series=button("Series",()->filterType("Series"));
        genres=button("Genres  ▾",()->filterBy(true));
        language=button("Audio  ▾",()->filterBy(false));
        readyFilter=button("Ready  ▾",this::readyMenu);
        readyFilter.setContentDescription("Ready to watch");
        search=button("",this::keyboard);
        search.setContentDescription("Search");
        search.setPadding(px(12),0,px(12),0);
        search.setCompoundDrawablesWithIntrinsicBounds(R.drawable.search,0,0,0);
        for (TextView item:new TextView[]{movies,series,genres,language,readyFilter,search,button("My list",this::myList)}) nav.addView(item);
        root.addView(nav,-1,px(76));
        body=column();
        root.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        banner=new FrameLayout(host);
        banner.setFocusable(true);
        hero=new ImageView(host);
        hero.setScaleType(ImageView.ScaleType.CENTER_CROP);
        banner.addView(hero,new FrameLayout.LayoutParams(px(865),-1,Gravity.END));
        shade(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{BG,BG,0xf0080b11,0x8c080b11,0x04080b11,0x18080b11});
        shade(GradientDrawable.Orientation.BOTTOM_TOP,new int[]{BG,0x13080b11,0x00080b11,0x00080b11});
        LinearLayout caption=column();
        caption.setGravity(Gravity.CENTER_VERTICAL);
        caption.setPadding(px(50),0,0,0);
        eyebrow=label("RECENTLY ADDED",15,0xffff637b);
        eyebrow.setLetterSpacing(.16f);
        heading=label("Binge Watch",42,WHITE);
        heading.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
        heading.setMaxLines(2);
        heading.setPadding(0,0,0,0);
        summary=label("",18,0xffe2e6ef);
        summary.setMaxLines(2);
        hint=label("",17,MUTED);
        hint.setMaxLines(2);
        dots=label("",17,WHITE);
        for (TextView part:new TextView[]{eyebrow,heading,summary,hint,dots}) caption.addView(part,-1,-2);
        chips=new LinearLayout(host);
        chips.setVisibility(View.GONE);
        caption.addView(chips,3,new LinearLayout.LayoutParams(-1,px(36)));
        banner.addView(caption,px(628),-1);
        banner.setOnFocusChangeListener((v,f)->{
            if (f && !features.isEmpty()) showSlide(slide);
            dots.setTextColor(f ? WHITE : MUTED);
        });
        banner.setOnClickListener(v->{if(!features.isEmpty())activate(features.get(slide));});
        banner.setOnLongClickListener(v->{if(!features.isEmpty())host.toggleSaved(features.get(slide));return true;});
        banner.setOnKeyListener((v,k,e)->{
            if(k==KeyEvent.KEYCODE_DPAD_DOWN && firstCard!=null) {
                if(e.getAction()==0)firstCard.requestFocus();
                return true;
            }
            if(features.isEmpty() || (k!=KeyEvent.KEYCODE_DPAD_LEFT && k!=KeyEvent.KEYCODE_DPAD_RIGHT))return false;
            if(e.getAction()==0 && e.getRepeatCount()==0)
                showSlide((slide+(k==KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : features.size()-1))%features.size());
            return true;
        });
        body.addView(banner,-1,px(293));
        rows=column();
        rows.setPadding(px(48),0,0,px(36));
        scroll=new ScrollView(host) {
            @Override protected int computeScrollDeltaToGetChildRectOnScreen(Rect rect) {
                Rect padded=new Rect(rect);
                padded.bottom+=px(26);
                return super.computeScrollDeltaToGetChildRectOnScreen(padded);
            }
        };
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFocusable(false);
        scroll.addView(rows);
        body.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        stage=new FrameLayout(host);
        stage.addView(root,-1,-1);
        host.setContentView(stage);
        banner.requestFocus();
        discovery.execute(()->{
            Browse data=new Browse(host);
            host.runOnUiThread(()->{
                if (closed) return;
                index=data;
                if (!secondary) {
                    boolean initial=!nav.hasFocus() && keypad==null;
                    browse(0);
                    if(initial && !features.isEmpty())banner.requestFocus();
                }
            });
        });
    }

    private void shade(GradientDrawable.Orientation direction,int[] colors) {
        View overlay=new View(host);
        overlay.setBackground(new GradientDrawable(direction,colors));
        banner.addView(overlay,-1,-1);
    }

    private void myList() {
        query="";
        searchId++;
        rowsClear();
        heading.setText("My list");
        List<OpenFilms> saved=host.saved(library);
        row("Saved titles",saved,true);
        if (saved.isEmpty()) summary.setText("Hold OK on a title to add it here.");
    }

    private void filterType(String next) {
        if(index==null)return;
        type=next.equals(type)?"":next;
        browse(0);
    }

    private void filterBy(boolean byGenre) {
        if(index==null)return;
        List<String> options=new ArrayList<>(byGenre?index.genres:index.languages);
        options.add(0,byGenre?"All genres":"All languages");
        String selected=byGenre?genre:audio;
        ChoicePanel.show(byGenre?genres:language,false,byGenre?"Genre":"Audio language",
            options,Math.max(0,options.indexOf(selected)),i->{
                String choice=i==0?"":options.get(i);
                if(byGenre)genre=choice;else audio=choice;
                browse(0);
            },()->{});
    }

    private void browse(int offset) {
        if(index==null)return;
        boolean focus=banner.hasFocus() || rows.hasFocus();
        query="";
        searchId++;
        rowsClear();
        secondary=!(type+genre+audio).isEmpty();
        genres.setText((genre.isEmpty()?"Genres":genre)+"  ▾");
        language.setText((audio.isEmpty()?"Audio":audio)+"  ▾");
        movies.setText(type.equals("Movies")?"✓  Movies":"Movies");
        series.setText(type.equals("Series")?"✓  Series":"Series");
        List<OpenFilms> titles=new ArrayList<>(), films=new ArrayList<>(), shows=new ArrayList<>();
        for (Browse.Entry entry:index.titles) {
            if(!type.isEmpty() && entry.series()!=type.equals("Series"))continue;
            if(!genre.isEmpty() && !entry.genres.contains(genre))continue;
            List<Browse.Edition> editions=entry.matching(audio);
            if(editions.isEmpty())continue;
            OpenFilms card=entry.card(editions.get(0));
            titles.add(card);
            (entry.series()?shows:films).add(card);
        }
        if(secondary && audio.isEmpty() && !type.equals("Series")) {
            for(List<OpenFilms> group:index.collections.values())for(OpenFilms film:group)
                if(Discovery.isTitle(film) && (genre.isEmpty() || film.tags.contains("#"+genre)))titles.add(film);
        }
        List<OpenFilms> picks=secondary?titles:films;
        if(!secondary && picks.isEmpty() && !index.collections.isEmpty())
            picks=index.collections.values().iterator().next();
        features=picks.subList(0,Math.min(6,picks.size()));
        banner.setFocusable(!features.isEmpty());
        banner.getLayoutParams().height=px(secondary?235:293);
        banner.requestLayout();
        if(!features.isEmpty()) {
            showSlide(0);
            if(focus && offset==0 && keypad==null)banner.requestFocus();
        } else {
            heading.setText(secondary?"No matching titles":"Your library");
            summary.setText(secondary?"Try another genre or audio language.":"Browse your apps and streams below.");
        }
        if(secondary) {
            int end=Math.min(offset+15,titles.size());
            for(int i=offset;i<end;i+=5) row(i==offset?
                (type.isEmpty()?"Browse":type)+"   ·   "+titles.size()+" titles":"",titles.subList(i,Math.min(i+5,end)),i==offset && offset>0);
            LinearLayout pages=new LinearLayout(host);
            if(offset>0)pages.addView(button("Previous",()->browse(offset-15)));
            if(end<titles.size())pages.addView(button("Next",()->browse(end)));
            pages.addView(button("Clear filters",host::home));
            rows.addView(pages);
            return;
        }
        row("Recently added movies",films.subList(Math.min(1,films.size()),Math.min(11,films.size())),false);
        row("Series",shows.subList(0,Math.min(10,shows.size())),false);
        row("Continue watching",host.progress(library),false);
        for(Map.Entry<String,List<OpenFilms>> group:index.collections.entrySet())
            row(group.getKey(),group.getValue(),false);
        List<OpenFilms> local=new ArrayList<>();
        for(OpenFilms f:library) if(!f.id.startsWith("yt-"))local.add(f);
        row("Library",local,false);
        row("Tamil",Channels.TAMIL,false);
        row("Hindi",Channels.HINDI,false);
        row("World cinema & animation",Channels.WORLD,false);
        if(new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT).setType("video/*")
            .resolveActivity(host.getPackageManager())!=null)rows.addView(button("Open file",host::pickFile));
        credits();
    }

    private void showSlide(int i) {
        slide=i;
        select(features.get(i));
        chips.setVisibility(View.GONE);
        summary.setText(features.get(i).details);
        hint.setMaxLines(2);
        eyebrow.setText(secondary || Discovery.isTitle(features.get(i))?"FEATURED":"RECENTLY ADDED");
        android.text.SpannableStringBuilder indicators=new android.text.SpannableStringBuilder("‹    ");
        for(int n=0;n<features.size();n++) {
            int start=indicators.length();
            indicators.append(n==i?"━":"●");
            indicators.setSpan(new android.text.style.ForegroundColorSpan(n==i?RED:0xff77808c),start,start+1,0);
            indicators.append("  ");
        }
        dots.setText(indicators.append("  ›"));
        dots.setVisibility(View.VISIBLE);
    }

    private void activate(OpenFilms film) {
        if(film.entry==null || !film.entry.series()) {host.open(film);return;}
        Map<Integer,List<Browse.Edition>> seasons=new TreeMap<>();
        for(Browse.Edition file:film.entry.matching(audio)) {
            int n=Integer.parseInt(file.episode.substring(1,file.episode.indexOf('E')));
            seasons.computeIfAbsent(n,k->new ArrayList<>()).add(file);
        }
        List<Integer> keys=new ArrayList<>(seasons.keySet());
        String[] names=new String[keys.size()];
        for(int i=0;i<keys.size();i++) {
            int count=seasons.get(keys.get(i)).size();
            names[i]="Season "+keys.get(i)+"    ·    "+count+(count==1?" episode":" episodes");
        }
        new AlertDialog.Builder(host).setTitle(film.entry.title).setItems(names,(d,i)->{
            List<Browse.Edition> items=seasons.get(keys.get(i));
            String[] labels=new String[items.size()];
            for(int j=0;j<labels.length;j++){
                Browse.Edition file=items.get(j);
                labels[j]=file.episode+"     "+file.minutes+" min     "+String.join(", ",file.languages);
            }
            new AlertDialog.Builder(host).setTitle(film.entry.title+"   /   Season "+keys.get(i))
                .setItems(labels,(dialog,j)->host.open(film.entry.card(items.get(j)))).show();
        }).show();
    }

    void updates(List<OpenFilms> result) {
        if (closed) return;
        List<OpenFilms> fresh = new ArrayList<>();
        for (OpenFilms item : result) {
            if (library.stream().anyMatch(f -> f.id.equals(item.id))) continue;
            library.add(item);
            fresh.add(item);
        }
        android.util.Log.i("BingeWatch","New uploads: " + fresh.size());
        if (!secondary && index!=null) row("New uploads   /   Films & episodes",fresh,false);
    }

    private void credits() {
        rows.addView(label("Internet Archive   /   (CC) Blender Foundation | studio.blender.org   /   Singularity resized · stereo · CC BY-SA",16,MUTED));
    }

    private boolean secondary;
    String activeQuery() { return secondary && !query.isEmpty() ? query : null; }
    boolean secondary() { return secondary || keypad!=null; }
    void message(String text) { hint.setText(text); }
    void error() { hint.setText("No compatible stream. Choose another film."); }
    void loaded(List<OpenFilms> open) {
        if (!closed && open!=null) library.addAll(open);
    }
    private void rowsClear() {
        host.cancelOpen();
        for (Future<?> lookup : lookups) lookup.cancel(true);
        lookups.clear();
        secondary = true;
        firstCard=null;
        rows.removeAllViews();
        if(artwork!=null)hero.removeCallbacks(artwork);
        hero.setTag(null);
        hero.setImageDrawable(null);
        features=Collections.emptyList();
        banner.setFocusable(false);
        banner.getLayoutParams().height=px(220);
        banner.requestLayout();
        scroll.scrollTo(0,0);
        dots.setVisibility(View.GONE);
        chips.setVisibility(View.GONE);
        eyebrow.setText("");
        heading.setText("");
        summary.setText("");
        hint.setText("");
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

    private LinearLayout.LayoutParams buttonParams() {
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,px(45));
        lp.setMargins(px(6),0,px(6),0);
        return lp;
    }

    private TextView button(String title, Runnable run) {
        TextView v = label(title,18,WHITE);
        v.setLayoutParams(buttonParams());
        v.setPadding(px(17),0,px(17),0);
        v.setGravity(Gravity.CENTER);
        v.setFocusable(true);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(px(24));
        bg.setColor(0xff171a22);
        v.setBackground(bg);
        v.setOnFocusChangeListener((item,active) -> {
            v.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(active ? Color.BLACK : WHITE));
            v.setTextColor(active ? Color.BLACK : WHITE);
            bg.setColor(active ? WHITE : 0xff171a22);
        });
        v.setOnClickListener(item -> run.run());
        return v;
    }

    private void select(OpenFilms film) {
        Browse.Entry entry=film.entry;
        dots.setVisibility(View.GONE);
        eyebrow.setText(Discovery.isTitle(film)?"DISCOVER":entry==null ? "BINGE WATCH" : entry.series()?"SERIES":"MOVIE");
        String name=entry==null?film.name:entry.title;
        heading.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(name.length()>37?32:42));
        heading.setText(name);
        summary.setText(film.id.startsWith("stream:")?"":film.details);
        chips.removeAllViews();
        chips.setVisibility(film.tags.isEmpty()?View.GONE:View.VISIBLE);
        if(!film.tags.isEmpty()) {
            if(entry!=null)summary.setText(entry.year+(film.runtime.isEmpty()?"":"    •    "+film.runtime)
                +(entry.series()?"    •    "+entry.files.size()+" episodes":""));
            for(String tag:film.tags) {
                TextView chip=label(tag,15,tag.startsWith("#")?WHITE:0xffff99ab);
                chip.setPadding(px(11),0,px(11),0);
                chip.setGravity(Gravity.CENTER);
                GradientDrawable shape=new GradientDrawable();
                shape.setColor(0xff232732);
                shape.setCornerRadius(px(14));
                chip.setBackground(shape);
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,px(29));
                lp.rightMargin=px(8);
                chips.addView(chip,lp);
            }
        }
        if(Discovery.isTitle(film) && !film.runtime.isEmpty())summary.setText(film.details+"    •    "+film.runtime);
        hint.setText(entry==null ? "" : entry.overview);
        hint.setMaxLines(secondary && !film.tags.isEmpty()?1:2);
        if(artwork!=null)hero.removeCallbacks(artwork);
        artwork=()->poster(film,hero);
        hero.postDelayed(artwork,80);
    }

    void row(String title, List<OpenFilms> films, boolean focus) {
        if (films.isEmpty()) return;
        if(!title.isEmpty())rows.addView(label(title,21,WHITE));
        HorizontalScrollView strip = new HorizontalScrollView(host);
        strip.setFocusable(false);
        strip.setHorizontalScrollBarEnabled(false);
        LinearLayout cards = new LinearLayout(host);
        strip.addView(cards);
        rows.addView(strip,-1,px(163));
        for (OpenFilms film : films) {
            LinearLayout card = column();
            if(firstCard==null)firstCard=card;
            card.setTag(film.id);
            card.setFocusable(true);
            card.setPadding(px(3),px(3),px(3),px(3));
            // Off-screen rows should never enqueue artwork on startup.
            ImageView image = new ImageView(host) {
                boolean requested;
                @Override protected void onDraw(Canvas canvas) {
                    super.onDraw(canvas);
                    if(!requested) {
                        requested=true;
                        post(()->{if(!closed && isAttachedToWindow())poster(film,this);});
                    }
                }
            };
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setBackgroundColor(0xff232734);
            card.addView(image,-1,px(110));

            TextView name = label(film.entry==null?film.name:film.entry.title,17,WHITE);
            name.setPadding(px(8),px(4),px(8),px(4));
            card.addView(name,-1,px(36));
            TextView duration=label(film.runtime,15,0xff464b56);
            duration.setPadding(px(8),0,0,0);
            duration.setVisibility(View.GONE);
            card.addView(duration,-1,px(22));
            GradientDrawable surface = new GradientDrawable();
            surface.setColor(0xff171922);
            surface.setCornerRadius(px(9));
            card.setBackground(surface);
            card.setClipToOutline(true);
            card.setOnFocusChangeListener((v,active) -> {
                surface.setColor(active ? WHITE : 0xff171922);
                name.setTextColor(active ? Color.BLACK : WHITE);
                if(!film.runtime.isEmpty()) {
                    image.getLayoutParams().height=px(active?98:110);
                    card.getLayoutParams().height=px(active?162:152);
                    duration.setVisibility(active?View.VISIBLE:View.GONE);
                }
                if (active) select(film);
            });
            card.setOnClickListener(v -> {
                if (!Discovery.isTitle(film) && !film.id.startsWith("yt-") && (film.entry==null || !film.entry.series())) hint.setText("Opening stream…");
                activate(film);
            });
            if (film.checkedFile!=null) card.setOnKeyListener((v,key,event) -> {
                if (key!=KeyEvent.KEYCODE_INFO && key!=KeyEvent.KEYCODE_MENU) return false;
                if (event.getAction()==KeyEvent.ACTION_DOWN && event.getRepeatCount()==0) {
                    new AlertDialog.Builder(host).setTitle(film.name)
                        .setMessage(film.details.replace("   ·   ","\n"))
                        .setPositiveButton("Play",(dialog,which) -> host.open(film))
                        .setNeutralButton("Other versions",(dialog,which) -> host.open(
                            new OpenFilms(film.id,film.name,"Archive",film.id.substring(3).split(":",2)[0],null)))
                        .setNegativeButton("Back",null).show();
                }
                return true;
            });
            card.setOnLongClickListener(v -> {
                host.toggleSaved(film);
                select(film);
                return true;
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(222),px(152));
            lp.rightMargin = px(15);
            cards.addView(card,lp);
        }
        if (focus) {
            select(films.get(0));
            cards.getChildAt(0).requestFocus();
        }
    }

    private void poster(OpenFilms film, ImageView target) {
        String url = film.poster;
        if (!film.artworkId.isEmpty() && index!=null && index.dir!=null) {
            File local=new File(index.dir,"thumb/"+film.artworkId+".jpg");
            if(local.isFile())url=android.net.Uri.fromFile(local).toString();
        }
        loadPoster(url,target);
    }

    private void loadPoster(String address,ImageView target) {
        String url=address==null?null:(target==hero?"H":"T")+address;
        if(url!=null && url.equals(target.getTag()) && target.getDrawable()!=null)return;
        if(target==hero)requestedCover=url;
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
        boolean wide=target==hero;
        (wide?covers:images).execute(() -> {
            Bitmap bitmap=closed || (wide && !url.equals(requestedCover)) ? null : load(url.substring(1),wide);
            host.runOnUiThread(() -> {
                if (closed) return;
                pending.remove(url);
                if (bitmap != null && target!=hero) cache.put(url,bitmap);
                for (ImageView view : views)
                    if (url.equals(view.getTag())) view.setImageBitmap(bitmap);
            });
        });
    }

    private Bitmap load(String url,boolean wide) {
        try {
            URLConnection c = new URL(url).openConnection();
            c.setReadTimeout(7000);
            c.setConnectTimeout(5000);
            try (InputStream in = c.getInputStream(); ByteArrayOutputStream buf = new ByteArrayOutputStream()) {
                byte[] chunk = new byte[4096];
                for (int n; (n = in.read(chunk)) != -1;) {
                    if (buf.size()+n > 2000000) return null;
                    buf.write(chunk,0,n);
                }
                byte[] bytes = buf.toByteArray();
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
                options.inJustDecodeBounds = false;
                options.inPreferredConfig = Bitmap.Config.RGB_565;
                options.inSampleSize = 1;
                while (Math.max(options.outWidth,options.outHeight)/options.inSampleSize > (wide ? 865 : 300))
                    options.inSampleSize *= 2;
                return BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
            }
        } catch (IOException ignored) { return null; }
    }

    boolean dismissSearch() {
        if (keypad==null) return false;
        keypad.removeView(search);
        stage.removeView(keypad);
        stage.removeViewAt(1);
        keypad=null;
        ((ViewGroup)stage.getChildAt(0)).setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        nav.addView(search,nav.getChildCount()-1,buttonParams());
        search.setText("");
        search.setHint("");
        search.setCompoundDrawablePadding(0);
        search.setGravity(Gravity.CENTER);
        search.setPadding(px(12),0,px(12),0);
        search.setFocusable(true);
        search.requestFocus();
        return true;
    }

    private void keyboard() {
        if (keypad!=null) return;
        ((ViewGroup)stage.getChildAt(0)).setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        nav.removeView(search);
        View dim=new View(host);
        dim.setBackgroundColor(0xbb05070c);
        dim.setOnClickListener(v->dismissSearch());
        stage.addView(dim,-1,-1);
        keypad=column();
        keypad.setGravity(Gravity.CENTER_HORIZONTAL);
        GradientDrawable panel=new GradientDrawable();
        panel.setCornerRadius(px(32));
        panel.setStroke(px(1),0xff343946);
        panel.setColor(0xff0e1119);
        keypad.setBackground(panel);
        keypad.setPadding(px(18),px(18),px(18),px(18));
        FrameLayout.LayoutParams position=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        position.bottomMargin=px(34);
        stage.addView(keypad,position);
        search.setFocusable(false);
        search.setPadding(px(20),0,px(20),0);
        search.setCompoundDrawablePadding(px(14));
        search.setHint("Search movies and series");
        search.setHintTextColor(MUTED);
        search.setText(query);
        search.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        search.setTextColor(WHITE);
        search.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(WHITE));
        ((GradientDrawable)search.getBackground()).setColor(0xff202531);
        LinearLayout.LayoutParams field=keyParams(878);
        field.bottomMargin=px(16);
        keypad.addView(search,field);
        Runnable submit=()->{
            String term=search.getText().toString().trim();
            dismissSearch();
            if(!term.isEmpty())search(term,1);
        };
        for(String letters:new String[]{"1234567890","QWERTYUIOP","ASDFGHJKL","ZXCVBNM"}) {
            LinearLayout line=new LinearLayout(host);
            for(char c:letters.toCharArray()) {
                TextView key=button(String.valueOf(c),()->typeChar(c));
                key.setPadding(0,0,0,0);
                line.addView(key,keyParams(77));
            }
            if(letters.length()==9) {
                TextView delete=button("⌫",this::erase);
                delete.setContentDescription("Delete");
                delete.setPadding(0,0,0,0);
                line.addView(delete,keyParams(77));
            } else if(letters.length()==7) {
                TextView enter=button("Enter   ↵",submit);
                GradientDrawable face=(GradientDrawable)enter.getBackground();
                face.setColor(0xffbd183b);
                enter.setOnFocusChangeListener((v,focused)->{
                    face.setColor(focused?WHITE:0xffbd183b);
                    enter.setTextColor(focused?Color.BLACK:WHITE);
                });
                line.addView(enter,keyParams(255));
            }
            keypad.addView(line,-2,-2);
        }
        LinearLayout actions=new LinearLayout(host);
        actions.addView(button("Clear",()->search.setText("")),keyParams(166));
        actions.addView(button("Space",()->typeChar(' ')),keyParams(522));
        actions.addView(button("-",()->typeChar('-')),keyParams(77));
        actions.addView(button("&",()->typeChar('&')),keyParams(77));
        keypad.addView(actions,-2,-2);
        ((LinearLayout)keypad.getChildAt(2)).getChildAt(0).requestFocus();
    }

    private LinearLayout.LayoutParams keyParams(int width) {
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(px(width),px(62));
        lp.setMargins(px(6),px(6),px(6),px(6));
        return lp;
    }

    private void erase() {
        if(search.length()>0)search.setText(search.getText().subSequence(0,search.length()-1));
    }

    private void typeChar(char c) {
        if(search.length()<60)search.append(String.valueOf(Character.toUpperCase(c)));
    }

    boolean typing(KeyEvent event) {
        if(keypad==null || event.getAction()!=KeyEvent.ACTION_DOWN)return false;
        int key=event.getKeyCode();
        if(key==KeyEvent.KEYCODE_DEL){erase();return true;}
        if(key==KeyEvent.KEYCODE_SEARCH || key==KeyEvent.KEYCODE_ENTER && event.getDeviceId()==-1) {
            String term=search.getText().toString().trim();
            dismissSearch();
            if(!term.isEmpty())search(term,1);
            return true;
        }
        char c=(char)event.getUnicodeChar();
        if(!Character.isLetterOrDigit(c) && c!=' ')return false;
        typeChar(c);
        return true;
    }

    private void readyMenu() {
        CatalogMatch.Evidence[] modes=CatalogMatch.Evidence.values();
        List<String> labels=new ArrayList<>();
        for(CatalogMatch.Evidence mode:modes)labels.add(mode.label);
        ChoicePanel.show(readyFilter,false,"Ready to watch",labels,evidence.ordinal(),i->{
            evidence=modes[i];
            type=genre=audio="";
            movies.setText("Movies");
            series.setText("Series");
            genres.setText("Genres  ▾");
            language.setText("Audio  ▾");
            checkedPage("",null,0,0);
        },()->{});
    }

    private void chooseGroup(CheckedCatalog.Page data,String term) {
        List<String> names=new ArrayList<>();
        List<Runnable> actions=new ArrayList<>();
        if (data.movies>0) {
            names.add("Movies    ·    "+data.movies);
            actions.add(() -> checkedPage(term,"",0,0));
        }
        for (Map.Entry<String,Map<Integer,Integer>> entry:data.shows.entrySet()) {
            String show=entry.getKey();
            Map<Integer,Integer> seasons=entry.getValue();
            int total=0;
            for (int value:seasons.values()) total+=value;
            names.add(show+"    ·    "+total+" checked");
            actions.add(() -> {
                List<Integer> keys=new ArrayList<>(seasons.keySet());
                if (keys.size()==1) { checkedPage(term,show,keys.get(0),0); return; }
                String[] labels=new String[keys.size()];
                for (int i=0;i<labels.length;i++) {
                    int number=keys.get(i);
                    labels[i]="Season "+number+"    ·    "+seasons.get(number)+" checked";
                }
                new AlertDialog.Builder(host).setTitle(show).setItems(labels,
                    (d,i) -> checkedPage(term,show,keys.get(i),0)).show();
            });
        }
        new AlertDialog.Builder(host).setTitle("Browse checked files")
            .setItems(names.toArray(new String[0]),(d,i) -> actions.get(i).run()).show();
    }

    private void checkedPage(String term,String group,int season,int offset) {
        query = "";
        rowsClear();
        heading.setText(evidence.label);
        summary.setText("Loading recent checks…");
        checkedResults(term,group,season,offset,++searchId,true);
    }

    private void checkedResults(String term,String group,int season,int offset,int token,boolean standalone) {
        CatalogMatch.Evidence mode=evidence;
        lookups.add(discovery.submit(() -> {
            CheckedCatalog.Page data=host.checked.page(term,group,season,offset,mode);
            host.runOnUiThread(() -> {
                if (closed || token!=searchId) return;
                if (data.cards.isEmpty()) {
                    if (standalone) {
                        summary.setText(mode==CatalogMatch.Evidence.PLAYED?
                            "No Archive videos played here in the last seven days.":
                            "No matching checks in the last seven days.");
                        hint.setText("Use Search to find a movie or series.");
                    }
                    return;
                }
                int count=data.cards.size();
                String label=group==null ? mode.label : group.isEmpty() ? "Movies" : group+"   /   Season "+season;
                row(label+"    ·    "+(offset+1)+"–"+(offset+count)+" of "+data.total,data.cards,
                    rows.getChildCount()==0);
                LinearLayout pages=new LinearLayout(host);
                if (!data.shows.isEmpty())
                    pages.addView(button("Movies & seasons",() -> chooseGroup(data,term)));
                if (offset>0) pages.addView(button("Previous",() ->
                    checkedPage(term,group,season,offset-CheckedCatalog.PAGE)));
                if (offset+count<data.total) pages.addView(button("Next",() ->
                    checkedPage(term,group,season,offset+count)));
                if (pages.getChildCount()>0) rows.addView(pages);
            });
        }));
    }

    void search(String title, int number) {
        if (title.isEmpty()) {host.home();return;}
        evidence=CatalogMatch.Evidence.ALL;
        query = title;
        page = number;
        int token = ++searchId;
        rowsClear();
        heading.setText(title);
        summary.setText("Searching movies, series and videos…");
        hint.setText("Back to browse");
        hero.setTag(null);
        hero.setImageDrawable(null);
        List<OpenFilms> matches = new ArrayList<>();
        for (OpenFilms film : library)
            if (film.name.toUpperCase(Locale.ROOT).contains(title)) matches.add(film);
        List<OpenFilms> picks=index!=null && number==1?index.find(title):Collections.emptyList();
        row("Collections",picks,true);
        row("Library",matches,picks.isEmpty());
        if (number==1) {
            checkedResults(title,null,0,0,token,false);
            for (boolean series : new boolean[]{false,true}) {
                lookups.add(discovery.submit(() -> {
                    try {
                        List<OpenFilms> titles = Discovery.lookup(title,series);
                        titles.removeIf(hit->picks.stream().anyMatch(f->hit.id.equals("movie:"+f.artworkId)));
                        host.runOnUiThread(() -> {
                            if (closed || token!=searchId || titles.isEmpty()) return;
                            boolean first = rows.getChildCount()==0;
                            row(series ? "Series   /   Choose episode" : "Movies   /   Find sources",titles,first);
                        });
                    } catch (Exception offline) { /* Archive and library remain usable. */ }
                }));
            }
        }
        host.worker.execute(() -> {
            List<OpenFilms> found;
            try { found = OpenFilms.search(title,number); }
            catch (Exception e) {
                host.runOnUiThread(() -> {
                    if (!closed && searchId == token) {
                        rows.addView(label("Archive unavailable. Search again to retry.",20,MUTED));
                        if (rows.getChildCount()==1) summary.setText("Search unavailable");
                    }
                });
                return;
            }
            host.runOnUiThread(() -> {
                if (closed || searchId != token) return;
                if (!matches.isEmpty() && summary.getText().toString().startsWith("Searching")) select(matches.get(0));
                if (found.isEmpty()) {
                    rows.addView(label("No matching videos on this page.",20,MUTED));
                    if (rows.getChildCount()==1) summary.setText("Try another title");
                }
                row("Internet Archive   /   Page " + page,found,rows.getChildCount()==0);
                LinearLayout paging = new LinearLayout(host);
                if (page>1) paging.addView(button("Previous", () -> search(title,number-1)));
                if (!found.isEmpty()) paging.addView(button("Next page", () -> search(title,number+1)));
                rows.addView(paging);
            });
        });
    }

    void close() {
        closed = true;
        discovery.shutdownNow();
        if(artwork!=null)hero.removeCallbacks(artwork);
        covers.shutdownNow();
        images.shutdownNow();
        cache.evictAll();
    }
}
