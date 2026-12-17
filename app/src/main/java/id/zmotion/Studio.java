package id.zmotion;

import android.content.ContentValues;
import android.content.Context;
import android.graphics.*;
import android.media.*;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.view.Surface;
import android.view.View;
import java.io.File;
import java.nio.ByteBuffer;

class Studio {
  static final String[] NAMES = {"Zoom Beat", "Geser Halus", "Putar Pelan", "Kilat", "Goyang", "Neon Frame"};
  static final int SECONDS = 6, FPS = 30;

  static final String[] TAGS = {"Beat", "Halus", "Halus", "Beat", "Beat", "Glow"};
  static class Project {
    final Bitmap[] photos = new Bitmap[3];
    final float[][] move = {{1, 0, 0}, {1, 0, 0}, {1, 0, 0}};
    volatile String text = "ZMOTION";
    int preset, slot;
    Uri music;
    Project copy() {
      Project p = new Project();
      for (int i = 0; i < 3; i++) { p.photos[i] = photos[i]; p.move[i] = move[i].clone(); }
      p.text = text; p.preset = preset; p.music = music;
      return p;
    }
    /** Foto yang tampil pada detik t: slot terisi bergantian tiap 2 detik. */
    int at(float t) {
      int n = 0;
      int[] filled = new int[3];
      for (int i = 0; i < 3; i++) if (photos[i] != null) filled[n++] = i;
      return n == 0 ? 0 : filled[(int) (t / 2) % n];
    }
  }

  /** Menggambar satu frame pada detik t; dipakai preview dan export. */
  static void draw(Canvas c, int w, int h, float t, Project pr, int slot, String text, int preset) {
    Bitmap photo = pr == null ? null : pr.photos[slot];
    Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    float beat = t % 1f, hit = (1 - beat) * (1 - beat), wave = (float) Math.sin(t * Math.PI);
    float zoom = 1.08f, dx = 0, dy = 0, rot = 0;
    if (preset == 0) zoom += .22f * hit;
    if (preset == 1) { zoom = 1.3f; dx = wave * w * .1f; }
    if (preset == 2) { zoom = 1.35f; rot = wave * 7; }
    if (preset == 4) { zoom = 1.2f; dx = (float) Math.sin(t * 38) * hit * w * .04f; dy = (float) Math.cos(t * 31) * hit * w * .04f; }
    if (preset == 5) zoom += .05f * wave;
    c.drawColor(0xFF14102B);
    c.save();
    if (photo != null) { zoom *= pr.move[slot][0]; dx += pr.move[slot][1] * w; dy += pr.move[slot][2] * h; }
    c.translate(w / 2f + dx, h / 2f + dy);
    c.rotate(rot);
    if (photo != null) {
      float s = Math.max((float) w / photo.getWidth(), (float) h / photo.getHeight()) * zoom;
      c.scale(s, s);
      c.drawBitmap(photo, -photo.getWidth() / 2f, -photo.getHeight() / 2f, p);
    } else {
      p.setShader(new LinearGradient(-w / 2f, -h / 2f, w / 2f, h / 2f, 0xFF6D4AFF, 0xFFFF6FAE, Shader.TileMode.CLAMP));
      c.drawRect(-w, -h, w, h, p);
      p.setShader(null);
      p.setColor(0xFFD7F75B);
      c.drawCircle(0, -h * .08f, w * .22f * zoom, p);
    }
    c.restore();
    if (preset == 3) c.drawColor(Color.argb((int) (200 * hit * hit), 255, 255, 255));
    if (preset == 5) {
      p.setStyle(Paint.Style.STROKE);
      p.setStrokeWidth(w * .025f);
      p.setColor(Color.HSVToColor(new float[] {(t * 90) % 360, .7f, 1}));
      c.drawRoundRect(w * .06f, w * .06f, w * .94f, h - w * .06f, w * .08f, w * .08f, p);
      p.setStyle(Paint.Style.FILL);
    }
    p.setColor(Color.WHITE);
    p.setTextAlign(Paint.Align.CENTER);
    p.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD_ITALIC));
    p.setTextSize(w * .11f);
    float tw = p.measureText(text);
    if (tw > w * .84f) p.setTextSize(w * .11f * w * .84f / tw);
    p.setShadowLayer(w * .02f, 0, w * .008f, 0xCC000000);
    c.drawText(text, w / 2f, h * .82f, p);
  }

  static class Preview extends View {
    final Project project;
    final int preset;
    Preview(Context c, Project project, int preset) { super(c); this.project = project; this.preset = preset; }
    @Override protected void onDraw(Canvas c) {
      float t = (SystemClock.uptimeMillis() % (SECONDS * 1000)) / 1000f;
      boolean own = preset < 0;
      c.save();
      c.clipRect(0, 0, getWidth(), getHeight());
      Studio.draw(c, getWidth(), getHeight(), t, project, own ? project.slot : project.at(t),
          own ? project.text : NAMES[preset], own ? project.preset : preset);
      c.restore();
      postInvalidateDelayed(33);
    }
  }

  static String export(Context ctx, Project pr, int w) throws Exception {
    int h = w * 16 / 9;
    MediaExtractor audio = null;
    String name = "ZMOTION_" + System.currentTimeMillis() + ".mp4";
    Uri uri = null;
    ParcelFileDescriptor fd = null;
    File file = null;
    MediaCodec codec = null;
    MediaMuxer mux = null;
    Surface surface = null;
    boolean ok = false;
    try {
      if (Build.VERSION.SDK_INT >= 29) {
        ContentValues v = new ContentValues();
        v.put(MediaStore.Video.Media.DISPLAY_NAME, name);
        v.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
        v.put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/ZMOTION");
        uri = ctx.getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, v);
        fd = ctx.getContentResolver().openFileDescriptor(uri, "rw");
        mux = new MediaMuxer(fd.getFileDescriptor(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
      } else {
        file = new File(ctx.getExternalFilesDir(Environment.DIRECTORY_MOVIES), name);
        mux = new MediaMuxer(file.getPath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
      }
      MediaFormat sound = null;
      int audioTrack = -1;
      if (pr.music != null) {
        audio = new MediaExtractor();
        audio.setDataSource(ctx, pr.music, null);
        for (int i = 0; i < audio.getTrackCount() && sound == null; i++) {
          MediaFormat a = audio.getTrackFormat(i);
          if (MediaFormat.MIMETYPE_AUDIO_AAC.equals(a.getString(MediaFormat.KEY_MIME))) { sound = a; audio.selectTrack(i); }
        }
        if (sound == null) throw new Exception("musik harus M4A/AAC");
      }
      MediaFormat f = MediaFormat.createVideoFormat("video/avc", w, h);
      f.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
      f.setInteger(MediaFormat.KEY_BIT_RATE, w * h * 6);
      f.setInteger(MediaFormat.KEY_FRAME_RATE, FPS);
      f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1);
      codec = MediaCodec.createEncoderByType("video/avc");
      codec.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
      surface = codec.createInputSurface();
      codec.start();
      MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
      int total = SECONDS * FPS, sent = 0, written = 0, track = -1;
      boolean done = false;
      long deadline = SystemClock.uptimeMillis() + 90000;
      while (!done) {
        if (SystemClock.uptimeMillis() > deadline) throw new Exception("encoder macet");
        if (sent < total) {
          Canvas c = surface.lockHardwareCanvas();
          float t = sent / (float) FPS;
          draw(c, w, h, t, pr, pr.at(t), pr.text, pr.preset);
          surface.unlockCanvasAndPost(c);
          if (++sent == total) codec.signalEndOfInputStream();
        }
        int i;
        while ((i = codec.dequeueOutputBuffer(info, 10000)) != MediaCodec.INFO_TRY_AGAIN_LATER) {
          if (i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
            track = mux.addTrack(codec.getOutputFormat());
            if (sound != null) audioTrack = mux.addTrack(sound);
            mux.start();
          }
          if (i < 0) continue;
          ByteBuffer buf = codec.getOutputBuffer(i);
          if (info.size > 0 && (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
            info.presentationTimeUs = written++ * 1000000L / FPS;
            mux.writeSampleData(track, buf, info);
          }
          codec.releaseOutputBuffer(i, false);
          if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) { done = true; break; }
        }
      }
      if (sound != null) {
        ByteBuffer a = ByteBuffer.allocate(1 << 20);
        MediaCodec.BufferInfo ai = new MediaCodec.BufferInfo();
        long first = audio.getSampleTime();
        int n;
        while ((n = audio.readSampleData(a, 0)) >= 0 && audio.getSampleTime() - first < SECONDS * 1000000L) {
          ai.set(0, n, audio.getSampleTime() - first, MediaCodec.BUFFER_FLAG_KEY_FRAME);
          mux.writeSampleData(audioTrack, a, ai);
          audio.advance();
        }
      }
      mux.stop();
      ok = true;
      return file == null ? "Galeri, folder Movies/ZMOTION" : file.getPath();
    } finally {
      if (audio != null) audio.release();
      if (codec != null) codec.release();
      if (surface != null) surface.release();
      if (mux != null) mux.release();
      if (fd != null) fd.close();
      if (!ok && uri != null) ctx.getContentResolver().delete(uri, null, null);
    }
  }
}
