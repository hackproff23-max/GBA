package org.gba.emulator;

import android.content.Context;
import android.graphics.*;
import android.os.Handler;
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
        void onRescan();
        void onSetGenre(Game g, int genre);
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
    float sx = 1, sy = 1, su = 1, kx = 1, ky = 1;
    String pressed = "", romsPath = "";
    int mode = 0, osel = 0, otop = 0;   // 0 lista, 1 opções, 2 escolher gênero, 3 pasta
    String[] items = new String[0];
    static final String[] OPTS = {"Atualizar lista", "Definir gênero", "Pasta das ROMs", "Voltar"};
    static final String[] GPICK = {"Sem gênero", "Aventura", "RPG", "Ação", "Esporte", "Plataforma", "Puzzle", "Corrida"};
    Runnable repeat;
    final Handler handler = new Handler();
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint bmpPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    final RectF r = new RectF();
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
    }

    public void setListener(Listener l) { listener = l; }
    public void setCoversDir(File d) { coversDir = d; }
    public void setRomsPath(String t) { romsPath = t; }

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

    float vx(float x) { return x / sx; }
    float vy(float y) { return y / sy; }

    // ----- botões do aparelho (único controle do menu) -----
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

    void openMode(int m) {
        mode = m; osel = 0; otop = 0;
        if (m == 1) items = OPTS;
        else if (m == 2) { items = GPICK; Game g = selected(); osel = g != null ? g.genre : 0; ensureO(); }
    }
    void ensureO() { if (osel < otop) otop = osel; if (osel > otop + 4) otop = osel - 4; otop = Math.max(0, Math.min(otop, Math.max(0, items.length - 5))); }

    void press(String h) {
        if (mode != 0) {
            switch (h) {
                case "up": if (mode != 3) { osel = Math.max(0, osel - 1); ensureO(); } break;
                case "down": if (mode != 3) { osel = Math.min(items.length - 1, osel + 1); ensureO(); } break;
                case "a": case "start": case "opt": {
                    if (mode == 1) {
                        if (osel == 0) { mode = 0; if (listener != null) listener.onRescan(); }
                        else if (osel == 1) { if (selected() != null) openMode(2); }
                        else if (osel == 2) mode = 3;
                        else mode = 0;
                    } else if (mode == 2) {
                        Game g = selected(); mode = 0;
                        if (g != null && listener != null) listener.onSetGenre(g, osel);
                    } else mode = 0;
                    break;
                }
                case "b": case "select": if (mode == 2) openMode(1); else mode = 0; break;
            }
            invalidate();
            return;
        }
        switch (h) {
            case "up": moveSel(-1); break;
            case "down": moveSel(1); break;
            case "left": case "l": moveGenre(-1); break;
            case "right": case "r": moveGenre(1); break;
            case "a": openSel(); break;
            case "b": if (genre != 0) { genre = 0; refilter(null); } break;
            case "start": case "opt": openMode(1); invalidate(); break;
            case "select": if (selected() != null) { openMode(2); invalidate(); } break;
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

    boolean repeatable(String h) { return h.equals("up") || h.equals("down") || h.equals("left") || h.equals("right") || h.equals("l") || h.equals("r"); }

    // só os botões do aparelho respondem ao toque; listas e gêneros não
    @Override public boolean onTouchEvent(MotionEvent e) {
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN) {
            final String h = hotspot(vx(e.getX()), vy(e.getY()));
            pressed = h;
            if (!h.isEmpty()) {
                press(h);
                if (repeatable(h)) {
                    repeat = new Runnable() { public void run() { if (pressed.equals(h)) { press(h); handler.postDelayed(this, 110); } } };
                    handler.postDelayed(repeat, 380);
                }
            }
            invalidate();
            return true;
        }
        if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
            if (repeat != null) { handler.removeCallbacks(repeat); repeat = null; }
            handler.postDelayed(new Runnable() { public void run() { pressed = ""; invalidate(); } }, 100);
            return true;
        }
        return true;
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

    void px(String s, float x, float y, float size, int color, boolean center) { px(s, x, y, size, color, center, false); }

    /** x = início (LEFT) ou centro (CENTER); y = linha de base. Não distorce com a tela esticada. */
    void px(String s, float x, float y, float size, int color, boolean center, boolean grad) {
        s = s.toUpperCase(Locale.ROOT);
        float w = pxWidth(s, size);
        float cx = center ? -w / 2 : 0;
        cv.save();
        cv.translate(x, y);
        cv.scale(kx, ky);
        p.setStyle(Paint.Style.FILL); p.setColor(color); p.setTextAlign(Paint.Align.LEFT);
        p.setTypeface(pixy); p.setTextSize(size);
        if (grad) p.setShader(new LinearGradient(0, -size * CAP, 0, 0, 0xFFFFFFFF, 0xFFA97BFF, Shader.TileMode.CLAMP));
        float sw = Math.max(2f, size * 0.075f), m = size * 0.16f, gap = size * 0.07f, capTop = -size * CAP;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            String bs = String.valueOf(baseOf(ch));
            float adv = p.measureText(bs);
            p.setStyle(Paint.Style.FILL);
            cv.drawText(bs, cx, 0, p);
            int mk = markOf(ch);
            if (mk != 0) {
                float mx = cx + adv * 0.46f, my = capTop - gap;
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(sw); p.setStrokeCap(Paint.Cap.SQUARE);
                Path q = new Path();
                if (mk == 1) { q.moveTo(mx - m * 0.4f, my); q.lineTo(mx + m * 0.7f, my - m); }
                else if (mk == 5) { q.moveTo(mx + m * 0.4f, my); q.lineTo(mx - m * 0.7f, my - m); }
                else if (mk == 2) { q.moveTo(mx - m, my); q.lineTo(mx, my - m); q.lineTo(mx + m, my); }
                else if (mk == 3) { q.moveTo(mx - m, my - m * 0.2f); q.lineTo(mx - m * 0.4f, my - m); q.lineTo(mx + m * 0.4f, my - m * 0.2f); q.lineTo(mx + m, my - m); }
                else { q.moveTo(mx, gap * 0.5f); q.lineTo(mx, m * 0.9f); q.lineTo(mx - m * 0.8f, m * 1.4f); }
                cv.drawPath(q, p);
                p.setStyle(Paint.Style.FILL);
            }
            cx += adv;
        }
        p.setShader(null);
        cv.restore();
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

    List<String> wrapPath(String t, int n) {
        List<String> o = new ArrayList<>();
        while (t.length() > n) { o.add(t.substring(0, n)); t = t.substring(n); }
        o.add(t);
        return o;
    }

    void overlayRound(float l, float t, float rr, float b, float rad) {
        r.set(l, t, rr, b);
        p.setStyle(Paint.Style.FILL); p.setColor(0x77C9A6FF);
        cv.drawRoundRect(r, rad, rad, p);
    }

    @Override protected void onDraw(Canvas c) {
        cv = c;
        c.drawColor(Color.BLACK);
        sx = getWidth() / W; sy = getHeight() / H;
        su = Math.min(sx, sy); kx = su / sx; ky = su / sy;
        c.save(); c.scale(sx, sy);
        r.set(0, 0, W, H);
        c.drawBitmap(bg, null, r, bmpPaint);

        // títulos
        p.setShadowLayer(14, 0, 0, 0xFF7B2FFF);
        px("JOGOS", 570, 143, 54, Color.WHITE, true, true);
        px("GÊNEROS", 1112, 143, 54, Color.WHITE, true, true);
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
            c.save(); c.translate(914, y0 + 29); c.scale(kx, ky);
            c.drawBitmap(icons[i], -30, -26, bmpPaint);
            c.restore();
            float size = 30;
            px(GENRES[i], 968, y0 + 29 + capOff(size), size, Color.WHITE, false);
        }

        // menus desenhados dentro do aparelho (opções / gênero / pasta)
        if (mode != 0) {
            p.setStyle(Paint.Style.FILL); p.setColor(0xFF020105);
            r.set(330, 184, 809, 777); c.drawRect(r, p);
            if (mode == 3) {
                px("PASTA DAS ROMS", 570, 260, 34, LAV, true);
                List<String> ln = wrapPath(romsPath + "/roms", 26);
                for (int i = 0; i < ln.size() && i < 6; i++) px(ln.get(i), 570, 340 + i * 52, 26, Color.WHITE, true);
                px("A OU B VOLTA", 570, 730, 24, LAV, true);
            } else {
                Game cur = selected();
                for (int i = 0; i < 5 && otop + i < items.length; i++) {
                    boolean s = otop + i == osel;
                    float y0 = 190 + i * 122;
                    c.drawBitmap(s ? gameS : gameN, 372 - 16, y0 - 16, bmpPaint);
                    String t = items[otop + i];
                    if (mode == 2 && cur != null && cur.genre == otop + i) t += " (ATUAL)";
                    px(t, 590, y0 + 56 + capOff(36), 36, Color.WHITE, true);
                    if (s) {
                        p.setStyle(Paint.Style.FILL); p.setColor(0xFFA070FF);
                        Path tr = new Path(); tr.moveTo(332, y0 + 28); tr.lineTo(358, y0 + 56); tr.lineTo(332, y0 + 84); tr.close(); c.drawPath(tr, p);
                    }
                }
            }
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
