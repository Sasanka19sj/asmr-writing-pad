package com.sasanka.writingpad;

import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Receives the app's sound from the page as 16-bit mono audio and saves it as a WAV file. */
public class Recorder {
    private final Context context;
    private File temp;
    private OutputStream out;
    private int rate;

    Recorder(Context context) {
        this.context = context;
    }

    @JavascriptInterface
    public synchronized void start(int sampleRate) {
        stop();
        try {
            rate = sampleRate;
            temp = new File(context.getCacheDir(), "recording.pcm");
            out = new FileOutputStream(temp);
        } catch (IOException e) {
            toast("Could not start recording");
        }
    }

    @JavascriptInterface
    public synchronized void add(String base64) {
        if (out == null) return;
        try {
            out.write(Base64.decode(base64, Base64.DEFAULT));
        } catch (IOException e) {
            toast("Recording problem. Check free storage.");
        }
    }

    @JavascriptInterface
    public synchronized void stop() {
        if (out == null) return;
        try {
            out.close();
            out = null;
            if (temp.length() == 0) return;
            String name = "writing-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date()) + ".wav";
            String where = save(name);
            temp.delete();
            toast("Saved " + where);
        } catch (IOException e) {
            out = null;
            toast("Could not save the audio file");
        }
    }

    private String save(String name) throws IOException {
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            v.put(MediaStore.MediaColumns.MIME_TYPE, "audio/wav");
            v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/ASMR Writing Pad");
            Uri uri = context.getContentResolver().insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, v);
            if (uri == null) throw new IOException("no file");
            try (OutputStream o = context.getContentResolver().openOutputStream(uri)) {
                writeWav(o);
            }
            return "Music/ASMR Writing Pad/" + name;
        }
        File file = new File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC), name);
        try (OutputStream o = new FileOutputStream(file)) {
            writeWav(o);
        }
        return file.getPath();
    }

    private void writeWav(OutputStream o) throws IOException {
        int size = (int) temp.length();
        ByteBuffer h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        h.put("RIFF".getBytes()).putInt(36 + size).put("WAVEfmt ".getBytes());
        h.putInt(16).putShort((short) 1).putShort((short) 1).putInt(rate).putInt(rate * 2);
        h.putShort((short) 2).putShort((short) 16).put("data".getBytes()).putInt(size);
        o.write(h.array());
        try (InputStream in = new FileInputStream(temp)) {
            byte[] buffer = new byte[65536];
            int n;
            while ((n = in.read(buffer)) > 0) o.write(buffer, 0, n);
        }
    }

    private void toast(String text) {
        android.os.Handler main = new android.os.Handler(context.getMainLooper());
        main.post(() -> Toast.makeText(context, text, Toast.LENGTH_LONG).show());
    }
}
