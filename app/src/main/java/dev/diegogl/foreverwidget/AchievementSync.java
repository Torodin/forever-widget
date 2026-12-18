package dev.diegogl.foreverwidget;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Descarga los logros del personaje y los completa con los datos del juego
 * (puntos de cada logro, categoría a la que pertenece, total por categoría).
 * Esos datos casi no cambian, así que se guardan en {@code cache} y cada vez
 * solo se piden los logros nuevos.
 *
 * Si algo de los datos del juego falla, se enseña lo que haya: los puntos y los
 * logros recientes salen del perfil del personaje y no dependen de ello.
 */
final class AchievementSync {
    /** Tope de logros nuevos que se consultan por descarga, para que la primera no tarde minutos. */
    private static final int MAX_DETAILS = 120;
    /** Logros que se enseñan al abrir una categoría. */
    private static final int KEEP = 5;
    private static final int CATEGORIES = 4;

    private final BlizzardApi api;
    private final JSONObject cache;
    /** id de logro -> [puntos, categoría] */
    private final JSONObject details;
    /** id de categoría -> categoría padre, o 0 */
    private final JSONObject parents;
    /** id de categoría -> [total para Alianza, total para Horda] */
    private final JSONObject totals;
    private boolean offline;
    /** true si hay datos nuevos que guardar en la caché. */
    boolean changed;

    AchievementSync(BlizzardApi api, JSONObject cache) {
        this.api = api;
        this.cache = cache;
        details = sub("ach");
        parents = sub("cat");
        totals = sub("tot");
    }

    /** null si Blizzard no tiene logros de ese personaje. */
    Achievements run(String slug, String faction) throws IOException {
        JSONObject summary = api.achievementSummary(slug);
        if (summary == null) return null;

        List<Achievements.Entry> done = new ArrayList<>();
        JSONArray list = summary.optJSONArray("achievements");
        for (int i = 0; list != null && i < list.length(); i++) {
            JSONObject o = list.optJSONObject(i);
            JSONObject info = o == null ? null : o.optJSONObject("achievement");
            // Los que van a medias no traen fecha de logro.
            if (info == null || o.optLong("completed_timestamp") <= 0) continue;
            Achievements.Entry e = new Achievements.Entry();
            e.id = info.optInt("id");
            e.name = Hero.text(info.opt("name"));
            e.time = o.optLong("completed_timestamp");
            done.add(e);
        }
        Collections.sort(done, new Comparator<Achievements.Entry>() {
            @Override
            public int compare(Achievements.Entry a, Achievements.Entry b) {
                return a.time == b.time ? 0 : a.time < b.time ? 1 : -1;
            }
        });

        Achievements a = new Achievements();
        a.points = summary.optInt("total_points");
        a.count = summary.optInt("total_quantity") > 0 ? summary.optInt("total_quantity") : done.size();

        JSONArray progress = summary.optJSONArray("category_progress");
        for (int i = 0; progress != null && i < progress.length(); i++) {
            JSONObject o = progress.optJSONObject(i);
            JSONObject info = o == null ? null : o.optJSONObject("category");
            if (info == null || o.optInt("quantity") <= 0) continue;
            Achievements.Category c = new Achievements.Category();
            c.id = info.optInt("id");
            c.name = Hero.text(info.opt("name"));
            c.count = o.optInt("quantity");
            c.points = o.optInt("points");
            a.categories.add(c);
        }
        Collections.sort(a.categories, new Comparator<Achievements.Category>() {
            @Override
            public int compare(Achievements.Category x, Achievements.Category y) {
                return y.points - x.points;
            }
        });
        while (a.categories.size() > CATEGORIES) a.categories.remove(a.categories.size() - 1);
        for (int i = 0; i < done.size() && i < 2; i++) a.recent.add(done.get(i));

        enrich(a, done, faction);
        return a;
    }

    private void enrich(Achievements a, List<Achievements.Entry> done, String faction) {
        int fetched = 0;
        for (Achievements.Entry e : done) {
            String key = String.valueOf(e.id);
            if (details.has(key)) continue;
            if (fetched++ >= MAX_DETAILS) break;
            JSONObject d = fetch("achievement/" + e.id);
            if (d == null) break;
            JSONObject category = d.optJSONObject("category");
            set(details, key, new JSONArray().put(d.has("points") ? d.optInt("points") : -1)
                    .put(category == null ? 0 : category.optInt("id")));
            changed = true;
        }
        for (Achievements.Entry e : done) {
            JSONArray d = details.optJSONArray(String.valueOf(e.id));
            if (d != null) e.points = d.optInt(0, -1);
        }
        for (Achievements.Category c : a.categories) {
            for (Achievements.Entry e : done) {
                if (c.done.size() >= KEEP) break;
                JSONArray d = details.optJSONArray(String.valueOf(e.id));
                if (d != null && d.optInt(1) != 0 && top(d.optInt(1)) == c.id) c.done.add(e);
            }
            c.total = total(c.id, faction);
            // Un total menor que lo conseguido es un dato que no cuadra: mejor no enseñarlo.
            if (c.total < c.count) c.total = 0;
        }
    }

    /** Categoría de primer nivel a la que pertenece una subcategoría. */
    private int top(int id) {
        for (int hop = 0; hop < 4; hop++) {
            String key = String.valueOf(id);
            if (!parents.has(key)) {
                JSONObject d = fetch("achievement-category/" + id);
                if (d == null) return id;
                JSONObject parent = d.optJSONObject("parent_category");
                set(parents, key, parent == null ? 0 : parent.optInt("id"));
                changed = true;
            }
            int parent = parents.optInt(key);
            if (parent == 0) return id;
            id = parent;
        }
        return id;
    }

    private int total(int id, String faction) {
        String key = String.valueOf(id);
        if (!totals.has(key)) {
            JSONObject d = fetch("achievement-category/" + id);
            if (d == null) return 0;
            JSONObject by = d.optJSONObject("aggregates_by_faction");
            set(totals, key, new JSONArray().put(quantity(by, "alliance")).put(quantity(by, "horde")));
            changed = true;
        }
        JSONArray t = totals.optJSONArray(key);
        int alliance = t.optInt(0), horde = t.optInt(1);
        return "HORDE".equals(faction) ? horde : "ALLIANCE".equals(faction) ? alliance : Math.max(alliance, horde);
    }

    private static int quantity(JSONObject by, String side) {
        JSONObject s = by == null ? null : by.optJSONObject(side);
        return s == null ? 0 : s.optInt("quantity");
    }

    /** null: no se pudo preguntar (sin red, límite de consultas). Vacío: ese dato no existe. */
    private JSONObject fetch(String path) {
        if (offline) return null;
        try {
            JSONObject d = api.staticData(path);
            return d == null ? new JSONObject() : d;
        } catch (IOException e) {
            offline = true;
            return null;
        }
    }

    private JSONObject sub(String key) {
        JSONObject o = cache.optJSONObject(key);
        if (o == null) {
            o = new JSONObject();
            set(cache, key, o);
        }
        return o;
    }

    private static void set(JSONObject o, String key, Object value) {
        try {
            o.put(key, value);
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }
}
