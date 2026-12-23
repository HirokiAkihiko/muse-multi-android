package id.hiroki.musemulti;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.webkit.ProxyConfig;
import androidx.webkit.ProxyController;
import androidx.webkit.WebViewFeature;
import androidx.webkit.WebViewCompat;
import androidx.webkit.Profile;
import androidx.webkit.ProfileStore;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;

public class MainActivity extends Activity {
    private LinearLayout tabs;
    private FrameLayout container;
    private final List<String> accounts = new ArrayList<>();
    private String active;
    private SharedPreferences prefs;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("muse", MODE_PRIVATE);
        loadAccounts();
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackgroundColor(Color.rgb(24, 24, 32));
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        scroll.addView(tabs);
        bar.addView(scroll, new LinearLayout.LayoutParams(0, -2, 1));
        Button add = btn("+ Akun"); add.setOnClickListener(v -> addAccount());
        Button vpn = btn("VPN"); vpn.setOnClickListener(v -> vpnDialog());
        bar.addView(add); bar.addView(vpn);
        root.addView(bar);
        container = new FrameLayout(this);
        root.addView(container, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        applyProxy();
        renderTabs();
        if (!accounts.isEmpty()) open(accounts.get(0));
    }

    private Button btn(String t) {
        Button b = new Button(this); b.setText(t); b.setTextColor(Color.WHITE);
        b.setBackgroundColor(Color.TRANSPARENT); return b;
    }

    private void loadAccounts() {
        try {
            JSONArray a = new JSONArray(prefs.getString("accounts", "[\"Akun 1\"]"));
            for (int i = 0; i < a.length(); i++) accounts.add(a.getString(i));
        } catch (Exception e) { accounts.add("Akun 1"); }
    }

    private void saveAccounts() {
        prefs.edit().putString("accounts", new JSONArray(accounts).toString()).apply();
    }

    private void renderTabs() {
        tabs.removeAllViews();
        for (String name : accounts) {
            Button b = btn(name);
            if (name.equals(active)) b.setBackgroundColor(Color.rgb(70, 70, 160));
            b.setOnClickListener(v -> open(name));
            b.setOnLongClickListener(v -> { removeAccount(name); return true; });
            tabs.addView(b);
        }
    }

    private void addAccount() {
        EditText input = new EditText(this);
        input.setHint("Nama akun, mis. Akun 2");
        new AlertDialog.Builder(this).setTitle("Tambah akun Muse").setView(input)
            .setPositiveButton("Tambah", (d, w) -> {
                String name = input.getText().toString().trim();
                if (name.isEmpty()) name = "Akun " + (accounts.size() + 1);
                if (!accounts.contains(name)) { accounts.add(name); saveAccounts(); }
                renderTabs(); open(name);
            }).setNegativeButton("Batal", null).show();
    }

    private void removeAccount(String name) {
        new AlertDialog.Builder(this).setTitle("Hapus " + name + "?")
            .setMessage("Sesi login akun ini dihapus dari aplikasi.")
            .setPositiveButton("Hapus", (d, w) -> {
                accounts.remove(name); saveAccounts();
                if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                    try { ProfileStore.getInstance().deleteProfile(profileName(name)); } catch (Exception ignored) {}
                }
                renderTabs();
                if (!accounts.isEmpty()) open(accounts.get(0)); else container.removeAllViews();
            }).setNegativeButton("Batal", null).show();
    }

    private String profileName(String name) { return "muse_" + name.replaceAll("[^A-Za-z0-9]", "_"); }

    private void open(String name) {
        active = name; renderTabs();
        container.removeAllViews();
        WebView web = new WebView(this);
        if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            try {
                ProfileStore store = ProfileStore.getInstance();
                Profile profile = store.getProfile(profileName(name));
                if (profile == null) profile = store.getOrCreateProfile(profileName(name));
                WebViewCompat.setProfile(web, profile.getName());
            } catch (Exception ignored) {}
        }
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
        web.setWebViewClient(new WebViewClient());
        web.setWebChromeClient(new WebChromeClient());
        container.addView(web, new FrameLayout.LayoutParams(-1, -1));
        web.loadUrl("https://muse.ai");
    }

    private void vpnDialog() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(40, 20, 40, 0);
        TextView info = new TextView(this);
        info.setText("VPN khusus aplikasi: semua trafik Muse Multi lewat SOCKS5 ini, aplikasi lain tidak ikut. NordVPN: host *.socks.nordhold.net port 1080, isi service credentials.");
        form.addView(info);
        EditText host = field("Host SOCKS5, mis. us1234.socks.nordhold.net", prefs.getString("vpn_host", ""));
        EditText port = field("Port", prefs.getString("vpn_port", "1080"));
        EditText user = field("Username", prefs.getString("vpn_user", ""));
        EditText pass = field("Password", prefs.getString("vpn_pass", ""));
        form.addView(host); form.addView(port); form.addView(user); form.addView(pass);
        new AlertDialog.Builder(this).setTitle("VPN dalam aplikasi").setView(form)
            .setPositiveButton("Connect", (d, w) -> {
                prefs.edit().putString("vpn_host", host.getText().toString().trim())
                    .putString("vpn_port", port.getText().toString().trim())
                    .putString("vpn_user", user.getText().toString().trim())
                    .putString("vpn_pass", pass.getText().toString()).apply();
                applyProxy();
                Toast.makeText(this, "VPN aplikasi aktif, muat ulang akun", Toast.LENGTH_LONG).show();
                if (active != null) open(active);
            })
            .setNeutralButton("Disconnect", (d, w) -> {
                prefs.edit().remove("vpn_host").apply();
                clearProxy();
                Toast.makeText(this, "VPN aplikasi mati", Toast.LENGTH_SHORT).show();
                if (active != null) open(active);
            })
            .setNegativeButton("Batal", null).show();
    }

    private EditText field(String hint, String value) {
        EditText e = new EditText(this); e.setHint(hint); e.setText(value); return e;
    }

    private final Executor direct = Runnable::run;

    private void applyProxy() {
        String host = prefs.getString("vpn_host", "");
        if (host.isEmpty()) return;
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
            Toast.makeText(this, "WebView HP ini tidak mendukung proxy aplikasi", Toast.LENGTH_LONG).show();
            return;
        }
        String port = prefs.getString("vpn_port", "1080");
        String user = prefs.getString("vpn_user", "");
        String pass = prefs.getString("vpn_pass", "");
        String rule = user.isEmpty()
            ? "socks5://" + host + ":" + port
            : "socks5://" + user + ":" + pass + "@" + host + ":" + port;
        ProxyConfig config = new ProxyConfig.Builder().addProxyRule(rule).build();
        ProxyController.getInstance().setProxyOverride(config, direct, () -> {});
    }

    private void clearProxy() {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
            ProxyController.getInstance().clearProxyOverride(direct, () -> {});
        }
    }
}
