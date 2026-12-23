package com.example.tvtube;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.view.Gravity;
import android.widget.*;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.webkit.*;

public class MainActivity extends Activity {
    private static final String HOME = "https://www.youtube.com/tv";
    private static final String TV_UA = "Mozilla/5.0 (SMART-TV; LINUX; Tizen 5.5) "
            + "AppleWebKit/537.36 (KHTML, like Gecko) 69.0.3497.106.1/5.5 TV Safari/537.36";
    private WebView web;
    private LinearLayout splash;
    private TextView message;
    private Button retry;
    private boolean failed;
    private ProgressBar spinner;

    // يطلب من الصفحة دقة 1920x1080
    private static final String FULL_HD = "(function(){try{"
            + "Object.defineProperty(screen,'width',{get:function(){return 1920}});"
            + "Object.defineProperty(screen,'height',{get:function(){return 1080}});"
            + "var m=document.querySelector('meta[name=viewport]');"
            + "if(!m){m=document.createElement('meta');m.name='viewport';document.head.appendChild(m);}"
            + "m.content='width=1920';window.dispatchEvent(new Event('resize'));"
            + "}catch(e){}})();";

    // يظهر حلقة التحميل عندما يتوقف الفيديو للتخزين المؤقت
    private static final String WATCH_VIDEO = "(function(){if(window.tvWatch)return;window.tvWatch=1;"
            + "document.addEventListener('waiting',function(){TvApp.buffering(true)},true);"
            + "['playing','canplay','pause','ended','emptied','error'].forEach(function(n){"
            + "document.addEventListener(n,function(){TvApp.buffering(false)},true)});})();";

    public class Bridge {
        @JavascriptInterface
        public void buffering(final boolean on) {
            runOnUiThread(new Runnable() {
                public void run() { spinner.setVisibility(on ? View.VISIBLE : View.GONE); }
            });
        }
    }

    // لا نخفي شاشة البداية حتى ترسم الصفحة محتواها (أو بعد 15 ثانية)
    private void waitForContent(final int tries) {
        web.postDelayed(new Runnable() {
            public void run() {
                if (failed) return;
                web.evaluateJavascript("!!(document.body&&document.body.querySelector('img,video,ytlr-app *'))",
                        new ValueCallback<String>() {
                    public void onReceiveValue(String ready) {
                        if ("true".equals(ready) || tries >= 30) {
                            splash.setVisibility(View.GONE);
                            web.requestFocus();
                        } else {
                            waitForContent(tries + 1);
                        }
                    }
                });
            }
        }, 500);
    }

    private TextView text(String value, int size) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(Color.WHITE);
        t.setGravity(Gravity.CENTER);
        t.setPadding(24, 16, 24, 16);
        return t;
    }

    private void buildScreen() {
        FrameLayout root = new FrameLayout(this);
        root.addView(web);
        splash = new LinearLayout(this);
        splash.setOrientation(LinearLayout.VERTICAL);
        splash.setGravity(Gravity.CENTER);
        splash.setBackgroundColor(Color.parseColor("#0F0F0F"));
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.logo);
        splash.addView(logo, 240, 240);
        splash.addView(text("TV Tube", 32));
        message = text("", 18);
        splash.addView(message);
        retry = new Button(this);
        retry.setText("إعادة المحاولة");
        retry.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { load(); }
        });
        splash.addView(retry, -2, -2);
        root.addView(splash);
        spinner = new ProgressBar(this);
        spinner.setVisibility(View.GONE);
        root.addView(spinner, new FrameLayout.LayoutParams(160, 160, Gravity.CENTER));
        setContentView(root);
    }

    private void load() {
        failed = false;
        retry.setVisibility(View.GONE);
        message.setText("جارٍ التحميل...\nلتسجيل الدخول: اختر Sign in ثم امسح الرمز بهاتفك");
        splash.setVisibility(View.VISIBLE);
        web.loadUrl(HOME);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        web = new WebView(this);
        buildScreen();

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setUserAgentString(TV_UA);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);

        web.setWebChromeClient(new WebChromeClient() {
            // يلغي الصورة الفضية الافتراضية أثناء تحميل الفيديو
            @Override
            public Bitmap getDefaultVideoPoster() {
                return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
            }
        });
        web.setBackgroundColor(Color.parseColor("#0F0F0F"));
        web.addJavascriptInterface(new Bridge(), "TvApp");
        web.setVerticalScrollBarEnabled(false);
        web.setHorizontalScrollBarEnabled(false);
        web.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) { return true; }
        });
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, String url) {
                String h = Uri.parse(url).getHost();
                boolean ok = h != null && (h.equals("youtube.com") || h.endsWith(".youtube.com")
                        || h.equals("google.com") || h.endsWith(".google.com"));
                return !ok;
            }

            @Override
            public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (!r.isForMainFrame()) return;
                failed = true;
                splash.setVisibility(View.VISIBLE);
                message.setText("تعذّر الاتصال، تحقق من الإنترنت");
                retry.setVisibility(View.VISIBLE);
                retry.requestFocus();
            }

            @Override
            public void onPageStarted(WebView v, String url, Bitmap icon) {
                spinner.setVisibility(View.GONE);
                v.evaluateJavascript(FULL_HD, null);
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                v.evaluateJavascript(FULL_HD, null);
                v.evaluateJavascript(WATCH_VIDEO, null);
                waitForContent(0);
            }

            // إذا انهار محرك العرض نعيد بناء الشاشة بدل بقائها سوداء
            @Override
            public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
                recreate();
                return true;
            }
        });
        load();
    }

    // زر الرجوع: ضغطة قصيرة = رجوع داخل يوتيوب، ضغطة مطولة = خروج
    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getKeyCode() != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(e);
        if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() > 10) {
            finish();
        } else if (e.getAction() == KeyEvent.ACTION_UP) {
            web.evaluateJavascript("['keydown','keyup'].forEach(function(t){"
                    + "var k=new KeyboardEvent(t,{bubbles:true});"
                    + "Object.defineProperty(k,'keyCode',{get:function(){return 27}});"
                    + "document.activeElement.dispatchEvent(k);});", null);
        }
        return true;
    }

    @Override
    public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override protected void onPause() { web.onPause(); CookieManager.getInstance().flush(); super.onPause(); }
    @Override protected void onResume() { super.onResume(); web.onResume(); }
}
