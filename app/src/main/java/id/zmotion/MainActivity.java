package id.zmotion;

import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.InputStream;
import java.net.*;
import java.util.*;
import java.util.regex.*;
import org.json.*;

public class MainActivity extends Activity {
  static final int BG = 0xFF14102B, PANEL = 0xFF221B45, LIME = 0xFFD7F75B, TEXT = 0xFFF4F1FF, DIM = 0xFFA79FD0;
  static final Pattern LINK = Pattern.compile("(?:https?://)?(?:www\\.)?(?:alight\\.link|alightcreative\\.com/am/share|(?:[a-z]+\\.)?capcut\\.com)/[A-Za-z0-9_\\-./?=&%]+");
  static final Pattern URL_RE = Pattern.compile("https?://\\S+");
  LinearLayout root, results;
  EditText input;
  TextView status, caption;
  ImageView thumb;
  ProgressBar bar;
  final Set<String> seen = new HashSet<>();
  volatile int run;

  @Override public void onCreate(Bundle b) {
    super.onCreate(b);
    getWindow().setStatusBarColor(BG);
    getWindow().setNavigationBarColor(BG);
    root = column();
    root.setPadding(dp(20), dp(24), dp(20), dp(32));
    ScrollView scroll = new ScrollView(this);
    scroll.setBackgroundColor(BG);
    scroll.addView(root);

    text(root, "ZMOTION", 36, TEXT).setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD_ITALIC));
    text(root, "Cari link template dari video TikTok", 14, DIM);

    LinearLayout card = card(root);
    input = new EditText(this);
    input.setHint("Tempel link di sini");
    input.setSingleLine();
    input.setTextColor(TEXT);
    input.setHintTextColor(DIM);
    card.addView(input);
    LinearLayout row = new LinearLayout(this);
    add(card, row);
    Button paste = button("Tempel", false), go = button("Cari template", true);
    row.addView(paste, new LinearLayout.LayoutParams(0, dp(50), 1));
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(50), 2);
    p.leftMargin = dp(10);
    row.addView(go, p);
    paste.setOnClickListener(v -> {
      ClipData c = ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).getPrimaryClip();
      if (c != null && c.getItemCount() > 0) {
        input.setText(c.getItemAt(0).coerceToText(this));
        check(input.getText().toString());
      } else status.setText("Clipboard kosong. Salin link dulu.");
    });
    go.setOnClickListener(v -> check(input.getText().toString()));

    bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
    bar.setIndeterminate(true);
    bar.setVisibility(View.GONE);
    add(root, bar);
    status = text(root, "", 14, DIM);
    thumb = new ImageView(this);
    thumb.setAdjustViewBounds(true);
    thumb.setMaxHeight(dp(240));
    add(root, thumb);
    caption = text(root, "", 14, TEXT);
    results = column();
    root.addView(results);
    setContentView(scroll);
    receive(getIntent());
  }

  @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); receive(i); }

  @Override protected void onDestroy() { run++; super.onDestroy(); }

  void receive(Intent i) {
    String s = i.getStringExtra(Intent.EXTRA_TEXT);
    if (s != null) { input.setText(s); check(s); }
  }

  void ui(int id, Runnable r) { runOnUiThread(() -> { if (id == run) r.run(); }); }

  void check(String raw) {
    int id = ++run;
    seen.clear();
    results.removeAllViews();
    thumb.setImageDrawable(null);
    caption.setText("");
    bar.setVisibility(View.GONE);
    Matcher direct = LINK.matcher(raw);
    if (direct.find()) { status.setText(""); found(direct.group(), "Link yang kamu tempel"); return; }
    Matcher m = URL_RE.matcher(raw);
    String host = m.find() ? Uri.parse(m.group()).getHost() : null;
    if (host == null || !(host.equals("tiktok.com") || host.endsWith(".tiktok.com"))) {
      status.setText("Tempel link TikTok, Alight Motion, atau CapCut."); return;
    }
    String link = m.group();
    bar.setVisibility(View.VISIBLE);
    status.setText("Membuka video...");
    new Thread(() -> search(id, link)).start();
  }

  void search(int id, String link) {
    String url = link;
    try {
      HttpURLConnection c = open(link);
      c.getResponseCode();
      url = c.getURL().toString().split("\\?")[0];
      c.disconnect();
    } catch (Exception ignored) { }
    String full = url;
    try {
      JSONObject j = new JSONObject(get("https://www.tiktok.com/oembed?url=" + Uri.encode(full)));
      String title = j.optString("title"), author = j.optString("author_name");
      ui(id, () -> { caption.setText((author + "\n" + title).trim()); scan(title, "Dari caption"); });
      Bitmap bmp;
      try (InputStream in = open(j.getString("thumbnail_url")).getInputStream()) { bmp = BitmapFactory.decodeStream(in); }
      ui(id, () -> thumb.setImageBitmap(bmp));
    } catch (Exception ignored) { }
    String cursor = "0";
    int total = 0;
    String error = null;
    try {
      for (int page = 0; page < 6 && id == run; page++) {
        JSONObject j = new JSONObject(get("https://www.tikwm.com/api/comment/list?count=50&cursor=" + cursor + "&url=" + Uri.encode(full)));
        if (j.optInt("code", -1) != 0) { error = j.optString("msg", "ditolak"); break; }
        JSONObject data = j.getJSONObject("data");
        JSONArray list = data.optJSONArray("comments");
        if (list == null || list.length() == 0) break;
        total += list.length();
        int n = total;
        ui(id, () -> {
          for (int i = 0; i < list.length(); i++) {
            JSONObject o = list.optJSONObject(i);
            if (o == null) continue;
            JSONObject u = o.optJSONObject("user");
            scan(o.optString("text"), "Komentar " + (u == null ? "" : u.optString("nickname")));
          }
          status.setText("Memeriksa komentar... " + n);
        });
        if (!data.optBoolean("hasMore")) break;
        cursor = data.optString("cursor", "0");
        Thread.sleep(1200);
      }
    } catch (Exception e) { error = "koneksi gagal"; }
    int n = total;
    String err = error;
    ui(id, () -> {
      bar.setVisibility(View.GONE);
      String s = n + " komentar diperiksa, " + seen.size() + " link ditemukan.";
      if (err != null) s += "\nAmbil komentar berhenti: " + err + ". Coba lagi sebentar.";
      else if (seen.isEmpty()) s += "\nLink bisa ada di balasan komentar atau bio. Salin lalu tekan Tempel.";
      status.setText(s);
    });
  }

  HttpURLConnection open(String u) throws Exception {
    HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
    c.setConnectTimeout(12000);
    c.setReadTimeout(12000);
    c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14)");
    return c;
  }

  String get(String u) throws Exception {
    try (InputStream in = open(u).getInputStream(); Scanner s = new Scanner(in, "UTF-8")) {
      return s.useDelimiter("\\A").next();
    }
  }

  void scan(String s, String from) {
    Matcher m = LINK.matcher(s);
    while (m.find()) found(m.group(), from);
  }

  void found(String raw, String from) {
    String url = raw.startsWith("http") ? raw : "https://" + raw;
    if (!seen.add(url)) return;
    LinearLayout card = card(results);
    text(card, url.contains("capcut") ? "CapCut" : "Alight Motion", 18, LIME);
    text(card, from, 12, DIM);
    text(card, url, 13, TEXT);
    Button b = button("Buka template", true);
    add(card, b);
    b.setOnClickListener(v -> {
      try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
      catch (ActivityNotFoundException e) { status.setText("Tidak ada aplikasi untuk membuka link ini."); }
    });
  }

  int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

  LinearLayout column() {
    LinearLayout l = new LinearLayout(this);
    l.setOrientation(LinearLayout.VERTICAL);
    return l;
  }

  void add(LinearLayout parent, View v) {
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
    p.topMargin = dp(12);
    parent.addView(v, p);
  }

  GradientDrawable shape(int color, int radius) {
    GradientDrawable g = new GradientDrawable();
    g.setColor(color);
    g.setCornerRadius(dp(radius));
    return g;
  }

  LinearLayout card(LinearLayout parent) {
    LinearLayout c = column();
    c.setPadding(dp(16), dp(14), dp(16), dp(16));
    c.setBackground(shape(PANEL, 20));
    add(parent, c);
    return c;
  }

  TextView text(LinearLayout parent, String s, int size, int color) {
    TextView t = new TextView(this);
    t.setText(s);
    t.setTextSize(size);
    t.setTextColor(color);
    add(parent, t);
    return t;
  }

  Button button(String s, boolean primary) {
    Button b = new Button(this);
    b.setText(s);
    b.setAllCaps(false);
    b.setTextColor(primary ? BG : TEXT);
    b.setBackground(shape(primary ? LIME : 0xFF3A2F6B, 14));
    return b;
  }
}
