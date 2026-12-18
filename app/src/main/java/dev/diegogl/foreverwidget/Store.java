package dev.diegogl.foreverwidget;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/** Claves, personaje asignado a cada widget y caché de datos e imágenes. */
final class Store {
    /** Los términos de la API no permiten conservar los datos más de 30 días. */
    private static final long MAX_AGE = 30L * 24 * 60 * 60 * 1000;
    /** Todas las descargas usan los mismos ficheros: de una en una. */
    private static final Object LOCK = new Object();

    private final SharedPreferences prefs;
    private final File dir;

    Store(Context context) {
        prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE);
        dir = context.getFilesDir();
    }

    String clientId() { return prefs.getString("client_id", ""); }

    String clientSecret() { return prefs.getString("client_secret", ""); }

    boolean hasKeys() { return !clientId().isEmpty() && !clientSecret().isEmpty(); }

    void saveKeys(String id, String secret) {
        prefs.edit().putString("client_id", id).putString("client_secret", secret).apply();
    }

    /** {nombre, apellido, región}, o null si ese widget no está configurado. */
    String[] target(int widgetId) {
        String name = prefs.getString("name_" + widgetId, null);
        if (name == null) return null;
        return new String[]{name, prefs.getString("surname_" + widgetId, ""), prefs.getString("region_" + widgetId, "eu")};
    }

    void assign(int widgetId, String name, String surname, String region) {
        prefs.edit().putString("name_" + widgetId, name).putString("surname_" + widgetId, surname)
                .putString("region_" + widgetId, region).apply();
    }

    void forget(int widgetId) {
        prefs.edit().remove("name_" + widgetId).remove("surname_" + widgetId).remove("region_" + widgetId)
                .remove("selected_" + widgetId).remove("view_" + widgetId).apply();
    }

    /** Ranura cuya ficha está abierta en ese widget, o "". */
    String selected(int widgetId) { return prefs.getString("selected_" + widgetId, ""); }

    void select(int widgetId, String slot) { prefs.edit().putString("selected_" + widgetId, slot).apply(); }

    /** "" = Equipo, "ach" = Logros, "cat:{id}" = una categoría de logros. */
    String view(int widgetId) { return prefs.getString("view_" + widgetId, ""); }

    void setView(int widgetId, String view) { prefs.edit().putString("view_" + widgetId, view).apply(); }

    private static String key(String[] t) {
        // hashCode evita caracteres raros en el nombre del fichero.
        return t[2] + "_" + Integer.toHexString(BlizzardApi.slug(t[0], t[1]).hashCode());
    }

    Hero hero(String[] target) {
        File file = new File(dir, key(target) + ".json");
        if (!file.exists()) return null;
        try {
            Hero h = Hero.fromJson(new JSONObject(new String(Files.read(file), "UTF-8")));
            return System.currentTimeMillis() - h.fetchedAt > MAX_AGE ? null : h;
        } catch (IOException | JSONException e) {
            return null;
        }
    }

    Bitmap render(String[] target) {
        return BitmapFactory.decodeFile(new File(dir, key(target) + ".png").getPath());
    }

    Map<Integer, Bitmap> icons(Hero hero) {
        Map<Integer, Bitmap> out = new HashMap<>();
        for (Hero.Item item : hero.items.values()) {
            Bitmap b = BitmapFactory.decodeFile(iconFile(item.id).getPath());
            if (b != null) out.put(item.id, b);
        }
        if (hero.achievements != null) {
            // Los iconos de logros llevan el id en negativo para no pisar a los de objetos.
            for (Achievements.Entry e : hero.achievements.shown()) {
                Bitmap b = BitmapFactory.decodeFile(achievementIcon(e.id).getPath());
                if (b != null) out.put(-e.id, b);
            }
        }
        return out;
    }

    private File iconFile(int itemId) { return new File(dir, "icon_" + itemId + ".img"); }

    private File achievementIcon(int id) { return new File(dir, "achievement_" + id + ".img"); }

    /** Datos del juego ya descargados (puntos de cada logro, categorías). Caducan con el resto. */
    private JSONObject staticCache(String region) {
        try {
            JSONObject c = new JSONObject(new String(Files.read(new File(dir, "static_" + region + ".json")), "UTF-8"));
            if (System.currentTimeMillis() - c.optLong("since") <= MAX_AGE) return c;
        } catch (IOException | JSONException ignored) {
        }
        try {
            return new JSONObject().put("since", System.currentTimeMillis());
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    private void saveStaticCache(String region, JSONObject cache) {
        try {
            Files.write(new File(dir, "static_" + region + ".json"), cache.toString().getBytes("UTF-8"));
        } catch (IOException ignored) {
        }
    }

    /** Descarga el personaje y sus imágenes. Bloquea: nunca desde el hilo principal. */
    void sync(BlizzardApi api, String[] target) throws IOException {
        synchronized (LOCK) {
            String slug = BlizzardApi.slug(target[0], target[1]);
            Hero hero = api.hero(slug);
            Hero previous = hero(target);

            // Si falla una imagen se conserva la anterior y el resto sigue adelante.
            try {
                File file = new File(dir, key(target) + ".png");
                String url = api.renderUrl(BlizzardApi.slug(target[0], target[1]));
                byte[] data = url == null ? null : api.image(url, file.exists() ? file.lastModified() : 0);
                Bitmap full = data == null ? null : BitmapFactory.decodeByteArray(data, 0, data.length);
                if (full != null) Files.writePng(file, trim(full));
            } catch (IOException ignored) {
            }
            for (Hero.Item item : hero.items.values()) {
                File file = iconFile(item.id);
                if (file.exists()) continue;
                try {
                    String url = api.iconUrl(item);
                    byte[] data = url == null ? null : api.image(url, 0);
                    if (data != null) Files.write(file, data);
                } catch (IOException ignored) {
                }
            }

            JSONObject cache = staticCache(target[2]);
            AchievementSync sync = new AchievementSync(api, cache);
            try {
                hero.achievements = sync.run(slug, hero.faction);
            } catch (IOException ignored) {
            } finally {
                if (sync.changed) saveStaticCache(target[2], cache);
            }
            // Si ahora no hay red para los logros, se conservan los de la vez anterior.
            if (hero.achievements == null && previous != null) hero.achievements = previous.achievements;
            if (hero.achievements != null) {
                for (Achievements.Entry e : hero.achievements.shown()) {
                    File file = achievementIcon(e.id);
                    if (file.exists()) continue;
                    try {
                        String url = api.achievementIconUrl(e.id);
                        byte[] data = url == null ? null : api.image(url, 0);
                        if (data != null) Files.write(file, data);
                    } catch (IOException ignored) {
                    }
                }
            }

            hero.fetchedAt = System.currentTimeMillis();
            try {
                Files.write(new File(dir, key(target) + ".json"), hero.toJson().toString().getBytes("UTF-8"));
            } catch (JSONException e) {
                throw new IOException(e);
            }
        }
    }

    /** El render trae mucho margen transparente: se recorta a la figura. */
    private static Bitmap trim(Bitmap src) {
        int w = src.getWidth(), h = src.getHeight();
        int left = w, top = h, right = -1, bottom = -1;
        int[] row = new int[w];
        for (int y = 0; y < h; y++) {
            src.getPixels(row, 0, w, 0, y, w, 1);
            for (int x = 0; x < w; x++) {
                if ((row[x] >>> 24) > 24) {
                    if (x < left) left = x;
                    if (x > right) right = x;
                    if (y < top) top = y;
                    bottom = y;
                }
            }
        }
        if (right < left) return src;
        return Bitmap.createBitmap(src, left, top, right - left + 1, bottom - top + 1);
    }

    private static final class Files {
        static byte[] read(File file) throws IOException {
            byte[] data = new byte[(int) file.length()];
            java.io.DataInputStream in = new java.io.DataInputStream(new java.io.FileInputStream(file));
            try {
                in.readFully(data);
            } finally {
                in.close();
            }
            return data;
        }

        /** Escribe aparte y renombra: el widget nunca lee un fichero a medias. */
        static void write(File file, byte[] data) throws IOException {
            File tmp = new File(file.getPath() + ".tmp");
            FileOutputStream out = new FileOutputStream(tmp);
            try {
                out.write(data);
            } finally {
                out.close();
            }
            if (!tmp.renameTo(file)) throw new IOException("No se pudo guardar " + file.getName());
        }

        static void writePng(File file, Bitmap bitmap) throws IOException {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
            write(file, out.toByteArray());
        }
    }
}
