package org.gba.emulator;

import android.content.Context;
import android.graphics.*;
import android.view.GestureDetector;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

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
    static final String[] ICONS = {"", "⭐", "⚔️", "🎮", "🏆", "👾", "🧩", "🏁"};
    static final int PURPLE = 0xFF7B2FFF, PURPLE_L = 0xFFB57BFF, PURPLE_D = 0xFF4A1BA8;

    final List<Game> all = new ArrayList<>();
    final List<Game> shown = new ArrayList<>();
    Listener listener;
    File coversDir;
    int sel = 0, top = 0, genre = 0;
    float scrollAcc = 0;
    float sc = 1, ox = 0, oy = 0;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final RectF r = new RectF();
    final GestureDetector gd;

    public ShellView(Context c) {
        super(c);
        setFocusable(true);
        gd = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { return true; }
            @Override public boolean onSingleTapUp(MotionEvent e) { tap(vx(e.getX()), vy(e.getY())); return true; }
            @Override public void onLongPress(MotionEvent e) {
                float x = vx(e.getX()), y = vy(e.getY());
                int i = gameRowAt(x, y);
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
        Game keep = (sel >= 0 && sel < shown.size()) ? shown.get(sel) : null;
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
    void moveGenre(int d) {
        Game keep = selected();
        genre = (genre + d + GENRES.length) % GENRES.length;
        refilter(null);
    }

    float vx(float x) { return (x - ox) / sc; }
    float vy(float y) { return (y - oy) / sc; }

    int gameRowAt(float x, float y) {
        if (x < 372 || x > 803) return -1;
        for (int i = 0; i < 5; i++) {
            float y0 = 190 + i * 122;
            if (y >= y0 && y <= y0 + 112 && top + i < shown.size()) return top + i;
        }
        return -1;
    }

    void tap(float x, float y) {
        int gi = gameRowAt(x, y);
        if (gi >= 0) {
            if (gi == sel && listener != null) listener.onOpen(shown.get(gi));
            else { sel = gi; invalidate(); }
            return;
        }
        if (x >= 857 && x <= 1265) {
            for (int i = 0; i < GENRES.length; i++) {
                float y0 = 258 + i * 62.5f;
                if (y >= y0 && y <= y0 + 58) { if (genre != i) { genre = i; refilter(null); } return; }
            }
        }
        if (y >= 175 && y <= 232 && x >= 865 && x <= 1305) { moveGenre(x < 1085 ? -1 : 1); return; }
        float dx = x - 176, dy = y - 393;
        if (Math.abs(dx) < 110 && Math.abs(dy) < 110) {
            if (Math.abs(dy) > Math.abs(dx)) moveSel(dy < 0 ? -1 : 1); else moveGenre(dx < 0 ? -1 : 1);
            return;
        }
        if (Math.hypot(x - 1548, y - 368) < 65) { Game g = selected(); if (g != null && listener != null) listener.onOpen(g); return; }
        if (x >= 100 && x <= 300 && y >= 560 && y <= 640) { if (listener != null) listener.onOptions(); return; }
        if (x >= 1060 && x <= 1320 && y >= 815 && y <= 878) { if (listener != null) listener.onOptions(); }
    }

    public boolean handleKey(int k) {
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_UP: moveSel(-1); return true;
            case KeyEvent.KEYCODE_DPAD_DOWN: moveSel(1); return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_BUTTON_L1: moveGenre(-1); return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_BUTTON_R1: moveGenre(1); return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_BUTTON_A:
            case KeyEvent.KEYCODE_ENTER: { Game g = selected(); if (g != null && listener != null) listener.onOpen(g); return true; }
            case KeyEvent.KEYCODE_BUTTON_START:
            case KeyEvent.KEYCODE_MENU: if (listener != null) listener.onOptions(); return true;
        }
        return false;
    }

    @Override public boolean onTouchEvent(MotionEvent e) { return gd.onTouchEvent(e); }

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

    void box(float l, float t, float rr, float b, float rad, int fill, int stroke, float sw) {
        r.set(l, t, rr, b);
        p.setStyle(Paint.Style.FILL); p.setColor(fill);
        canvasRef.drawRoundRect(r, rad, rad, p);
        if (stroke != 0) {
            p.setStyle(Paint.Style.STROKE);
            p.setColor((stroke & 0x00FFFFFF) | 0x55000000); p.setStrokeWidth(sw + 6);
            canvasRef.drawRoundRect(r, rad, rad, p);
            p.setColor(stroke); p.setStrokeWidth(sw);
            canvasRef.drawRoundRect(r, rad, rad, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    void text(String s, float x, float y, float size, int color, Paint.Align a, boolean bold) {
        p.setStyle(Paint.Style.FILL);
        p.setTextSize(size); p.setColor(color); p.setTextAlign(a);
        p.setTypeface(Typeface.create(Typeface.MONOSPACE, bold ? Typeface.BOLD : Typeface.NORMAL));
        canvasRef.drawText(s, x, y, p);
    }

    Canvas canvasRef;

    @Override protected void onDraw(Canvas c) {
        canvasRef = c;
        c.drawColor(Color.BLACK);
        sc = Math.min(getWidth() / W, getHeight() / H);
        ox = (getWidth() - W * sc) / 2; oy = (getHeight() - H * sc) / 2;
        c.save(); c.translate(ox, oy); c.scale(sc, sc);

        box(5, 5, 1646, 945, 130, 0xFF0B0B0F, PURPLE, 6);
        box(315, 85, 1335, 795, 70, Color.BLACK, 0xFF22222C, 4);
        p.setStyle(Paint.Style.FILL); p.setColor(PURPLE); c.drawRect(826, 105, 830, 775, p);

        // títulos
        text("🎮", 350, 150, 60, Color.WHITE, Paint.Align.LEFT, false);
        text("JOGOS", 465, 152, 66, PURPLE_L, Paint.Align.LEFT, true);
        text("⭐", 900, 150, 60, Color.WHITE, Paint.Align.LEFT, false);
        text("GÊNEROS", 1000, 152, 66, PURPLE_L, Paint.Align.LEFT, true);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(10); p.setColor(PURPLE);
        for (int i = 0; i < 3; i++) { c.drawLine(715 + i * 28, 160, 745 + i * 28, 120, p); c.drawLine(1235 + i * 28, 160, 1265 + i * 28, 120, p); }

        // lista de jogos
        if (shown.isEmpty()) {
            text("Nenhuma ROM encontrada", 590, 330, 34, Color.WHITE, Paint.Align.CENTER, true);
            text("Coloque seus .gba em", 590, 400, 30, PURPLE_L, Paint.Align.CENTER, false);
            text("GBA/roms", 590, 445, 34, Color.WHITE, Paint.Align.CENTER, true);
        }
        for (int i = 0; i < 5 && top + i < shown.size(); i++) {
            Game g = shown.get(top + i);
            boolean s = top + i == sel;
            float y0 = 190 + i * 122;
            box(372, y0, 803, y0 + 108, 30, s ? 0xFF1A0B3D : Color.BLACK, s ? PURPLE_L : 0xFF6A2BD9, s ? 6 : 3);
            r.set(380, y0 + 6, 492, y0 + 102);
            Bitmap cv = coverOf(g);
            if (cv != null) { c.drawBitmap(cv, null, r, p); }
            else {
                p.setStyle(Paint.Style.FILL);
                p.setShader(new LinearGradient(r.left, r.top, r.right, r.bottom, PURPLE_D, 0xFF1A0B3D, Shader.TileMode.CLAMP));
                c.drawRoundRect(r, 8, 8, p); p.setShader(null);
                String ini = g.title.length() >= 2 ? g.title.substring(0, 2) : g.title;
                text(ini, 436, y0 + 66, 44, Color.WHITE, Paint.Align.CENTER, true);
            }
            String[] ln = wrap(g.title.toUpperCase());
            float ty = ln[1].isEmpty() ? y0 + 66 : y0 + 50;
            text(ln[0], 525, ty, 38, Color.WHITE, Paint.Align.LEFT, true);
            if (!ln[1].isEmpty()) text(ln[1], 525, ty + 40, 38, Color.WHITE, Paint.Align.LEFT, true);
            if (s) { p.setStyle(Paint.Style.FILL); p.setColor(PURPLE_L); Path t = new Path(); t.moveTo(332, y0 + 30); t.lineTo(358, y0 + 54); t.lineTo(332, y0 + 78); t.close(); c.drawPath(t, p); }
        }

        // dica L/R
        box(865, 175, 1305, 232, 28, Color.BLACK, PURPLE, 3);
        text("APERTE", 905, 213, 26, Color.WHITE, Paint.Align.LEFT, true);
        box(995, 190, 1037, 220, 8, Color.WHITE, 0, 0); text("L", 1016, 214, 26, Color.BLACK, Paint.Align.CENTER, true);
        text("OU", 1063, 213, 26, Color.WHITE, Paint.Align.CENTER, true);
        box(1090, 190, 1132, 220, 8, Color.WHITE, 0, 0); text("R", 1111, 214, 26, Color.BLACK, Paint.Align.CENTER, true);
        text("PARA MUDAR", 1142, 213, 26, Color.WHITE, Paint.Align.LEFT, true);

        // gêneros
        for (int i = 0; i < GENRES.length; i++) {
            boolean s = i == genre;
            float y0 = 258 + i * 62.5f;
            box(857, y0, 1265, y0 + 58, 22, s ? 0xFF1A0B3D : Color.BLACK, s ? PURPLE_L : PURPLE, s ? 6 : 3);
            if (i == 0) {
                p.setStyle(Paint.Style.FILL); p.setColor(0xFFE02020); c.drawArc(888, y0 + 6, 936, y0 + 52, 180, 180, true, p);
                p.setColor(Color.WHITE); c.drawArc(888, y0 + 6, 936, y0 + 52, 0, 180, true, p);
                p.setColor(Color.BLACK); c.drawRect(888, y0 + 27, 936, y0 + 31, p);
                p.setColor(Color.WHITE); c.drawCircle(912, y0 + 29, 8, p);
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3); p.setColor(Color.BLACK); c.drawCircle(912, y0 + 29, 8, p);
            } else text(ICONS[i], 912, y0 + 42, 38, Color.WHITE, Paint.Align.CENTER, false);
            text(GENRES[i], 975, y0 + 40, 34, Color.WHITE, Paint.Align.LEFT, i == 0);
        }
        p.setStyle(Paint.Style.FILL); p.setColor(PURPLE);
        Path up = new Path(); up.moveTo(1288, 288); up.lineTo(1318, 288); up.lineTo(1303, 262); up.close(); c.drawPath(up, p);
        Path dn = new Path(); dn.moveTo(1288, 725); dn.lineTo(1318, 725); dn.lineTo(1303, 752); dn.close(); c.drawPath(dn, p);

        // direcional
        box(66, 350, 286, 436, 22, 0xFF14121C, PURPLE, 4);
        box(133, 285, 219, 500, 22, 0xFF14121C, PURPLE, 4);
        p.setStyle(Paint.Style.FILL); p.setColor(0xFF14121C); c.drawRect(140, 357, 212, 429, p);
        p.setColor(0xFF2A2833); c.drawCircle(176, 393, 24, p);

        // A / B
        for (int k = 0; k < 2; k++) {
            float cx = k == 0 ? 1548 : 1415, cy = k == 0 ? 368 : 425;
            p.setStyle(Paint.Style.FILL); p.setColor(0xFF16142A); c.drawCircle(cx, cy, 54, p);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(6); p.setColor(PURPLE); c.drawCircle(cx, cy, 54, p);
            text(k == 0 ? "A" : "B", cx, cy + 20, 58, 0xFFB9B6D6, Paint.Align.CENTER, true);
        }

        // START / SELECT
        for (int k = 0; k < 2; k++) {
            float y0 = k == 0 ? 575 : 668;
            box(112, y0, 290, y0 + 60, 30, 0xFF14121C, PURPLE, 3);
            text(k == 0 ? "START" : "SELECT", 140, y0 + 40, 28, 0xFFB9B6D6, Paint.Align.LEFT, true);
            p.setStyle(Paint.Style.FILL); p.setColor(PURPLE_L); c.drawCircle(265, y0 + 36, 18, p);
        }

        // power
        p.setStyle(Paint.Style.FILL); p.setColor(PURPLE_L); c.drawCircle(1415, 168, 16, p);
        text("POWER", 1458, 180, 28, 0xFF777777, Paint.Align.LEFT, true);

        // marca e opções
        text("GBA", 825, 885, 110, Color.WHITE, Paint.Align.CENTER, true);
        text("EMULATOR", 825, 925, 38, PURPLE, Paint.Align.CENTER, true);
        box(1065, 820, 1315, 874, 27, Color.BLACK, PURPLE, 3);
        box(1085, 835, 1165, 860, 12, Color.BLACK, PURPLE_L, 2);
        text("START", 1125, 855, 22, Color.WHITE, Paint.Align.CENTER, true);
        text(":  OPÇÕES", 1180, 857, 26, Color.WHITE, Paint.Align.LEFT, true);

        c.restore();
    }

    String[] wrap(String t) {
        if (t.length() <= 12) return new String[]{t, ""};
        int best = -1, mid = t.length() / 2;
        for (int i = 0; i < t.length(); i++) if (t.charAt(i) == ' ' && (best < 0 || Math.abs(i - mid) < Math.abs(best - mid))) best = i;
        if (best < 0) return new String[]{t.substring(0, 12), t.substring(12, Math.min(t.length(), 24))};
        String a = t.substring(0, best), b = t.substring(best + 1);
        if (b.length() > 14) b = b.substring(0, 13) + "…";
        if (a.length() > 14) a = a.substring(0, 13) + "…";
        return new String[]{a, b};
    }
}
