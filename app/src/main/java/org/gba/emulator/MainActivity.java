package org.gba.emulator;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Toast;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class MainActivity extends Activity implements ShellView.Listener {
    ShellView shell;
    SharedPreferences prefs;
    static File baseDir() { return new File(Environment.getExternalStorageDirectory(), "GBA"); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("gba", MODE_PRIVATE);
        shell = new ShellView(this);
        shell.setListener(this);
        setContentView(shell);
        hideBars();
    }

    void hideBars() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    boolean hasPerm() {
        if (Build.VERSION.SDK_INT >= 30) return Environment.isExternalStorageManager();
        return checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    void askPerm() {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + getPackageName())));
            } catch (Exception e) {
                startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
            }
        } else {
            requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE}, 1);
        }
    }

    @Override public void onRequestPermissionsResult(int rc, String[] p, int[] g) { scan(); }

    @Override protected void onResume() {
        super.onResume();
        hideBars();
        if (!hasPerm()) { Toast.makeText(this, "Permita o acesso aos arquivos para criar a pasta GBA", Toast.LENGTH_LONG).show(); askPerm(); return; }
        scan();
    }

    void scan() {
        if (!hasPerm()) return;
        File base = baseDir();
        for (String s : new String[]{"roms", "saves", "states", "covers"}) new File(base, s).mkdirs();
        shell.setCoversDir(new File(base, "covers"));
        List<File> files = new ArrayList<>();
        walk(new File(base, "roms"), files, 0);
        Collections.sort(files, new Comparator<File>() { public int compare(File a, File b) { return a.getName().compareToIgnoreCase(b.getName()); } });
        List<ShellView.Game> list = new ArrayList<>();
        for (File f : files) {
            ShellView.Game g = new ShellView.Game();
            g.file = f;
            String n = f.getName();
            int dot = n.lastIndexOf('.');
            if (dot > 0) n = n.substring(0, dot);
            g.title = n.replace('_', ' ').replaceAll("\\s*[\\(\\[].*?[\\)\\]]", "").trim();
            if (g.title.isEmpty()) g.title = n;
            g.genre = prefs.getInt("g_" + f.getName(), 0);
            list.add(g);
        }
        shell.setGames(list);
    }

    void walk(File d, List<File> out, int depth) {
        File[] fs = d.listFiles();
        if (fs == null || depth > 3) return;
        for (File f : fs) {
            if (f.isDirectory()) walk(f, out, depth + 1);
            else {
                String n = f.getName().toLowerCase();
                if (n.endsWith(".gba") || n.endsWith(".agb") || n.endsWith(".bin")) out.add(f);
            }
        }
    }

    @Override public void onOpen(ShellView.Game g) {
        Intent i = new Intent(this, EmuActivity.class);
        i.putExtra("rom", g.file.getAbsolutePath());
        startActivity(i);
    }

    @Override public void onLongGame(final ShellView.Game g) { pickGenre(g); }

    void pickGenre(final ShellView.Game g) {
        if (g == null) return;
        final String[] items = new String[ShellView.GENRES.length];
        items[0] = "Sem gênero";
        for (int i = 1; i < items.length; i++) items[i] = ShellView.GENRES[i];
        new AlertDialog.Builder(this).setTitle("Gênero: " + g.title).setItems(items, new android.content.DialogInterface.OnClickListener() {
            public void onClick(android.content.DialogInterface d, int w) {
                g.genre = w;
                prefs.edit().putInt("g_" + g.file.getName(), w).apply();
                shell.refilter(g);
            }
        }).show();
    }

    @Override public void onOptions() {
        final String[] items = {"Atualizar lista", "Definir gênero do jogo selecionado", "Pasta dos jogos"};
        new AlertDialog.Builder(this).setTitle("Opções").setItems(items, new android.content.DialogInterface.OnClickListener() {
            public void onClick(android.content.DialogInterface d, int w) {
                if (w == 0) scan();
                else if (w == 1) pickGenre(shell.selected());
                else Toast.makeText(MainActivity.this, baseDir().getAbsolutePath() + "/roms", Toast.LENGTH_LONG).show();
            }
        }).show();
    }

    @Override public boolean onKeyDown(int k, KeyEvent e) {
        if (shell.handleKey(k)) return true;
        return super.onKeyDown(k, e);
    }
}
