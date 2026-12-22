package com.timemanagement.keepawake;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.*;

public class MainActivity extends Activity {
    private static final int REQ_NOTIFICATIONS = 101;
    private TextView status, countdown;
    private EditText interval;
    private boolean waiting, showing;
    private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable timeout = this::finishLoading;
    private LinearLayout main;
    private com.google.android.gms.ads.appopen.AppOpenAd ad;
    private int pendingInterval = 5;
    private boolean receiverRegistered = false;
    private boolean waitingForOverlayPermission = false;

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (!KeepAwakeService.ACTION_STATE.equals(intent.getAction())) return;
            applyState(
                intent.getBooleanExtra(KeepAwakeService.EXTRA_RUNNING, false),
                intent.getIntExtra(KeepAwakeService.EXTRA_INTERVAL, 5),
                intent.getIntExtra(KeepAwakeService.EXTRA_REMAINING, 5)
            );
        }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        main = buildUi();
        loadState();
        if (b != null || power.isSelected()) {
            setContentView(main);
            return;
        }
        LinearLayout splash = new LinearLayout(this);
        splash.setOrientation(LinearLayout.VERTICAL);
        splash.setBackgroundColor(INK);
        splash.setGravity(Gravity.CENTER);
        splash.addView(text("ScreenOn", 32, MINT, true));
        splash.addView(new ProgressBar(this), lpTop(dp(32),dp(32),24));
        splash.addView(text("Opening ScreenOn…",15,MUTED,false),lpTop(-2,-2,16));
        setContentView(splash);
        waiting = true;
        handler.postDelayed(timeout, 4000);
        new Thread(() -> com.google.android.gms.ads.MobileAds.initialize(getApplicationContext(),
                result -> runOnUiThread(this::requestAd))).start();
    }

    @Override protected void onStart() {
        super.onStart();
        if (!receiverRegistered) {
            IntentFilter f = new IntentFilter(KeepAwakeService.ACTION_STATE);
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, f, Context.RECEIVER_NOT_EXPORTED);
            else registerReceiver(receiver, f);
            receiverRegistered = true;
        }
        loadState();
    }

    @Override protected void onResume() {
        super.onResume();
        resumed=true;
        showIfReady();
        if (waitingForOverlayPermission) {
            waitingForOverlayPermission = false;
            if (Settings.canDrawOverlays(this)) {
                continueStartFlow();
            } else {
                toast("Display over other apps permission is required for the keep-awake overlay.");
            }
        }
    }

    @Override protected void onStop() {
        if (receiverRegistered) {
            unregisterReceiver(receiver);
            receiverRegistered = false;
        }
        super.onStop();
    }

    private static final int INK = 0xff0c1424, MINT = 0xff64efc4, MUTED = 0xffa7b6cb;
    private PowerSwitch power;
    private boolean resumed;

    private final class PowerSwitch extends Button {
        private final android.graphics.Paint pen = new android.graphics.Paint(1);
        PowerSwitch() {
            super(MainActivity.this);
            setBackground(null);
            setAllCaps(false);
            setTextSize(20);
            setTypeface(Typeface.DEFAULT_BOLD);
            setTextColor(INK);
            setGravity(Gravity.CENTER);
            setPadding(0,dp(64),0,0);
        }
        @Override protected void onDraw(android.graphics.Canvas c) {
            float x=getWidth()/2f, y=getHeight()/2f;
            float r=Math.min(x,y)-dp(3);
            int accent=isSelected()?MINT:0xffa6caff;
            pen.setStyle(android.graphics.Paint.Style.STROKE);
            pen.setStrokeWidth(dp(2));
            pen.setColor(isSelected()?MINT:0xff354967);
            c.drawCircle(x,y,r,pen);
            pen.setStyle(android.graphics.Paint.Style.FILL);
            pen.setColor(isPressed()?0xfff0fffa:accent);
            c.drawCircle(x,y,r-dp(10),pen);
            pen.setStyle(android.graphics.Paint.Style.STROKE);
            pen.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            pen.setStrokeWidth(dp(5));
            pen.setColor(INK);
            y-=dp(15);
            float a=dp(24);
            c.drawArc(x-a,y-a,x+a,y+a,-55,290,false,pen);
            c.drawLine(x,y-dp(29),x,y-dp(6),pen);
            super.onDraw(c);
        }
    }

    private LinearLayout buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(INK);
        root.setOnApplyWindowInsetsListener((v,w)->{
            v.setPadding(w.getSystemWindowInsetLeft(),w.getSystemWindowInsetTop(),
                    w.getSystemWindowInsetRight(),w.getSystemWindowInsetBottom());
            return w;
        });
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setGravity(Gravity.CENTER_HORIZONTAL);
        body.setPadding(dp(24),dp(24),dp(24),dp(28));
        scroll.addView(body,new ScrollView.LayoutParams(-1,-2));
        LinearLayout header=new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        body.addView(header,lpTop(-1,-2,0));
        header.addView(text("ScreenOn",24,Color.WHITE,true),new LinearLayout.LayoutParams(0,-2,1));
        status=text("",12,MINT,true);
        status.setPadding(dp(14),dp(7),dp(14),dp(7));
        LinearLayout.LayoutParams statusLayout=lpTop(-2,-2,0);
        statusLayout.setMarginEnd(dp(44));
        header.addView(status,statusLayout);
        body.addView(new Space(this),new LinearLayout.LayoutParams(1,0,1));
        power=new PowerSwitch();
        power.setOnClickListener(v->{ if (power.isSelected()) stopPressed(); else startPressed(); });
        body.addView(power,lpTop(dp(196),dp(196),30));
        TextView hint=text("Keep your screen on while you use other apps.",15,MUTED,false);
        hint.setGravity(Gravity.CENTER);
        body.addView(hint,lpTop(-1,-2,18));
        body.addView(new Space(this),new LinearLayout.LayoutParams(1,0,1));
        LinearLayout row=new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(round(0xff19273c,20));
        row.setPadding(dp(16),dp(14),dp(16),dp(14));
        body.addView(row,lpTop(-1,-2,28));
        LinearLayout labels=new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
        labels.addView(text("Cycle interval",16,Color.WHITE,true));
        countdown=text("",13,MUTED,false);
        labels.addView(countdown,lpTop(-2,-2,4));
        interval=new EditText(this);
        interval.setContentDescription("Cycle interval in seconds");
        interval.setTextSize(17);
        interval.setTextColor(Color.WHITE);
        interval.setSingleLine(true);
        interval.setSelectAllOnFocus(true);
        interval.setGravity(Gravity.CENTER);
        interval.setInputType(InputType.TYPE_CLASS_NUMBER);
        interval.setBackground(round(INK,12));
        row.addView(interval,lpTop(dp(68),dp(50),0));
        row.addView(text("  sec",14,MUTED,false));
        TextView info=text("A small ON badge appears above other apps. Stop anytime from the notification.",13,MUTED,false);
        info.setGravity(Gravity.CENTER);
        body.addView(info,lpTop(-1,-2,18));
        return root;
    }

    private void requestAd() {
        if (!waiting) return;
        com.google.android.gms.ads.appopen.AppOpenAd.load(getApplicationContext(),
            "ca-app-pub-3940256099942544/9257395921",
            new com.google.android.gms.ads.AdRequest.Builder().build(),
            new com.google.android.gms.ads.appopen.AppOpenAd.AppOpenAdLoadCallback() {
                @Override public void onAdLoaded(com.google.android.gms.ads.appopen.AppOpenAd loaded) {
                    if (!waiting) return;
                    ad=loaded;
                    showIfReady();
                }
                @Override public void onAdFailedToLoad(com.google.android.gms.ads.LoadAdError error) {
                    finishLoading();
                }
            });
    }

    private void showIfReady() {
        if (!waiting || !resumed || showing || ad==null || isFinishing()) return;
        if (power.isSelected()) { finishLoading(); return; }
        showing=true;
        handler.removeCallbacks(timeout);
        ad.setFullScreenContentCallback(new com.google.android.gms.ads.FullScreenContentCallback() {
            @Override public void onAdDismissedFullScreenContent() { finishLoading(); }
            @Override public void onAdFailedToShowFullScreenContent(com.google.android.gms.ads.AdError error) {
                finishLoading();
            }
        });
        ad.show(this);
    }

    private void finishLoading() {
        if (!waiting || isFinishing() || isDestroyed()) return;
        waiting=false;
        handler.removeCallbacks(timeout);
        ad=null;
        setContentView(main);
        loadState();
    }

    @Override protected void onPause() {
        resumed=false;
        super.onPause();
    }
    @Override protected void onDestroy() {
        waiting=false;
        handler.removeCallbacks(timeout);
        ad=null;
        super.onDestroy();
    }

    private void startPressed() {
        int value;
        try { value = Integer.parseInt(interval.getText().toString().trim()); }
        catch (Exception e) { toast("Enter 1 to 3600 seconds."); return; }
        if (value < 1 || value > 3600) { toast("Enter 1 to 3600 seconds."); return; }
        pendingInterval = value;

        if (!Settings.canDrawOverlays(this)) {
            waitingForOverlayPermission = true;
            Intent i = new Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getPackageName())
            );
            startActivity(i);
            return;
        }
        continueStartFlow();
    }

    private void continueStartFlow() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFICATIONS);
            return;
        }
        startSession(pendingInterval);
    }

    private void startSession(int seconds) {
        Intent i = new Intent(this, KeepAwakeService.class)
            .setAction(KeepAwakeService.ACTION_START)
            .putExtra(KeepAwakeService.EXTRA_INTERVAL, seconds);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
        applyState(true, seconds, seconds);
    }

    private void stopPressed() {
        startService(new Intent(this, KeepAwakeService.class).setAction(KeepAwakeService.ACTION_STOP));
        int v = safeInterval();
        applyState(false, v, v);
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(requestCode, permissions, grants);
        if (requestCode == REQ_NOTIFICATIONS && grants.length > 0 &&
            grants[0] == PackageManager.PERMISSION_GRANTED) {
            startSession(pendingInterval);
        } else if (requestCode == REQ_NOTIFICATIONS) {
            toast("Notification permission is required while the background session is active.");
        }
    }

    private void loadState() {
        SharedPreferences p = getSharedPreferences(KeepAwakeService.PREFS, MODE_PRIVATE);
        int i = p.getInt(KeepAwakeService.PREF_INTERVAL, 5);
        applyState(
            p.getBoolean(KeepAwakeService.PREF_RUNNING,false),
            i,
            p.getInt(KeepAwakeService.PREF_REMAINING,i)
        );
    }

    private void applyState(boolean running, int seconds, int remaining) {
        if (interval == null) return;
        interval.setText(String.valueOf(seconds));
        interval.setEnabled(!running);
        countdown.setText(running ? "Next cycle in " + Math.max(1,remaining) + " s" : "1 to 3600 seconds");
        power.setSelected(running);
        power.setText(running ? "Stop" : "Start");
        status.setText(running ? "ACTIVE" : "READY");
        status.setTextColor(running ? MINT : MUTED);
        status.setBackground(round(running ? 0xff123e38 : 0xff19273c,99));
        if (running) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    private int safeInterval() {
        try {
            return Math.max(1, Math.min(3600,
                Integer.parseInt(interval.getText().toString().trim())));
        } catch (Exception e) { return 5; }
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(sp);
        v.setTextColor(color);
        if (bold) v.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return v;
    }

    private LinearLayout.LayoutParams lpTop(int w, int h, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w,h);
        p.topMargin = dp(top);
        return p;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        return g;
    }

    private int dp(int n) {
        return Math.round(n * getResources().getDisplayMetrics().density);
    }

    private void toast(String s) {
        Toast.makeText(this,s,Toast.LENGTH_SHORT).show();
    }
}
