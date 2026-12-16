package id.zmotion;

import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import java.io.InputStream;
import java.net.*;
import java.util.Scanner;
import java.util.regex.*;
import org.json.JSONObject;

public class MainActivity extends Activity {
  static final int BG = 0xFF14102B, PANEL = 0xFF241D47, LIME = 0xFFD7F75B, TEXT = 0xFFF4F1FF;
  static final Pattern URL_RE = Pattern.compile("https?://\\S+");
  EditText input; TextView status; ImageView thumb; LinearLayout root; Button open;

  @Override public void onCreate(Bundle b) {
    super.onCreate(b);
    root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setPadding(dp(20), dp(48), dp(20), dp(24));
    ScrollView scroll = new ScrollView(this);
    scroll.setBackgroundColor(BG);
    scroll.addView(root);
    text("ZMOTION", 40).setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD_ITALIC));
    text("Tempel link TikTok, Alight Motion, atau CapCut", 15);
    input = new EditText(this);
    input.setHint("https://...");
    input.setTextColor(TEXT); input.setHintTextColor(0xFF9C94C4);
    add(input);
    button("Cek link").setOnClickListener(v -> check(input.getText().toString()));
    status = text("", 15);
    thumb = new ImageView(this);
    thumb.setAdjustViewBounds(true);
    add(thumb);
    open = button("Buka template");
    open.setVisibility(View.GONE);
    setContentView(scroll);
    receive(getIntent());
  }

  @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); receive(i); }

  void receive(Intent i) {
    String s = i.getStringExtra(Intent.EXTRA_TEXT);
    if (s != null) { input.setText(s); check(s); }
  }

  void check(String raw) {
    thumb.setImageDrawable(null);
    open.setVisibility(View.GONE);
    Matcher m = URL_RE.matcher(raw);
    if (!m.find()) { status.setText("Belum ada link. Tempel link yang diawali https://"); return; }
    String url = m.group();
    if (isTemplate(url)) { found(url); return; }
    String host = Uri.parse(url).getHost();
    if (host == null || !(host.equals("tiktok.com") || host.endsWith(".tiktok.com"))) {
      status.setText("Link ini belum didukung."); return;
    }
    status.setText("Mengambil data dari TikTok...");
    new Thread(() -> {
      try {
        HttpURLConnection c = (HttpURLConnection) new URL("https://www.tiktok.com/oembed?url=" + Uri.encode(url)).openConnection();
        c.setConnectTimeout(10000); c.setReadTimeout(10000);
        JSONObject j;
        try (InputStream in = c.getInputStream(); Scanner sc = new Scanner(in, "UTF-8")) {
          j = new JSONObject(sc.useDelimiter("\\A").next());
        }
        String title = j.optString("title");
        Bitmap img = null;
        try (InputStream in = new URL(j.getString("thumbnail_url")).openStream()) {
          img = BitmapFactory.decodeStream(in);
        } catch (Exception ignored) { }
        Bitmap bmp = img;
        runOnUiThread(() -> {
          thumb.setImageBitmap(bmp);
          status.setText(j.optString("author_name") + "\n" + title);
          Matcher t = URL_RE.matcher(title);
          while (t.find()) if (isTemplate(t.group())) { found(t.group()); return; }
          status.append("\n\nTidak ada link template di caption. Cek komentar atau bio, lalu tempel linknya di sini.");
        });
      } catch (Exception e) {
        runOnUiThread(() -> status.setText("Gagal mengambil data. Pastikan videonya publik dan internet aktif."));
      }
    }).start();
  }

  boolean isTemplate(String u) {
    Uri p = Uri.parse(u);
    String h = p.getHost(), s = String.valueOf(p.getPath());
    if (h == null) return false;
    return h.equals("alight.link") || (h.endsWith("alightcreative.com") && s.startsWith("/am/share"))
      || h.equals("capcut.com") || h.endsWith(".capcut.com");
  }

  void found(String url) {
    status.append(status.length() > 0 ? "\n\nTemplate ditemukan." : "Template ditemukan.");
    open.setVisibility(View.VISIBLE);
    open.setOnClickListener(v -> {
      try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
      catch (ActivityNotFoundException e) { status.setText("Tidak ada aplikasi untuk membuka link ini."); }
    });
  }

  int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

  void add(View v) {
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
    p.topMargin = dp(14);
    root.addView(v, p);
  }

  TextView text(String s, int size) {
    TextView t = new TextView(this);
    t.setText(s); t.setTextSize(size); t.setTextColor(TEXT);
    add(t);
    return t;
  }

  Button button(String s) {
    Button x = new Button(this);
    x.setText(s); x.setAllCaps(false); x.setTextColor(BG);
    GradientDrawable g = new GradientDrawable();
    g.setColor(LIME); g.setCornerRadius(dp(14));
    x.setBackground(g);
    add(x);
    return x;
  }
}
