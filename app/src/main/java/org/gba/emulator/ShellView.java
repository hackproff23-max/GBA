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

    // tela azul neon (medidas da imagem do aparelho: 1672 x 941)
    static final float W = 1672f, H = 941f;
    // área visível (sem as margens pretas da imagem) -> aparelho em tela cheia
    static final float VX0 = 0f, VY0 = 31f, VW = 1672f, VH = 846f;
    static final String[] GENRES = {"Todos", "Aventura", "RPG", "Ação", "Esporte", "Plataforma", "Puzzle", "Corrida"};
    static final float CAP = 0.49f;   // altura das maiúsculas da PIXY em relação ao tamanho
    static final int BLUE = 0xFF1D79F6;
    static final int BLUE_LIGHT = 0xFF4C9BFF;
    static final int ICE = 0xFF9CC8FF;
    static final int VIS = 4;         // jogos visíveis por vez
    static final float CARD_L = 264f, CARD_R = 915.5f, CARD_H = 124f, CARD_T0 = 202f, PITCH = 148.5f;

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
    final Bitmap bg, icPad;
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
        bg = res("shell_bg");
        icPad = res("ic_gamepad");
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

    void clampTop() { top = Math.max(0, Math.min(top, Math.max(0, shown.size() - VIS))); }
    void ensureVisible() { if (sel < top) top = sel; if (sel > top + VIS - 1) top = sel - (VIS - 1); clampTop(); }
    void moveSel(int d) { if (shown.isEmpty()) return; sel = Math.max(0, Math.min(shown.size() - 1, sel + d)); ensureVisible(); invalidate(); }
    void moveGenre(int d) { genre = (genre + d + GENRES.length) % GENRES.length; refilter(null); }
    void openSel() { Game g = selected(); if (g != null && listener != null) listener.onOpen(g); }

    float vx(float x) { return x / sx + VX0; }
    float vy(float y) { return y / sy + VY0; }

    // ----- botões do aparelho (único controle do menu) -----
    String hotspot(float x, float y) {
        if (x >= 90 && x <= 170 && y >= 278 && y <= 346) return "up";
        if (x >= 90 && x <= 170 && y >= 414 && y <= 484) return "down";
        if (x >= 28 && x <= 100 && y >= 342 && y <= 420) return "left";
        if (x >= 160 && x <= 234 && y >= 342 && y <= 420) return "right";
        if (Math.hypot(x - 1549, y - 296) < 48) return "x";
        if (Math.hypot(x - 1483, y - 363) < 48) return "y";
        if (Math.hypot(x - 1611, y - 363) < 48) return "a";
        if (Math.hypot(x - 1549, y - 433) < 48) return "b";
        if (Math.hypot(x - 82, y - 588) < 48) return "select";
        if (Math.hypot(x - 180, y - 588) < 48) return "start";
        if (x >= 40 && x <= 236 && y >= 36 && y <= 150) return "l";
        if (x >= 1436 && x <= 1632 && y >= 36 && y <= 150) return "r";
        if (y >= 93 && y <= 172 && x >= 1072 && x <= 1150) return "gl";
        if (y >= 93 && y <= 172 && x >= 1335 && x <= 1414) return "gr";
        return "";
    }

    void openMode(int m) {
        mode = m; osel = 0; otop = 0;
        if (m == 1) items = OPTS;
        else if (m == 2) { items = GPICK; Game g = selected(); osel = g != null ? g.genre : 0; ensureO(); }
    }
    void ensureO() { if (osel < otop) otop = osel; if (osel > otop + VIS - 1) otop = osel - (VIS - 1); otop = Math.max(0, Math.min(otop, Math.max(0, items.length - VIS))); }

    void press(String h) {
        if (mode != 0) {
            switch (h) {
                case "up": if (mode != 3) { osel = Math.max(0, osel - 1); ensureO(); } break;
                case "down": if (mode != 3) { osel = Math.min(items.length - 1, osel + 1); ensureO(); } break;
                case "a": case "start": {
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
                case "b": case "select": case "x": case "y": if (mode == 2) openMode(1); else mode = 0; break;
            }
            invalidate();
            return;
        }
        switch (h) {
            case "up": moveSel(-1); break;
            case "down": moveSel(1); break;
            case "left": case "l": case "gl": moveGenre(-1); break;
            case "right": case "r": case "gr": moveGenre(1); break;
            case "a": openSel(); break;
            case "b": if (genre != 0) { genre = 0; refilter(null); } break;
            case "start": case "x": openMode(1); invalidate(); break;
            case "select": case "y": if (selected() != null) { openMode(2); invalidate(); } break;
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
            case KeyEvent.KEYCODE_BUTTON_X: press("x"); return true;
            case KeyEvent.KEYCODE_BUTTON_Y: press("y"); return true;
            case KeyEvent.KEYCODE_BUTTON_SELECT: press("select"); return true;
            case KeyEvent.KEYCODE_BUTTON_START: case KeyEvent.KEYCODE_MENU: press("start"); return true;
        }
        return false;
    }

    boolean repeatable(String h) {
        return h.equals("up") || h.equals("down") || h.equals("left") || h.equals("right")
                || h.equals("l") || h.equals("r") || h.equals("gl") || h.equals("gr");
    }

    // só os botões do aparelho (e as setas do gênero) respondem ao toque; a lista não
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
                        while (o.outWidth / (s * 2) >= 512) s *= 2;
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

    /** tamanho em que o texto (maiúsculo) ocupa exatamente a largura pedida */
    float fit(String s, float targetW, float base) {
        float w = pxWidth(s.toUpperCase(Locale.ROOT), base);
        return w <= 0 ? base : base * targetW / w;
    }

    void px(String s, float x, float y, float size, int color, boolean center) {
        s = s.toUpperCase(Locale.ROOT);
        float w = pxWidth(s, size);
        float cx = center ? -w / 2 : 0;
        cv.save();
        cv.translate(x, y);
        cv.scale(kx, ky);
        p.setStyle(Paint.Style.FILL); p.setColor(color); p.setTextAlign(Paint.Align.LEFT);
        p.setTypeface(pixy); p.setTextSize(size);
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
        p.setStyle(Paint.Style.FILL); p.setColor(0x663C8CFF);
        cv.drawRoundRect(r, rad, rad, p);
    }

    // ---------- peças da tela neon ----------
    /** caixa preta com borda azul; selecionada = borda branca com brilho azul */
    void box(float l, float t, float rr, float b, float rad, boolean selected) {
        r.set(l, t, rr, b);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL); p.setColor(0xFF010204);
        cv.drawRoundRect(r, rad, rad, p);
        p.setStyle(Paint.Style.STROKE);
        if (selected) {
            int[] ws = {24, 17, 12, 8};
            int[] al = {0x10, 0x1C, 0x30, 0x55};
            for (int i = 0; i < ws.length; i++) {
                p.setStrokeWidth(ws[i]); p.setColor((al[i] << 24) | 0x2D7BFF);
                cv.drawRoundRect(r, rad, rad, p);
            }
            p.setStrokeWidth(4f); p.setColor(0xFFFFFFFF);
            cv.drawRoundRect(r, rad, rad, p);
            r.inset(5f, 5f);
            p.setStrokeWidth(2f); p.setColor(0xFF2D7BFF);
            cv.drawRoundRect(r, rad - 5f, rad - 5f, p);
        } else {
            p.setStrokeWidth(4f); p.setColor(BLUE);
            cv.drawRoundRect(r, rad, rad, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    void arrow(float cx, float cy, boolean left, boolean lit) {
        Path t = new Path();
        float d = left ? -1f : 1f;
        t.moveTo(cx - d * 11f, cy - 15f); t.lineTo(cx + d * 11f, cy); t.lineTo(cx - d * 11f, cy + 15f); t.close();
        p.setStyle(Paint.Style.FILL); p.setColor(lit ? 0xFFFFFFFF : BLUE_LIGHT);
        cv.drawPath(t, p);
    }

    /** capa (ou placeholder) preenchendo o retângulo, com cantos arredondados */
    void drawCover(Game g, float l, float t, float rr, float b, float rad) {
        r.set(l, t, rr, b);
        Path clip = new Path();
        clip.addRoundRect(r, rad, rad, Path.Direction.CW);
        cv.save();
        cv.clipPath(clip);
        Bitmap cb = coverOf(g);
        if (cb != null) {
            float k = Math.max(r.width() / cb.getWidth(), r.height() / cb.getHeight());
            float w = r.width() / k, h = r.height() / k;
            Rect src = new Rect((int) ((cb.getWidth() - w) / 2), (int) ((cb.getHeight() - h) / 2), (int) ((cb.getWidth() + w) / 2), (int) ((cb.getHeight() + h) / 2));
            cv.drawBitmap(cb, src, r, bmpPaint);
            cv.restore();
        } else {
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(l, t, rr, b, 0xFF1B4FBF, 0xFF06173D, Shader.TileMode.CLAMP));
            cv.drawRect(r, p); p.setShader(null);
            cv.restore();
            String ini = g.title.length() >= 2 ? g.title.substring(0, 2) : g.title;
            float size = Math.min(44f, (b - t) * 0.4f);
            px(ini, (l + rr) / 2, (t + b) / 2 + capOff(size), size, Color.WHITE, true);
        }
    }

    @Override protected void onDraw(Canvas c) {
        cv = c;
        c.drawColor(Color.BLACK);
        sx = getWidth() / VW; sy = getHeight() / VH;
        su = Math.min(sx, sy); kx = su / sx; ky = su / sy;
        c.save(); c.scale(sx, sy); c.translate(-VX0, -VY0);
        r.set(0, 0, W, H);
        c.drawBitmap(bg, null, r, bmpPaint);

        // linha fina azul no topo da tela
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2.5f); p.setColor(0xAA1D79F6);
        c.drawLine(264, 90.5f, 1418, 90.5f, p);

        // cabeçalho: JOGOS
        box(258.5f, 95.5f, 600.5f, 173.5f, 24, false);
        c.drawBitmap(icPad, 285, 111, bmpPaint);
        float ts = fit("JOGOS", 180, 60);
        px("JOGOS", 480, 134.5f + capOff(ts), ts, Color.WHITE, true);

        // dica L / R
        float hs = fit("APERTE L OU R", 157, 22);
        px("APERTE L OU R", 977, 124 + capOff(hs), hs, 0xFFD0D6E4, true);
        px("PARA MUDAR", 977, 150 + capOff(hs), hs, 0xFFD0D6E4, true);

        // cabeçalho: seletor de gênero
        box(1070.5f, 93.5f, 1414.5f, 171.5f, 24, false);
        arrow(1105, 133, true, pressed.equals("gl") || pressed.equals("l"));
        arrow(1380, 133, false, pressed.equals("gr") || pressed.equals("r"));
        String gname = GENRES[genre];
        float gs = fit("GÊNERO", 150, 60);
        float gw = pxWidth(gname.toUpperCase(Locale.ROOT), gs);
        if (gw > 215) gs = gs * 215 / gw;
        px(gname, 1242, 134 + capOff(gs), gs, Color.WHITE, true);

        // lista de jogos
        if (shown.isEmpty()) {
            px("NENHUMA ROM", 590, 340, 36, Color.WHITE, true);
            px("COLOQUE SEUS .GBA EM", 590, 410, 24, ICE, true);
            px("GBA/ROMS", 590, 455, 34, Color.WHITE, true);
        }
        for (int i = 0; i < VIS && top + i < shown.size(); i++) {
            Game g = shown.get(top + i);
            boolean s = top + i == sel;
            float t = CARD_T0 + i * PITCH;
            box(CARD_L, t, CARD_R, t + CARD_H, 24, s);
            drawCover(g, CARD_L + 6, t + 5, CARD_L + 136, t + CARD_H - 5, 15);
            float size = 34;
            List<String> ln = wrapPx(g.title, size, CARD_R - 432 - 26);
            float cy = t + CARD_H / 2;
            if (ln.size() == 1) px(ln.get(0), 432, cy + capOff(size), size, Color.WHITE, false);
            else { px(ln.get(0), 432, cy - 24 + capOff(size), size, Color.WHITE, false); px(ln.get(1), 432, cy + 24 + capOff(size), size, Color.WHITE, false); }
        }

        // painel da direita: detalhes do jogo selecionado
        box(955.5f, 185.5f, 1414.5f, 798f, 26, false);
        Game cur0 = selected();
        if (cur0 != null) {
            Bitmap cb = coverOf(cur0);
            float maxW = 340, maxH = 340, cw = 300, ch = 300;
            if (cb != null) {
                float k = Math.min(maxW / cb.getWidth(), maxH / cb.getHeight());
                cw = cb.getWidth() * k; ch = cb.getHeight() * k;
            }
            float cl = 1185 - cw / 2, ct = 225 + (maxH - ch) / 2;
            drawCover(cur0, cl, ct, cl + cw, ct + ch, 14);
            r.set(cl, ct, cl + cw, ct + ch);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3f); p.setColor(BLUE);
            c.drawRoundRect(r, 14, 14, p);
            p.setStyle(Paint.Style.FILL);
            List<String> tl = wrapPx(cur0.title, 36, 400);
            for (int i = 0; i < tl.size(); i++) px(tl.get(i), 1185, 625 + i * 52 + capOff(36), 36, Color.WHITE, true);
            px(GPICK[Math.max(0, Math.min(GPICK.length - 1, cur0.genre))], 1185, 735 + capOff(26), 26, ICE, true);
        }

        // menus desenhados na coluna da esquerda (opções / gênero / pasta)
        if (mode != 0) {
            p.setStyle(Paint.Style.FILL); p.setColor(0xFF000000);
            r.set(250, 188, 930, 790); c.drawRect(r, p);
            if (mode == 3) {
                px("PASTA DAS ROMS", 590, 280, 34, ICE, true);
                List<String> ln = wrapPath(romsPath + "/roms", 30);
                for (int i = 0; i < ln.size() && i < 6; i++) px(ln.get(i), 590, 360 + i * 52, 26, Color.WHITE, true);
                px("A OU B VOLTA", 590, 730, 24, ICE, true);
            } else {
                Game cur = selected();
                for (int i = 0; i < VIS && otop + i < items.length; i++) {
                    boolean s = otop + i == osel;
                    float t = CARD_T0 + i * PITCH;
                    box(CARD_L, t, CARD_R, t + CARD_H, 24, s);
                    String tx = items[otop + i];
                    if (mode == 2 && cur != null && cur.genre == otop + i) tx += " (ATUAL)";
                    px(tx, (CARD_L + CARD_R) / 2, t + CARD_H / 2 + capOff(36), 36, Color.WHITE, true);
                }
            }
        }

        // feedback visual dos botões
        switch (pressed) {
            case "up": overlayRound(92, 280, 168, 346, 18); break;
            case "down": overlayRound(92, 416, 168, 482, 18); break;
            case "left": overlayRound(30, 344, 100, 418, 18); break;
            case "right": overlayRound(160, 344, 232, 418, 18); break;
            case "x": p.setStyle(Paint.Style.FILL); p.setColor(0x663C8CFF); c.drawCircle(1549, 296, 40, p); break;
            case "y": p.setStyle(Paint.Style.FILL); p.setColor(0x663C8CFF); c.drawCircle(1483, 363, 40, p); break;
            case "a": p.setStyle(Paint.Style.FILL); p.setColor(0x663C8CFF); c.drawCircle(1611, 363, 40, p); break;
            case "b": p.setStyle(Paint.Style.FILL); p.setColor(0x663C8CFF); c.drawCircle(1549, 433, 40, p); break;
            case "start": p.setStyle(Paint.Style.FILL); p.setColor(0x663C8CFF); c.drawCircle(180, 588, 30, p); break;
            case "select": p.setStyle(Paint.Style.FILL); p.setColor(0x663C8CFF); c.drawCircle(82, 588, 30, p); break;
            case "l": overlayRound(62, 44, 222, 140, 30); break;
            case "r": overlayRound(1450, 44, 1610, 140, 30); break;
        }
        c.restore();
    }
}
