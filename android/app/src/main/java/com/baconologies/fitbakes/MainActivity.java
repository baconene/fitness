package com.baconologies.fitbakes;

import android.animation.ObjectAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.webkit.CookieManager;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONObject;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int BG = Color.rgb(8,13,28), PANEL = Color.rgb(18,27,49), CYAN = Color.rgb(119,228,255), MUTED = Color.rgb(165,180,208), WHITE = Color.rgb(237,244,255);
    private final ExecutorService network = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private WebView web;
    private FrameLayout stage;
    private LinearLayout nativePanel;
    private ProgressBar loading;
    private boolean statusRequested, autoOpened, checking, destroyed;
    private long lastCheck;
    private int statusGeneration;
    private final Uri origin = Uri.parse(BuildConfig.BASE_URL);

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(BG);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(bars.left,bars.top,bars.right,bars.bottom);
            } else { v.setPadding(0,insets.getSystemWindowInsetTop(),0,insets.getSystemWindowInsetBottom()); }
            return insets;
        });
        LinearLayout toolbar = new LinearLayout(this); toolbar.setGravity(Gravity.CENTER_VERTICAL); toolbar.setPadding(dp(14),dp(4),dp(8),dp(4));
        TextView brand = label("FITBAKES  /  SYSTEM", 13, CYAN, true);
        toolbar.addView(brand,new LinearLayout.LayoutParams(0,dp(48),1));
        toolbar.addView(action("STATUS", v -> requestStatus(true)));
        toolbar.addView(action("UPDATE", v -> checkUpdate(true)));
        root.addView(toolbar);
        loading = new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        loading.setIndeterminate(true); loading.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(CYAN));
        root.addView(loading,new LinearLayout.LayoutParams(-1,dp(3)));
        stage = new FrameLayout(this); root.addView(stage,new LinearLayout.LayoutParams(-1,0,1));
        web = new WebView(this); web.setBackgroundColor(BG);
        web.getSettings().setJavaScriptEnabled(true); web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setAllowFileAccess(false); web.getSettings().setAllowContentAccess(false);
        web.getSettings().setMixedContentMode(android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        web.getSettings().setUserAgentString(web.getSettings().getUserAgentString()+" FitbakesAndroid/"+BuildConfig.VERSION_NAME);
        CookieManager.getInstance().setAcceptCookie(true); CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                if (!req.isForMainFrame()) return false;
                Uri uri=req.getUrl();
                if (sameOrigin(uri)) return false;
                if ("https".equals(uri.getScheme()) || "mailto".equals(uri.getScheme())) openExternal(uri);
                return true;
            }
            @Override public void onPageStarted(WebView v,String url,android.graphics.Bitmap icon) {
                loading.setVisibility(View.VISIBLE); hidePanel();
            }
            @Override public void onPageFinished(WebView v,String url) {
                loading.setVisibility(View.GONE); CookieManager.getInstance().flush();
                if (sameOrigin(Uri.parse(url)) && "/dashboard".equals(Uri.parse(url).getPath()) && !autoOpened) {
                    autoOpened=true; requestStatus(false);
                }
            }
            @Override public void onReceivedError(WebView v, WebResourceRequest req, WebResourceError err) {
                if (req.isForMainFrame()) { loading.setVisibility(View.GONE); messagePanel("CONNECTION LOST","Cannot reach the fitness server. Your saved progress stays on the server.","RETRY",x->{hidePanel();web.loadUrl(BuildConfig.BASE_URL+"/dashboard");}); }
            }
        });
        stage.addView(web,new FrameLayout.LayoutParams(-1,-1));
        setContentView(root); root.requestApplyInsets();
        if (state == null || web.restoreState(state)==null) web.loadUrl(BuildConfig.BASE_URL+"/dashboard");
    }
    private boolean sameOrigin(Uri uri) {
        return "https".equalsIgnoreCase(uri.getScheme()) && origin.getHost()!=null && origin.getHost().equalsIgnoreCase(uri.getHost()) && uri.getPort()==origin.getPort();
    }
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView label(String s,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextColor(color);t.setTextSize(size);
        if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;
    }
    private GradientDrawable surface(int color,int stroke){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(15));d.setStroke(dp(1),stroke);return d;
    }
    private Button action(String s,View.OnClickListener click){
        Button b=new Button(this);b.setText(s);b.setTextColor(CYAN);b.setTextSize(12);b.setAllCaps(false);b.setMinHeight(dp(48));b.setMinimumWidth(dp(64));b.setOnClickListener(v->{v.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);click.onClick(v);});return b;
    }
    private void hidePanel(){statusGeneration++;statusRequested=false;if(nativePanel!=null){stage.removeView(nativePanel);nativePanel=null;}web.setVisibility(View.VISIBLE);}
    private LinearLayout panel(){
        hidePanel();web.setVisibility(View.INVISIBLE);
        nativePanel=new LinearLayout(this);nativePanel.setOrientation(LinearLayout.VERTICAL);nativePanel.setBackgroundColor(BG);
        stage.addView(nativePanel,new FrameLayout.LayoutParams(-1,-1));
        ScrollView scroll=new ScrollView(this);nativePanel.addView(scroll,new LinearLayout.LayoutParams(-1,-1));
        LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(dp(20),dp(24),dp(20),dp(24));scroll.addView(content);
        if(android.provider.Settings.Global.getFloat(getContentResolver(),android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,1f)>0){
            content.setAlpha(0f);content.setTranslationY(dp(12));content.animate().alpha(1).translationY(0).setDuration(240).start();
        }
        return content;
    }
    private void add(LinearLayout l,View v,int gap){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(gap);l.addView(v,p);}
    private void messagePanel(String title,String text,String button,View.OnClickListener click){
        LinearLayout c=panel();add(c,label("SYSTEM NOTICE",12,CYAN,true),14);add(c,label(title,30,WHITE,true),12);add(c,label(text,16,MUTED,false),24);add(c,action(button,click),8);add(c,action("OPEN WEB SYSTEM",v->hidePanel()),0);
    }
    private void navigate(String path){hidePanel();web.loadUrl(BuildConfig.BASE_URL+path);}
    private String read(String address,String cookie)throws Exception{
        HttpURLConnection conn=(HttpURLConnection)new URL(address).openConnection();
        try {
            conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(12000);conn.setReadTimeout(12000);
            conn.setRequestProperty("Accept","application/json");conn.setRequestProperty("User-Agent","Fitbakes-Android");
            if(cookie!=null&&!cookie.isEmpty())conn.setRequestProperty("Cookie",cookie);
            if(conn.getResponseCode()!=200)throw new java.io.IOException("HTTP "+conn.getResponseCode());
            try(java.io.InputStream input=conn.getInputStream();java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream()){
                byte[] buf=new byte[8192];int n;while((n=input.read(buf))!=-1){if(out.size()+n>2_000_000)throw new java.io.IOException("Response too large");out.write(buf,0,n);}return out.toString(StandardCharsets.UTF_8.name());
            }
        } finally {conn.disconnect();}
    }
    private void requestStatus(boolean explicit){
        if(statusRequested)return;statusRequested=true;int generation=++statusGeneration;
        String cookies=CookieManager.getInstance().getCookie(BuildConfig.BASE_URL);
        network.execute(()->{try{
            JSONObject data=new JSONObject(read(BuildConfig.BASE_URL+"/mobile/v1/status",cookies));
            main.post(()->{if(!destroyed&&generation==statusGeneration){statusRequested=false;showStatus(data);}});
        }catch(Exception e){main.post(()->{if(!destroyed&&generation==statusGeneration){statusRequested=false;if(explicit)messagePanel("STATUS UNAVAILABLE","Sign in and complete onboarding, or use the web dashboard while the mobile API is unavailable.","OPEN DASHBOARD",v->navigate("/dashboard"));}});}});
    }
    private void showStatus(JSONObject data){
        JSONObject hunter=data.optJSONObject("hunter"),workout=data.optJSONObject("todayWorkout"),week=data.optJSONObject("weeklyProgress"),health=data.optJSONObject("health");
        if(hunter==null)return;
        LinearLayout c=panel();
        add(c,label("◆  SYSTEM ONLINE  /  HUNTER STATUS",12,CYAN,true),12);
        add(c,label("ASCEND.",38,WHITE,true),3);
        add(c,label(hunter.optString("name","Hunter")+"  ·  RANK "+hunter.optString("rank","—"),19,MUTED,true),20);
        LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);card.setPadding(dp(18),dp(18),dp(18),dp(18));card.setBackground(surface(PANEL,CYAN));
        add(card,label("LEVEL  "+hunter.optInt("level"),30,CYAN,true),10);
        int xp=hunter.optInt("currentXp"),required=hunter.optInt("requiredXp");
        add(card,label(xp+" / "+required+" XP",14,WHITE,false),8);
        ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(1000);bar.setProgressTintList(android.content.res.ColorStateList.valueOf(CYAN));
        card.addView(bar,new LinearLayout.LayoutParams(-1,dp(12)));
        int progress=required>0?Math.max(0,Math.min(1000,Math.round(xp*1000f/required))):0;
        if (android.animation.ValueAnimator.areAnimatorsEnabled()) ObjectAnimator.ofInt(bar,"progress",progress).setDuration(650).start(); else bar.setProgress(progress);
        add(c,card,18);
        add(c,label("TODAY'S MISSION",12,CYAN,true),8);
        add(c,label(workout==null?"Training":workout.optString("name","Training"),24,WHITE,true),8);
        add(c,action("ENTER WORKOUT  ›",v->navigate("/workouts")),12);
        if(week!=null)add(c,label("WEEKLY PROGRESS  ·  "+week.optInt("workoutsCompleted")+" / "+week.optInt("workoutsTarget")+" workouts",14,MUTED,true),12);
        if(health!=null){JSONObject water=health.optJSONObject("water"),nutrition=health.optJSONObject("nutrition");if(water!=null)add(c,label("HYDRATION  ·  "+water.optInt("consumedMl")+" / "+water.optInt("targetMl")+" mL",14,MUTED,false),8);if(nutrition!=null)add(c,label("NUTRITION  ·  "+nutrition.optInt("calories")+" kcal logged",14,MUTED,false),12);}
        add(c,action("DAILY QUESTS  ›",v->navigate("/missions")),4);
        add(c,action("DUNGEONS  ›",v->navigate("/dungeons")),4);
        add(c,action("MEAL PLANNER  ›",v->navigate("/meals")),4);
        add(c,action("HEALTH & RECOVERY  ›",v->navigate("/health")),4);
        add(c,action("TRAINING CALENDAR  ›",v->navigate("/calendar")),4);
        add(c,action("HUNTER PROFILE  ›",v->navigate("/hunter")),4);
        add(c,action("FULL DASHBOARD  ›",v->navigate("/dashboard")),4);
        add(c,action("REFRESH STATUS",v->requestStatus(true)),0);
    }
    private void openExternal(Uri uri){try{startActivity(new Intent(Intent.ACTION_VIEW,uri));}catch(Exception ignored){}}
    private void checkUpdate(boolean explicit){
        if(checking)return;checking=true;lastCheck=System.currentTimeMillis();
        network.execute(()->{try{
            JSONObject release=new JSONObject(read("https://api.github.com/repos/baconene/fitness/releases/latest",null));
            String tag=release.optString("tag_name");int code=tag.matches("android-[0-9]+")?Integer.parseInt(tag.substring(8)):0;
            String apk=null;org.json.JSONArray assets=release.optJSONArray("assets");
            if(assets!=null)for(int i=0;i<assets.length();i++){JSONObject a=assets.optJSONObject(i);if(a!=null&&"fitbakes.apk".equals(a.optString("name"))){apk=a.optString("browser_download_url");break;}}
            final String download=apk;
            main.post(()->{checking=false;if(destroyed)return;
                if((BuildConfig.DEBUG || code>BuildConfig.VERSION_CODE)&&download!=null&&download.startsWith("https://github.com/baconene/fitness/releases/download/")){
                    new AlertDialog.Builder(this).setTitle("SYSTEM UPDATE AVAILABLE").setMessage(BuildConfig.DEBUG ? "A signed production build is available. It installs separately from this preview." : "A new Fitbakes build is ready. Android will ask you to approve installation.").setPositiveButton("Download", (d,w)->openExternal(Uri.parse(download))).setNegativeButton("Later",null).show();
                }else if(explicit)new AlertDialog.Builder(this).setTitle("System update").setMessage("No newer signed release found.").setPositiveButton("OK",null).show();
            });
        }catch(Exception e){main.post(()->{checking=false;if(explicit&&!destroyed)new AlertDialog.Builder(this).setTitle("Update check unavailable").setMessage("No published signed build could be reached.").setPositiveButton("OK",null).show();});}});
    }
    @Override protected void onResume(){super.onResume();if(System.currentTimeMillis()-lastCheck>1800000)checkUpdate(false);}
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);web.saveState(b);}
    @Override public void onBackPressed(){if(nativePanel!=null){hidePanel();return;}if(web.canGoBack()){web.goBack();return;}super.onBackPressed();}
    @Override protected void onDestroy(){destroyed=true;network.shutdownNow();web.destroy();super.onDestroy();}
}
