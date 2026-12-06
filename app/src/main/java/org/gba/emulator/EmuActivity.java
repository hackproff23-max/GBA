package org.gba.emulator;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.*;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Build;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;

public class EmuActivity extends Activity implements SurfaceHolder.Callback {
    // ids libretro
    static final int B = 0, SELECT = 2, START = 3, UP = 4, DOWN = 5, LEFT = 6, RIGHT = 7, A = 8, L = 10, R = 11;

    // inclinação da imagem: 0 desligada, 1 leve, 2 média (quanto o topo encolhe de cada lado)
    static final String[] TILT_NAMES = {"Desligada", "Leve", "Média"};
    static final float[] TILT_INSET = {0f, 0.06f, 0.12f};

    SurfaceView sv;
    SurfaceHolder holder;
    String romPath, name;
    File base;
    volatile boolean running, paused, resumed, surf, loaded;
    volatile int touchMask, keyMask;
    volatile int tilt = 1;
    Thread th;
    Bitmap bmp;
    AudioTrack at;
    int sw, sh;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint fp = new Paint(Paint.FILTER_BITMAP_FLAG);
    final Matrix m = new Matrix();
    final RectF screen = new RectF();
    final float[] srcPts = {0, 0, 240, 0, 240, 160, 0, 160};
    final float[] dstPts = new float[8];
    Typeface pixy;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 28)
            getWindow().getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        pixy = Typeface.createFromAsset(getAssets(), "pixy.ttf");
        tilt = Math.max(0, Math.min(2, getSharedPreferences("gba", MODE_PRIVATE).getInt("tilt", 1)));
        romPath = getIntent().getStringExtra("rom");
        File rf = new File(romPath);
        String n = rf.getName();
        int dot = n.lastIndexOf('.');
        name = dot > 0 ? n.substring(0, dot) : n;
        base = MainActivity.baseDir();
        sv = new SurfaceView(this);
        sv.getHolder().addCallback(this);
        setContentView(sv);
        hideBars();
        sv.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View v, MotionEvent e) { return touch(e); }
        });
    }

    void hideBars() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    String sav() { return new File(base, "saves/" + name + ".sav").getAbsolutePath(); }
    String state() { return new File(base, "states/" + name + ".state").getAbsolutePath(); }

    // ---------- ciclo de vida ----------
    @Override protected void onResume() { super.onResume(); hideBars(); resumed = true; tryStart(); }
    @Override protected void onPause() { resumed = false; stop(); super.onPause(); }
    @Override public void surfaceCreated(SurfaceHolder h) { holder = h; surf = true; tryStart(); }
    @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int hh) { sw = w; sh = hh; layout(); }
    @Override public void surfaceDestroyed(SurfaceHolder h) { surf = false; stop(); }

    void layout() {
        if (sw == 0 || sh == 0) return;
        float w = Math.min(sw * 0.58f, sh * 0.92f * 1.5f), hh = w / 1.5f;
        float cx = sw / 2f, cy = sh * 0.47f;
        screen.set(cx - w / 2, cy - hh / 2, cx + w / 2, cy + hh / 2);
    }

    boolean loadRom() {
        try {
            if (!Native.ready) {
                String core = getApplicationInfo().nativeLibraryDir + "/libmgba_core.so";
                new File(base, "system").mkdirs();
                Native.ready = Native.init(core, new File(base, "saves").getAbsolutePath());
                if (!Native.ready) { Toast.makeText(this, "Falha ao carregar o núcleo mGBA", Toast.LENGTH_LONG).show(); return false; }
            }
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            InputStream in = new FileInputStream(romPath);
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            if (!Native.load(bo.toByteArray(), romPath)) { Toast.makeText(this, "ROM inválida", Toast.LENGTH_LONG).show(); return false; }
            Native.loadSram(sav());
            loaded = true;
            bmp = Bitmap.createBitmap(240, 160, Bitmap.Config.ARGB_8888);
            int rate = (int) Native.rate();
            int min = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
            at = new AudioTrack(AudioManager.STREAM_MUSIC, rate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT,
                    Math.max(min * 2, 16384), AudioTrack.MODE_STREAM);
            at.play();
            return true;
        } catch (Exception e) {
            Toast.makeText(this, "Erro: " + e.getMessage(), Toast.LENGTH_LONG).show();
            return false;
        }
    }

    synchronized void tryStart() {
        if (!resumed || !surf || running) return;
        layout();
        if (!loadRom()) { finish(); return; }
        running = true;
        th = new Thread(new Runnable() { public void run() { loop(); } }, "emu");
        th.start();
    }

    synchronized void stop() {
        running = false;
        if (th != null) { try { th.join(); } catch (InterruptedException ignored) {} th = null; }
        if (loaded) {
            Native.saveSram(sav());
            Native.unload();
            loaded = false;
        }
        if (at != null) { try { at.stop(); at.release(); } catch (Exception ignored) {} at = null; }
    }

    // ---------- laço principal ----------
    void loop() {
        final long frameNs = 16742706L;
        long next = System.nanoTime();
        short[] ab = new short[4096];
        long lastSave = System.currentTimeMillis();
        while (running) {
            if (paused) { try { Thread.sleep(30); } catch (InterruptedException ignored) {} next = System.nanoTime(); continue; }
            Native.input(touchMask | keyMask);
            Native.run();
            Native.draw(bmp);
            int n = Native.audio(ab);
            if (n > 0 && at != null) at.write(ab, 0, n);
            drawFrame();
            long now = System.currentTimeMillis();
            if (now - lastSave > 30000) { Native.saveSram(sav()); lastSave = now; }
            next += frameNs;
            long d = next - System.nanoTime();
            if (d > 0) { try { Thread.sleep(d / 1000000, (int) (d % 1000000)); } catch (InterruptedException ignored) {} }
            else if (d < -100000000L) next = System.nanoTime();
        }
    }

    void drawFrame() {
        if (holder == null) return;
        Canvas c = holder.lockCanvas();
        if (c == null) return;
        try {
            c.drawColor(Color.BLACK);
            // a imagem vem de cabeça para baixo: linha 0 do bitmap = base da tela.
            // inclinação = topo mais estreito que a base (perspectiva)
            float inset = screen.width() * TILT_INSET[tilt];
            dstPts[0] = screen.left;          dstPts[1] = screen.bottom;  // (0,0)     -> base esquerda
            dstPts[2] = screen.right;         dstPts[3] = screen.bottom;  // (240,0)   -> base direita
            dstPts[4] = screen.right - inset; dstPts[5] = screen.top;     // (240,160) -> topo direito
            dstPts[6] = screen.left + inset;  dstPts[7] = screen.top;     // (0,160)   -> topo esquerdo
            m.reset();
            m.setPolyToPoly(srcPts, 0, dstPts, 0, 4);
            c.drawBitmap(bmp, m, fp);
            drawControls(c);
        } finally { holder.unlockCanvasAndPost(c); }
    }

    // ---------- controles na tela ----------
    float dpx() { return sw * 0.13f; }
    float dpy() { return sh * 0.64f; }
    float dpr() { return sh * 0.2f; }
    float[] abtn(int i) { return i == 0 ? new float[]{sw * 0.92f, sh * 0.52f, sh * 0.09f} : new float[]{sw * 0.82f, sh * 0.66f, sh * 0.09f}; }
    RectF lr(int i) { float w = sw * 0.14f, h = sh * 0.12f; return i == 0 ? new RectF(sw * 0.02f, sh * 0.04f, sw * 0.02f + w, sh * 0.04f + h) : new RectF(sw * 0.98f - w, sh * 0.04f, sw * 0.98f, sh * 0.04f + h); }
    RectF ss(int i) { float w = sw * 0.09f, h = sh * 0.09f; float x = i == 0 ? sw * 0.38f : sw * 0.53f; return new RectF(x, sh * 0.88f, x + w, sh * 0.88f + h); }
    RectF menuBtn() { float w = sw * 0.08f; return new RectF(sw / 2f - w / 2, sh * 0.01f, sw / 2f + w / 2, sh * 0.09f); }

    void drawControls(Canvas c) {
        p.setTypeface(pixy);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(4); p.setColor(0x887B2FFF);
        float x = dpx(), y = dpy(), r = dpr();
        c.drawCircle(x, y, r, p);
        p.setStyle(Paint.Style.FILL); p.setColor(0x447B2FFF);
        c.drawRoundRect(x - r, y - r * 0.32f, x + r, y + r * 0.32f, 18, 18, p);
        c.drawRoundRect(x - r * 0.32f, y - r, x + r * 0.32f, y + r, 18, 18, p);
        for (int i = 0; i < 2; i++) {
            float[] a = abtn(i);
            boolean on = (touchMask & (1 << (i == 0 ? A : B))) != 0;
            p.setStyle(Paint.Style.FILL); p.setColor(on ? 0xAA7B2FFF : 0x447B2FFF); c.drawCircle(a[0], a[1], a[2], p);
            p.setStyle(Paint.Style.STROKE); p.setColor(0xAA7B2FFF); c.drawCircle(a[0], a[1], a[2], p);
            p.setStyle(Paint.Style.FILL); p.setColor(0xCCFFFFFF); p.setTextAlign(Paint.Align.CENTER); p.setTextSize(a[2] * 1.1f);
            c.drawText(i == 0 ? "A" : "B", a[0], a[1] + a[2] * 1.1f * 0.245f, p);
        }
        String[] lbl = {"L", "R"};
        for (int i = 0; i < 2; i++) {
            RectF q = lr(i);
            p.setStyle(Paint.Style.FILL); p.setColor(0x447B2FFF); c.drawRoundRect(q, 20, 20, p);
            p.setColor(0xCCFFFFFF); p.setTextAlign(Paint.Align.CENTER); p.setTextSize(q.height() * 0.6f);
            c.drawText(lbl[i], q.centerX(), q.centerY() + q.height() * 0.6f * 0.245f, p);
        }
        String[] sl = {"SELECT", "START"};
        for (int i = 0; i < 2; i++) {
            RectF q = ss(i);
            p.setStyle(Paint.Style.FILL); p.setColor(0x447B2FFF); c.drawRoundRect(q, 20, 20, p);
            p.setColor(0xCCFFFFFF); p.setTextAlign(Paint.Align.CENTER); p.setTextSize(q.height() * 0.36f);
            c.drawText(sl[i], q.centerX(), q.centerY() + q.height() * 0.36f * 0.245f, p);
        }
        RectF q = menuBtn();
        p.setStyle(Paint.Style.FILL); p.setColor(0x447B2FFF); c.drawRoundRect(q, 20, 20, p);
        p.setColor(0xCCFFFFFF);
        for (int k = -1; k <= 1; k++) c.drawRect(q.centerX() - q.width() * 0.25f, q.centerY() + k * q.height() * 0.22f - 3, q.centerX() + q.width() * 0.25f, q.centerY() + k * q.height() * 0.22f + 3, p);
    }

    boolean touch(MotionEvent e) {
        int act = e.getActionMasked();
        if (act == MotionEvent.ACTION_DOWN || act == MotionEvent.ACTION_POINTER_DOWN) {
            int i = e.getActionIndex();
            if (menuBtn().contains(e.getX(i), e.getY(i))) { showMenu(); return true; }
        }
        int mask = 0;
        if (act != MotionEvent.ACTION_UP && act != MotionEvent.ACTION_CANCEL) {
            for (int i = 0; i < e.getPointerCount(); i++) {
                if (act == MotionEvent.ACTION_POINTER_UP && i == e.getActionIndex()) continue;
                float x = e.getX(i), y = e.getY(i);
                float dx = x - dpx(), dy = y - dpy(), r = dpr();
                float dist = (float) Math.hypot(dx, dy);
                if (dist < r * 1.4f && dist > r * 0.12f) {
                    if (dx > r * 0.3f) mask |= 1 << RIGHT;
                    if (dx < -r * 0.3f) mask |= 1 << LEFT;
                    if (dy > r * 0.3f) mask |= 1 << DOWN;
                    if (dy < -r * 0.3f) mask |= 1 << UP;
                }
                float[] a = abtn(0), b = abtn(1);
                if (Math.hypot(x - a[0], y - a[1]) < a[2] * 1.35f) mask |= 1 << A;
                if (Math.hypot(x - b[0], y - b[1]) < b[2] * 1.35f) mask |= 1 << B;
                if (lr(0).contains(x, y)) mask |= 1 << L;
                if (lr(1).contains(x, y)) mask |= 1 << R;
                if (ss(0).contains(x, y)) mask |= 1 << SELECT;
                if (ss(1).contains(x, y)) mask |= 1 << START;
            }
        }
        touchMask = mask;
        return true;
    }

    // ---------- menu ----------
    void showMenu() {
        paused = true;
        final String[] items = {"Continuar", "Salvar estado", "Carregar estado", "Reiniciar", "Inclinação: " + TILT_NAMES[tilt], "Sair"};
        new AlertDialog.Builder(this).setTitle("GBA").setItems(items, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                if (w == 1) Toast.makeText(EmuActivity.this, Native.saveState(state()) ? "Estado salvo" : "Falha ao salvar", Toast.LENGTH_SHORT).show();
                else if (w == 2) Toast.makeText(EmuActivity.this, Native.loadState(state()) ? "Estado carregado" : "Sem estado salvo", Toast.LENGTH_SHORT).show();
                else if (w == 3) Native.reset();
                else if (w == 4) {
                    tilt = (tilt + 1) % TILT_NAMES.length;
                    getSharedPreferences("gba", MODE_PRIVATE).edit().putInt("tilt", tilt).apply();
                    Toast.makeText(EmuActivity.this, "Inclinação: " + TILT_NAMES[tilt], Toast.LENGTH_SHORT).show();
                }
                else if (w == 5) { paused = false; finish(); return; }
                paused = false; hideBars();
            }
        }).setOnCancelListener(new DialogInterface.OnCancelListener() {
            public void onCancel(DialogInterface d) { paused = false; hideBars(); }
        }).show();
    }

    int keyBit(int k) {
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_UP: return UP;
            case KeyEvent.KEYCODE_DPAD_DOWN: return DOWN;
            case KeyEvent.KEYCODE_DPAD_LEFT: return LEFT;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return RIGHT;
            case KeyEvent.KEYCODE_BUTTON_A: return A;
            case KeyEvent.KEYCODE_BUTTON_B: return B;
            case KeyEvent.KEYCODE_BUTTON_L1: return L;
            case KeyEvent.KEYCODE_BUTTON_R1: return R;
            case KeyEvent.KEYCODE_BUTTON_START: return START;
            case KeyEvent.KEYCODE_BUTTON_SELECT: return SELECT;
        }
        return -1;
    }

    @Override public boolean onKeyDown(int k, KeyEvent e) {
        if (k == KeyEvent.KEYCODE_BACK) { showMenu(); return true; }
        int bit = keyBit(k);
        if (bit >= 0) { keyMask |= 1 << bit; return true; }
        return super.onKeyDown(k, e);
    }

    @Override public boolean onKeyUp(int k, KeyEvent e) {
        int bit = keyBit(k);
        if (bit >= 0) { keyMask &= ~(1 << bit); return true; }
        return super.onKeyUp(k, e);
    }
}
