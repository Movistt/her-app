package com.her.nativeapp;

import android.content.Context;
import android.util.Base64;
import org.json.*;
import java.io.*;
import java.util.*;

/** All data in one JSON file; pictures live as separate files. Reads the web app's backup format. */
final class Store {
    final File dir, imgDir, dataFile;
    JSONObject data = new JSONObject();
    long stamp; // file time of what we hold, to notice changes made from a widget

    Store(Context c) {
        dir = c.getFilesDir(); imgDir = new File(dir, "img"); imgDir.mkdirs();
        dataFile = new File(dir, "her.json");
        try (InputStream in = new FileInputStream(dataFile)) { data = new JSONObject(new String(readAll(in), "UTF-8")); }
        catch (Exception e) { data = new JSONObject(); }
        stamp = dataFile.lastModified();
    }

    JSONArray list(String store) { JSONArray a = data.optJSONArray(store); return a == null ? new JSONArray() : a; }
    JSONObject profile() { JSONArray a = list("profile"); return a.length() > 0 ? a.optJSONObject(0) : new JSONObject(); }
    boolean empty() { return list("photos").length() + list("letters").length() + list("about").length() + list("wishes").length() == 0 && !profile().has("name"); }

    void save() {
        try (FileOutputStream o = new FileOutputStream(dataFile)) { o.write(data.toString().getBytes("UTF-8")); } catch (IOException ignored) {}
        stamp = dataFile.lastModified();
    }

    /** Replace everything with a web-app backup file. Returns a short summary. */
    String importBackup(InputStream in) throws Exception {
        JSONObject root = new JSONObject(new String(readAll(in), "UTF-8"));
        if (!"HER".equals(root.optString("app"))) throw new Exception("Not a HER backup");
        JSONObject stores = root.getJSONObject("stores");
        for (File f : imgDir.listFiles()) f.delete();
        int[] n = {0};
        walk(stores, n);
        data = stores;
        save();
        return list("photos").length() + " pictures, " + list("letters").length() + " letters";
    }

    /** {"$bin": base64} → file on disk, replaced by {"$file": name}. */
    private void walk(Object o, int[] n) throws Exception {
        if (o instanceof JSONArray) { JSONArray a = (JSONArray) o; for (int i = 0; i < a.length(); i++) walk(a.get(i), n); }
        else if (o instanceof JSONObject) {
            JSONObject j = (JSONObject) o;
            List<String> keys = new ArrayList<>(); for (Iterator<String> it = j.keys(); it.hasNext();) keys.add(it.next());
            for (String k : keys) {
                Object v = j.get(k);
                if (v instanceof JSONObject && ((JSONObject) v).has("$bin") && ((JSONObject) v).length() == 1) {
                    String name = "i" + (n[0]++);
                    try (FileOutputStream f = new FileOutputStream(new File(imgDir, name))) { f.write(Base64.decode(((JSONObject) v).getString("$bin"), Base64.DEFAULT)); }
                    j.put(k, new JSONObject().put("$file", name));
                } else walk(v, n);
            }
        }
    }



    /** Write everything as one web-compatible backup file (pictures inline as base64). */
    void exportBackup(OutputStream out) throws Exception {
        JSONObject copy = new JSONObject(data.toString());
        inline(copy);
        JSONObject root = new JSONObject().put("app", "HER").put("version", 1).put("stores", copy);
        out.write(root.toString().getBytes("UTF-8"));
    }

    private void inline(Object o) throws Exception {
        if (o instanceof JSONArray) { JSONArray a = (JSONArray) o; for (int i = 0; i < a.length(); i++) inline(a.get(i)); }
        else if (o instanceof JSONObject) {
            JSONObject j = (JSONObject) o; List<String> keys = new ArrayList<>(); for (Iterator<String> it = j.keys(); it.hasNext();) keys.add(it.next());
            for (String k : keys) { Object v = j.get(k);
                if (v instanceof JSONObject && ((JSONObject) v).has("$file")) {
                    try (InputStream in = new FileInputStream(new File(imgDir, ((JSONObject) v).getString("$file")))) { j.put(k, new JSONObject().put("$bin", Base64.encodeToString(readAll(in), Base64.NO_WRAP))); } catch (IOException e) { j.remove(k); }
                } else inline(v); }
        }
    }

    JSONArray ensure(String name) {
        JSONArray a = data.optJSONArray(name);
        if (a == null) { a = new JSONArray(); try { data.put(name, a); } catch (JSONException ignored) {} }
        return a;
    }
    JSONObject profileObj() {
        JSONArray a = ensure("profile");
        if (a.length() == 0) a.put(new JSONObject());
        return a.optJSONObject(0);
    }
    void remove(String name, JSONObject o) {
        JSONArray a = ensure(name);
        for (int i = 0; i < a.length(); i++) if (a.opt(i) == o) { a.remove(i); break; }
    }

    /** Copy a picked picture into app storage, downscaled to 1600px and rotated upright. */
    JSONObject addImage(InputStream in) throws Exception {
        byte[] raw = readAll(in);
        android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options(); o.inJustDecodeBounds = true;
        android.graphics.BitmapFactory.decodeByteArray(raw, 0, raw.length, o);
        int s = 1; while (Math.max(o.outWidth, o.outHeight) / (s * 2) >= 1600) s *= 2;
        o.inJustDecodeBounds = false; o.inSampleSize = s;
        android.graphics.Bitmap b = android.graphics.BitmapFactory.decodeByteArray(raw, 0, raw.length, o);
        if (b == null) throw new Exception("Not a picture");
        int rot = 0;
        try {
            int ori = new android.media.ExifInterface(new ByteArrayInputStream(raw)).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1);
            rot = ori == 6 ? 90 : ori == 3 ? 180 : ori == 8 ? 270 : 0;
        } catch (Exception ignored) {}
        if (rot != 0) { android.graphics.Matrix m = new android.graphics.Matrix(); m.postRotate(rot); b = android.graphics.Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true); }
        String name = "u" + System.nanoTime();
        try (FileOutputStream f = new FileOutputStream(new File(imgDir, name))) { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, f); }
        return new JSONObject().put("data", new JSONObject().put("$file", name)).put("w", b.getWidth()).put("h", b.getHeight());
    }

    File imageFile(JSONObject image) {
        if (image == null) return null;
        JSONObject d = image.optJSONObject("data");
        String f = d == null ? null : d.optString("$file", null);
        return f == null ? null : new File(imgDir, f);
    }

    static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[65536]; int r;
        while ((r = in.read(b)) > 0) o.write(b, 0, r);
        return o.toByteArray();
    }
}
