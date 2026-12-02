package org.gba.emulator;

import android.content.Context;
import android.graphics.*;
import android.os.Handler;
import android.view.GestureDetector;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ShellView extends View {
    public static class Game {
        public File file; public String title; public int genre; public Bitmap cover; public boolean coverTried;
    }
    public interface Listener {
        void onOpen(Game g);
        void onOptions();
        void onLongGame(Game g);
    }

    static final float W = 1651f, H = 953f;
    static final String[] GENRES = {"Todos os Jogos", "Aventura", "RPG", "Ação", "Esporte", "Plataforma", "Puzzle", "Corrida"};
    static final float CAP = 0.49f;   // altura das maiúsculas da PIXY em relação ao tamanho
    static final int LAV = 0xFFB57BFF;

    final List<Game> all = new ArrayList<>();
    final List<Game> shown = new ArrayList<>();
    Listener listener;
    File coversDir;
    int sel = 0, top = 0, genre = 0;
    float scrollAcc = 0, sc = 1, ox = 0, oy = 0;
    String pressed = "";
    final Handler handler = new Handler();
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint bmpPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    final RectF r = new RectF();
    final GestureDetector gd;
    final Typeface pixy;
    final Bitmap bg, gameN, gameS, genN, genS;
    final Bitmap[] icons = new Bitmap[8];
    Canvas cv;

    Bitmap res(String name) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inScaled = false;
        int id = getResources().getIdentifier(name, "drawable", getContext().getPackageName());
        return BitmapFactory.decodeResource(getResources(), id, o);
    }

    public ShellView(Context c) {
        super(c);
        setFocusable(true);
        pixy = Typeface.createFromAsset(c.getAssets(), "pixy.ttf");
        bg = res("shell_bg"); gameN = res("spr_game_n"); gameS = res("spr_game_s"); genN = res("spr_gen_n"); genS = res("spr_gen_s");
        for (int i = 0; i < 8; i++) icons[i] = res("ic_g" + i);
        gd = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { return true; }
            @Override public boolean onSingleTapUp(MotionEvent e) { tap(vx(e.getX()), vy(e.getY())); return true; }
            @Override public void onLongPress(MotionEvent e) {
                int i = gameRowAt(vx(e.getX()), vy(e.getY()));
                if (i >= 0 && listener != null) { sel = i; invalidate(); listener.onLongGame(shown.get(i)); }
            }
            @Override public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
                if (a == null || vx(a.getX()) > 820) return false;
                scrollAcc += dy / sc;
                while (scrollAcc > 60) { scrollAcc -= 60; top++; }
                while (scrollAcc < -60) { scrollAcc += 60; top--; }
                clampTop();
                invalidate();
                return true;
            }
        });
    }

    public void setListener(Listener l) { listener = l; }
    public void setCoversDir(File d) { coversDir = d; }

    public void setGames(List<Game> g) {
        Game keep = selected();
        all.clear(); all.addAll(g);
        refilter(keep);
    }

    public void refilter(Game keep) {
        shown.clear();
        for (Game g : all) if (genre == 0 || g.genre == genre) shown.add(g);
        sel = keep != null && shown.contains(keep) ? shown.indexOf(keep) : 0;
        top = 0;
        ensureVisible();
        invalidate();
    }

    public Game selected() { return sel >= 0 && sel < shown.size() ? shown.get(sel) : null; }

    void clampTop() { top = Math.max(0, Math.min(top, Math.max(0, shown.size() - 5))); }
    void ensureVisible() { if (sel < top) top = sel; if (sel > top + 4) top = sel - 4; clampTop(); }
    void moveSel(int d) { if (shown.isEmpty()) return; sel = Math.max(0, Math.min(shown.size() - 1, sel + d)); ensureVisible(); invalidate(); }
    void moveGenre(int d) { genre = (genre + d + GENRES.length) % GENRES.length; refilter(null); }
    void openSel() { Game g = selected(); if (g != null && listener != null) listener.onOpen(g); }
    void options() { if (listener != null) listener.onOptions(); }

    float vx(float x) { return (x - ox) / sc; }
    float vy(float y) { return (y - oy) / sc; }

    int gameRowAt(float x, float y) {
        if (x < 372 || x > 806) return -1;
        for (int i = 0; i < 5; i++) {
            float y0 = 190 + i * 122;
            if (y >= y0 && y <= y0 + 112 && top + i < shown.size()) return top + i;
        }
        return -1;
    }

    // ----- botões do aparelho -----
    String hotspot(float x, float y) {
        if (x >= 135 && x <= 217 && y >= 285 && y <= 360) return "up";
        if (x >= 135 && x <= 217 && y >= 426 && y <= 500) return "down";
        if (x >= 66 && x <= 142 && y >= 355 && y <= 432) return "left";
        if (x >= 210 && x <= 288 && y >= 355 && y <= 432) return "right";
        if (Math.hypot(x - 1548, y - 368) < 62) return "a";
        if (Math.hypot(x - 1415, y - 425) < 62) return "b";
        if (x >= 108 && x <= 296 && y >= 566 && y <= 638) return "start";
        if (x >= 108 && x <= 296 && y >= 660 && y <= 732) return "select";
        if (y >= 175 && y <= 232 && x >= 865 && x <= 1305) return x < 1085 ? "l" : "r";
        if (x >= 1062 && x <= 1318 && y >= 816 && y <= 878) return "opt";
        return "";
    }

    void press(String h) {
        switch (h) {
            case "up": moveSel(-1); break;
            case "down": moveSel(1); break;
            case "left": case "l": moveGenre(-1); break;
            case "right": case "r": moveGenre(1); break;
            case "a": openSel(); break;
            case "b": if (genre != 0) { genre = 0; refilter(null); } break;
            case "start": case "opt": options(); break;
            case "select": { Game g = selected(); if (g != null && listener != null) listener.onLongGame(g); break; }
        }
    }

    void tap(float x, float y) {
        String h = hotspot(x, y);
        if (!h.isEmpty()) { press(h); return; }
        int gi = gameRowAt(x, y);
        if (gi >= 0) { if (gi == sel) openSel(); else { sel = gi; invalidate(); } return; }
        if (x >= 857 && x <= 1269) {
            for (int i = 0; i < GENRES.length; i++) {
                float y0 = 258 + i * 62.5f;
                if (y >= y0 && y <= y0 + 58) { if (genre != i) { genre = i; refilter(null); } return; }
            }
        }
    }

    public boolean handleKey(int k) {
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_UP: press("up"); return true;
            case KeyEvent.KEYCODE_DPAD_DOWN: press("down"); return true;
            case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_BUTTON_L1: press("l"); return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT: case KeyEvent.KEYCODE_BUTTON_R1: press("r"); return true;
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_BUTTON_A: case KeyEvent.KEYCODE_ENTER: press("a"); return true;
            case KeyEvent.KEYCODE_BUTTON_B: press("b"); return true;
            case KeyEvent.KEYCODE_BUTTON_SELECT: press("select"); return true;
            case KeyEvent.KEYCODE_BUTTON_START: case KeyEvent.KEYCODE_MENU: press("start"); return true;
        }
        return false;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) { pressed = hotspot(vx(e.getX()), vy(e.getY())); invalidate(); }
        if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) {
            handler.postDelayed(new Runnable() { public void run() { pressed = ""; invalidate(); } }, 120);
        }
        return gd.onTouchEvent(e);
    }

    Bitmap coverOf(Game g) {
        if (!g.coverTried) {
            g.coverTried = true;
            if (coversDir != null) {
                String base = g.file.getName();
                int dot = base.lastIndexOf('.');
                if (dot > 0) base = base.substring(0, dot);
                for (String ext : new String[]{".png", ".jpg", ".jpeg", ".webp"}) {
                    File f = new File(coversDir, base + ext);
                    if (f.exists()) {
                        BitmapFactory.Options o = new BitmapFactory.Options();
                        o.inJustDecodeBounds = true;
                        BitmapFactory.decodeFile(f.getPath(), o);
                        int s = 1;
                        while (o.outWidth / (s * 2) >= 256) s *= 2;
                        o = new BitmapFactory.Options();
                        o.inSampleSize = s;
                        g.cover = BitmapFactory.decodeFile(f.getPath(), o);
                        break;
                    }
                }
            }
        }
        return g.cover;
    }

    // ---------- texto PIXY (a fonte não tem acentos: desenhados à mão) ----------
    static char baseOf(char c) {
        switch (c) {
            case 'Á': case 'À': case 'Â': case 'Ã': case 'Ä': return 'A';
            case 'É': case 'È': case 'Ê': return 'E';
            case 'Í': case 'Ì': return 'I';
            case 'Ó': case 'Ò': case 'Ô': case 'Õ': return 'O';
            case 'Ú': case 'Ù': return 'U';
            case 'Ç': return 'C';
        }
        return c;
    }
    static int markOf(char c) {   // 1 agudo, 2 circunflexo, 3 til, 4 cedilha, 5 grave
        switch (c) {
            case 'Á': case 'É': case 'Í': case 'Ó': case 'Ú': return 1;
            case 'Â': case 'Ê': case 'Ô': return 2;
            case 'Ã': case 'Õ': return 3;
            case 'Ç': return 4;
            case 'À': case 'È': case 'Ì': case 'Ò': case 'Ù': return 5;
        }
        return 0;
    }

    float pxWidth(String s, float size) {
        p.setTypeface(pixy); p.setTextSize(size);
        float w = 0;
        for (int i = 0; i < s.length(); i++) w += p.measureText(String.valueOf(baseOf(s.charAt(i))));
        return w;
    }

    /** x = início (LEFT) ou centro (CENTER); y = linha de base. */
    void px(String s, float x, float y, float size, int color, boolean center) {
        s = s.toUpperCase(Locale.ROOT);
        float w = pxWidth(s, size);
        float cx = center ? x - w / 2 : x;
        p.setStyle(Paint.Style.FILL); p.setColor(color); p.setTextAlign(Paint.Align.LEFT);
        p.setTypeface(pixy); p.setTextSize(size);
        float sw = Math.max(2f, size * 0.075f), m = size * 0.16f, gap = size * 0.07f, capTop = y - size * CAP;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            char b = baseOf(ch);
            String bs = String.valueOf(b);
            float adv = p.measureText(bs);
            p.setStyle(Paint.Style.FILL);
            cv.drawText(bs, cx, y, p);
            int mk = markOf(ch);
            if (mk != 0) {
                float mx = cx + adv * 0.46f, my = capTop - gap;
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(sw); p.setStrokeCap(Paint.Cap.SQUARE);
                Path q = new Path();
                if (mk == 1) { q.moveTo(mx - m * 0.4f, my); q.lineTo(mx + m * 0.7f, my - m); }
                else if (mk == 5) { q.moveTo(mx + m * 0.4f, my); q.lineTo(mx - m * 0.7f, my - m); }
                else if (mk == 2) { q.moveTo(mx - m, my); q.lineTo(mx, my - m); q.lineTo(mx + m, my); }
                else if (mk == 3) { q.moveTo(mx - m, my - m * 0.2f); q.lineTo(mx - m * 0.4f, my - m); q.lineTo(mx + m * 0.4f, my - m * 0.2f); q.lineTo(mx + m, my - m); }
                else { q.moveTo(mx, y + gap * 0.5f); q.lineTo(mx, y + m * 0.9f); q.lineTo(mx - m * 0.8f, y + m * 1.4f); }
                cv.drawPath(q, p);
                p.setStyle(Paint.Style.FILL);
            }
            cx += adv;
        }
    }

    float capOff(float size) { return size * CAP / 2f; }

    List<String> wrapPx(String t, float size, float maxW) {
        t = t.toUpperCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        String cur = "";
        for (String wd : t.split(" ")) {
            String test = cur.isEmpty() ? wd : cur + " " + wd;
            if (pxWidth(test, size) <= maxW || cur.isEmpty()) cur = test;
            else { out.add(cur); cur = wd; }
        }
        if (!cur.isEmpty()) out.add(cur);
        if (out.size() > 2) {
            String l2 = out.get(1) + " " + out.get(2);
            while (l2.length() > 1 && pxWidth(l2 + "..", size) > maxW) l2 = l2.substring(0, l2.length() - 1);
            out = new ArrayList<>(out.subList(0, 1)); out.add(l2 + "..");
        }
        for (int i = 0; i < out.size(); i++) {
            String l = out.get(i);
            while (l.length() > 1 && pxWidth(l, size) > maxW) l = l.substring(0, l.length() - 1);
            out.set(i, l);
        }
        return out;
    }

    void overlayRound(float l, float t, float rr, float b, float rad) {
        r.set(l, t, rr, b);
        p.setStyle(Paint.Style.FILL); p.setColor(0x77C9A6FF);
        cv.drawRoundRect(r, rad, rad, p);
    }

    @Override protected void onDraw(Canvas c) {
        cv = c;
        c.drawColor(Color.BLACK);
        sc = Math.min(getWidth() / W, getHeight() / H);
        ox = (getWidth() - W * sc) / 2; oy = (getHeight() - H * sc) / 2;
        c.save(); c.translate(ox, oy); c.scale(sc, sc);
        r.set(0, 0, W, H);
        c.drawBitmap(bg, null, r, bmpPaint);

        // títulos
        p.setShadowLayer(14, 0, 0, 0xFF7B2FFF);
        p.setTypeface(pixy);
        for (int k = 0; k < 2; k++) {
            float tx = k == 0 ? 570 : 1112, size = 54, base = 143;
            p.setShader(new LinearGradient(0, base - 30, 0, base, 0xFFFFFFFF, 0xFFA97BFF, Shader.TileMode.CLAMP));
            px(k == 0 ? "JOGOS" : "GÊNEROS", tx, base, size, Color.WHITE, true);
            p.setShader(null);
        }
        p.clearShadowLayer();

        // dica L / R
        {
            float size = 22, base = 203 + capOff(size), gap = 9, kw = 36, kh = 30;
            float w1 = pxWidth("APERTE", size), w2 = pxWidth("OU", size), w3 = pxWidth("PARA MUDAR", size);
            float total = w1 + gap + kw + gap + w2 + gap + kw + gap + w3;
            float x = 1085 - total / 2;
            px("APERTE", x, base, size, Color.WHITE, false); x += w1 + gap;
            p.setStyle(Paint.Style.FILL); p.setColor(Color.WHITE); r.set(x, 188, x + kw, 188 + kh); c.drawRoundRect(r, 8, 8, p);
            px("L", x + kw / 2, base, size, Color.BLACK, true); x += kw + gap;
            px("OU", x, base, size, Color.WHITE, false); x += w2 + gap;
            p.setStyle(Paint.Style.FILL); p.setColor(Color.WHITE); r.set(x, 188, x + kw, 188 + kh); c.drawRoundRect(r, 8, 8, p);
            px("R", x + kw / 2, base, size, Color.BLACK, true); x += kw + gap;
            px("PARA MUDAR", x, base, size, Color.WHITE, false);
        }

        // jogos
        if (shown.isEmpty()) {
            px("NENHUMA ROM", 590, 340, 36, Color.WHITE, true);
            px("COLOQUE SEUS .GBA EM", 590, 410, 24, LAV, true);
            px("GBA/ROMS", 590, 455, 34, Color.WHITE, true);
        }
        for (int i = 0; i < 5 && top + i < shown.size(); i++) {
            Game g = shown.get(top + i);
            boolean s = top + i == sel;
            float y0 = 190 + i * 122;
            c.drawBitmap(s ? gameS : gameN, 372 - 16, y0 - 16, bmpPaint);
            r.set(381, y0 + 8, 493, y0 + 104);
            Bitmap cvb = coverOf(g);
            if (cvb != null) {
                float sx = r.width() / cvb.getWidth(), sy = r.height() / cvb.getHeight(), k = Math.max(sx, sy);
                float w = r.width() / k, h = r.height() / k;
                Rect srcR = new Rect((int) ((cvb.getWidth() - w) / 2), (int) ((cvb.getHeight() - h) / 2), (int) ((cvb.getWidth() + w) / 2), (int) ((cvb.getHeight() + h) / 2));
                c.drawBitmap(cvb, srcR, r, bmpPaint);
            } else {
                p.setStyle(Paint.Style.FILL);
                p.setShader(new LinearGradient(r.left, r.top, r.right, r.bottom, 0xFF4A1BA8, 0xFF1A0B3D, Shader.TileMode.CLAMP));
                c.drawRoundRect(r, 8, 8, p); p.setShader(null);
                String ini = g.title.length() >= 2 ? g.title.substring(0, 2) : g.title;
                px(ini, r.centerX(), r.centerY() + capOff(44), 44, Color.WHITE, true);
            }
            float size = 34;
            List<String> ln = wrapPx(g.title, size, 275);
            float cy = y0 + 56;
            if (ln.size() == 1) px(ln.get(0), 515, cy + capOff(size), size, Color.WHITE, false);
            else { px(ln.get(0), 515, cy - 22 + capOff(size), size, Color.WHITE, false); px(ln.get(1), 515, cy + 22 + capOff(size), size, Color.WHITE, false); }
            if (s) {
                p.setStyle(Paint.Style.FILL); p.setColor(0xFFA070FF);
                Path t = new Path(); t.moveTo(332, y0 + 28); t.lineTo(358, y0 + 56); t.lineTo(332, y0 + 84); t.close(); c.drawPath(t, p);
            }
        }

        // gêneros
        for (int i = 0; i < GENRES.length; i++) {
            boolean s = i == genre;
            float y0 = 258 + i * 62.5f;
            c.drawBitmap(s ? genS : genN, 857 - 16, y0 - 16, bmpPaint);
            c.drawBitmap(icons[i], 884, y0 + 29 - 26, bmpPaint);
            float size = 30;
            px(GENRES[i], 968, y0 + 29 + capOff(size), size, Color.WHITE, false);
        }

        // START / SELECT (levemente inclinados como no aparelho)
        for (int k = 0; k < 2; k++) {
            float cx = k == 0 ? 172 : 168, cy = k == 0 ? 603 : 696;
            c.save(); c.rotate(-8, cx, cy);
            px(k == 0 ? "START" : "SELECT", cx, cy + capOff(26), 26, 0xFFB9B6D6, true);
            c.restore();
        }
        // A / B
        px("A", 1548, 368 + capOff(76), 76, 0xFFB9B6D6, true);
        px("B", 1415, 425 + capOff(76), 76, 0xFFB9B6D6, true);
        // POWER
        px("POWER", 1460, 168 + capOff(28), 28, 0xFF8A8A8E, false);
        // START : OPÇÕES
        {
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2.5f); p.setColor(0xFFB57BFF);
            r.set(1085, 833, 1167, 862); c.drawRoundRect(r, 14, 14, p);
            px("START", 1126, 847.5f + capOff(20), 20, Color.WHITE, true);
            px(":", 1186, 847.5f + capOff(26), 26, Color.WHITE, false);
            px("OPÇÕES", 1210, 847.5f + capOff(26), 26, Color.WHITE, false);
        }

        // feedback visual dos botões
        switch (pressed) {
            case "up": overlayRound(135, 285, 217, 360, 18); break;
            case "down": overlayRound(135, 426, 217, 500, 18); break;
            case "left": overlayRound(66, 355, 142, 432, 18); break;
            case "right": overlayRound(210, 355, 288, 432, 18); break;
            case "a": p.setStyle(Paint.Style.FILL); p.setColor(0x77C9A6FF); c.drawCircle(1548, 368, 54, p); break;
            case "b": p.setStyle(Paint.Style.FILL); p.setColor(0x77C9A6FF); c.drawCircle(1415, 425, 54, p); break;
            case "start": overlayRound(112, 572, 290, 632, 30); break;
            case "select": overlayRound(112, 665, 290, 725, 30); break;
            case "l": overlayRound(865, 176, 1085, 232, 28); break;
            case "r": overlayRound(1085, 176, 1305, 232, 28); break;
            case "opt": overlayRound(1065, 820, 1315, 874, 27); break;
        }
        c.restore();
    }
}
