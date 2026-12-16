package id.zmotion;

import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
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
  final Studio.Project project = new Studio.Project();
  FrameLayout pages;
  View[] page = new View[3];
  Button[] tabs = new Button[3];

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
    pages = new FrameLayout(this);
    page[0] = home();
    page[1] = scroll;
    page[2] = editor();
    for (View v : page) pages.addView(v);
    LinearLayout shell = column();
    shell.setBackgroundColor(BG);
    shell.addView(pages, new LinearLayout.LayoutParams(-1, 0, 1));
    LinearLayout nav = new LinearLayout(this);
    nav.setPadding(dp(6), dp(6), dp(6), dp(6));
    nav.setBackground(shape(PANEL, 28));
    String[] labels = {"\u2302 Home", "\u2315 Cari", "\u2702 Edit"};
    for (int i = 0; i < 3; i++) {
      int n = i;
      tabs[i] = button(labels[i], false);
      tabs[i].setOnClickListener(v -> show(n));
      nav.addView(tabs[i], new LinearLayout.LayoutParams(0, dp(48), 1));
    }
    LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-1, -2);
    np.setMargins(dp(16), dp(8), dp(16), dp(12));
    shell.addView(nav, np);
    setContentView(shell);
    show(0);
    receive(getIntent());
  }

  @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); receive(i); }

  @Override protected void onDestroy() { run++; super.onDestroy(); }

  void receive(Intent i) {
    String s = i.getStringExtra(Intent.EXTRA_TEXT);
    if (s != null) { show(1); input.setText(s); check(s); }
  }

  void show(int n) {
    for (int i = 0; i < 3; i++) {
      page[i].setVisibility(i == n ? View.VISIBLE : View.GONE);
      tabs[i].setTextColor(i == n ? BG : DIM);
      tabs[i].setBackground(shape(i == n ? LIME : PANEL, 22));
    }
  }

  ScrollView screen(LinearLayout body) {
    body.setPadding(dp(16), dp(20), dp(16), dp(16));
    ScrollView v = new ScrollView(this);
    v.addView(body);
    return v;
  }

  View home() {
    LinearLayout body = column();
    text(body, "ZMOTION", 34, TEXT).setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD_ITALIC));
    text(body, "Rekomendasi preset. Ketuk untuk mengedit.", 14, DIM);
    LinearLayout row = null;
    for (int i = 0; i < Studio.NAMES.length; i++) {
      if (i % 2 == 0) { row = new LinearLayout(this); add(body, row); }
      int n = i;
      Studio.Preview v = new Studio.Preview(this, project, n);
      v.setClipToOutline(true);
      v.setBackground(shape(PANEL, 18));
      v.setContentDescription(Studio.NAMES[n]);
      v.setOnClickListener(x -> { project.preset = n; show(2); });
      LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(260), 1);
      p.setMargins(dp(4), 0, dp(4), 0);
      row.addView(v, p);
    }
    return screen(body);
  }

  View editor() {
    LinearLayout body = column();
    Studio.Preview v = new Studio.Preview(this, project, -1);
    body.addView(v, new LinearLayout.LayoutParams(dp(225), dp(400)));
    ((LinearLayout.LayoutParams) v.getLayoutParams()).gravity = Gravity.CENTER_HORIZONTAL;
    Button pick = button("Pilih foto", false);
    add(body, pick);
    pick.setOnClickListener(x -> {
      Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
      i.addCategory(Intent.CATEGORY_OPENABLE);
      i.setType("image/*");
      startActivityForResult(i, 1);
    });
    EditText t = new EditText(this);
    t.setText(project.text);
    t.setSingleLine();
    t.setTextColor(TEXT);
    add(body, t);
    t.addTextChangedListener(new android.text.TextWatcher() {
      public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
      public void onTextChanged(CharSequence s, int a, int b, int c) { project.text = s.toString(); }
      public void afterTextChanged(android.text.Editable e) { }
    });
    LinearLayout chips = new LinearLayout(this);
    for (int i = 0; i < Studio.NAMES.length; i++) {
      int n = i;
      Button b = button(Studio.NAMES[i], false);
      b.setOnClickListener(x -> project.preset = n);
      LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, dp(44));
      p.rightMargin = dp(8);
      chips.addView(b, p);
    }
    HorizontalScrollView hs = new HorizontalScrollView(this);
    hs.addView(chips);
    add(body, hs);
    Button save = button("Export MP4", true);
    add(body, save);
    TextView info = text(body, "", 14, DIM);
    save.setOnClickListener(x -> {
      if (project.photo == null) { info.setText("Pilih foto dulu."); return; }
      save.setEnabled(false);
      info.setText("Membuat video...");
      Bitmap photo = project.photo;
      String words = project.text;
      int preset = project.preset;
      new Thread(() -> {
        String msg;
        try { msg = "Tersimpan di " + Studio.export(getApplicationContext(), photo, words, preset); }
        catch (Exception e) { msg = "Export gagal: " + e.getMessage(); }
        String done = msg;
        runOnUiThread(() -> { info.setText(done); save.setEnabled(true); });
      }).start();
    });
    return screen(body);
  }

  @Override protected void onActivityResult(int req, int res, Intent data) {
    if (req != 1 || res != RESULT_OK || data == null) return;
    Uri uri = data.getData();
    try {
      if (android.os.Build.VERSION.SDK_INT >= 28) {
        project.photo = ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(), uri), (d, i, src) -> {
          d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
          int big = Math.max(i.getSize().getWidth(), i.getSize().getHeight());
          d.setTargetSampleSize(Math.max(1, big / 1600));
        });
      } else {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = 2;
        try (InputStream in = getContentResolver().openInputStream(uri)) { project.photo = BitmapFactory.decodeStream(in, null, o); }
      }
    } catch (Exception e) { Toast.makeText(this, "Foto tidak bisa dibuka.", Toast.LENGTH_LONG).show(); }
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
