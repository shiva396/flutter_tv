package dev.shiva.player;

import android.app.Activity;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.view.KeyEvent;
import android.webkit.*;
import android.widget.Toast;
import android.util.Log;

/** Only publisher-hosted playback. The YouTube player owns quality, tracks and ads. */
public final class TubeActivity extends Activity {
    private WebView web;
    private String id;
    private boolean controls;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        id = getIntent().getStringExtra("video");
        if (id == null || !id.matches("[A-Za-z0-9_-]{11}")) { finish(); return; }
        try { web = new WebView(this); }
        catch (RuntimeException missing) {
            Toast.makeText(this,"YouTube needs a working Android WebView",Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        web.setBackgroundColor(0xff000000);
        setContentView(web);
        WebSettings settings = web.getSettings();
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                if (!request.isForMainFrame()) return false;
                if ("https".equals(request.getUrl().getScheme()) && request.hasGesture())
                    PlayerActivity.external(TubeActivity.this,request.getUrl());
                return true;
            }
        });
        web.requestFocus();
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onConsoleMessage(ConsoleMessage msg) {
                String event = msg.message();
                if (event.matches("BW (state|quality|error) [a-zA-Z0-9_-]+")) {
                    Log.i("BingeWatch",event);
                    if (event.startsWith("BW error"))
                        Toast.makeText(TubeActivity.this,"Unavailable here. Menu opens browser, Back returns to films.",Toast.LENGTH_LONG).show();
                }
                return true;
            }
        });
        String origin = "https://" + getPackageName();
        String page = "<meta name=viewport content='width=device-width,initial-scale=1'>"
            + "<style>body,html,iframe{margin:0;width:100%;height:100%;background:black;border:0}</style>"
            + "<div id='player'></div><script>var p;function onYouTubeIframeAPIReady(){"
            + "p=new YT.Player('player',{videoId:'" + id + "',playerVars:{autoplay:1,playsinline:1,cc_load_policy:1,origin:'" + origin + "'},"
            + "events:{onReady:function(e){e.target.playVideo()},"
            + "onStateChange:function(e){console.log('BW state '+e.data)},"
            + "onPlaybackQualityChange:function(e){console.log('BW quality '+e.data)},"
            + "onError:function(e){console.log('BW error '+e.data)}}})}</script>"
            + "<script src='https://www.youtube.com/iframe_api'></script>";
        web.loadDataWithBaseURL(origin + "/",page,"text/html","UTF-8",null);
        Toast.makeText(this,"OK pause   ·   Left / Right seek   ·   Down controls   ·   Menu browser",Toast.LENGTH_SHORT).show();
    }

    private void command(String js) {
        web.evaluateJavascript("if(window.p && p.getPlayerState){" + js + "}",null);
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        // Navigate the provider's own controls using normal browser keyboard focus.
        int code = e.getKeyCode();
        if (controls && code == KeyEvent.KEYCODE_BACK) {
            if (e.getAction() == KeyEvent.ACTION_UP) {
                controls = false;
                Toast.makeText(this,"Playback controls restored",Toast.LENGTH_SHORT).show();
            }
            return true;
        }
        if (code == KeyEvent.KEYCODE_DPAD_DOWN || code == KeyEvent.KEYCODE_DPAD_UP) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
                if (!controls) Toast.makeText(this,"Up / Down browse   ·   OK select   ·   Back exit controls",Toast.LENGTH_SHORT).show();
                controls = true;
                int meta = code == KeyEvent.KEYCODE_DPAD_UP ? KeyEvent.META_SHIFT_ON : 0;
                KeyEvent tab = new KeyEvent(e.getDownTime(),e.getEventTime(),KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_TAB,0,meta);
                web.dispatchKeyEvent(tab);
                web.dispatchKeyEvent(KeyEvent.changeAction(tab,KeyEvent.ACTION_UP));
            }
            return true;
        }
        if (controls && (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER))
            return web.dispatchKeyEvent(new KeyEvent(e.getAction(),KeyEvent.KEYCODE_ENTER));
        if (controls && (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT))
            return super.dispatchKeyEvent(e);
        String js = null;
        switch (e.getKeyCode()) {
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                js = "p.getPlayerState()==1?p.pauseVideo():p.playVideo()"; break;
            case KeyEvent.KEYCODE_MEDIA_PLAY: js = "p.playVideo()"; break;
            case KeyEvent.KEYCODE_MEDIA_PAUSE: js = "p.pauseVideo()"; break;
            case KeyEvent.KEYCODE_DPAD_LEFT: js = "p.seekTo(Math.max(0,p.getCurrentTime()-10),true)"; break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: js = "p.seekTo(p.getCurrentTime()+10,true)"; break;
        }
        if (js != null) {
            if (e.getAction()==KeyEvent.ACTION_DOWN && e.getRepeatCount()==0) command(js);
            return true;
        }
        if (e.getKeyCode() == KeyEvent.KEYCODE_MENU || e.getKeyCode() == KeyEvent.KEYCODE_INFO) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
                PlayerActivity.external(this,Uri.parse("https://www.youtube.com/watch?v=" + id));
                finish();
            }
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    @Override protected void onPause() {
        if (web != null) { command("p.pauseVideo()"); web.onPause(); }
        super.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
    }

    @Override protected void onDestroy() {
        if (web != null) {
            web.stopLoading();
            ((android.view.ViewGroup) web.getParent()).removeView(web);
            web.destroy();
        }
        super.onDestroy();
    }
}
