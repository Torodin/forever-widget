package dev.diegogl.foreverwidget;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Logros del personaje: totales, las categorías con más puntos y los últimos conseguidos. */
final class Achievements {
    static final class Entry {
        int id;
        String name = "";
        long time;
        /** -1 mientras no se conozca. */
        int points = -1;

        JSONObject toJson() throws JSONException {
            return new JSONObject().put("id", id).put("name", name).put("time", time).put("points", points);
        }

        static Entry fromJson(JSONObject o) {
            Entry e = new Entry();
            e.id = o.optInt("id");
            e.name = o.optString("name");
            e.time = o.optLong("time");
            e.points = o.optInt("points", -1);
            return e;
        }
    }

    static final class Category {
        int id;
        String name = "";
        int count;
        int points;
        /** 0 si no se conoce. */
        int total;
        /** Los más recientes de esta categoría. */
        final List<Entry> done = new ArrayList<>();
    }

    int points;
    int count;
    final List<Category> categories = new ArrayList<>();
    final List<Entry> recent = new ArrayList<>();

    Category category(int id) {
        for (Category c : categories) {
            if (c.id == id) return c;
        }
        return null;
    }

    /** Todo lo que se dibuja, para descargar sus iconos. */
    List<Entry> shown() {
        List<Entry> out = new ArrayList<>(recent);
        for (Category c : categories) out.addAll(c.done);
        return out;
    }

    JSONObject toJson() throws JSONException {
        JSONArray recents = new JSONArray();
        for (Entry e : recent) recents.put(e.toJson());
        JSONArray cats = new JSONArray();
        for (Category c : categories) {
            JSONArray done = new JSONArray();
            for (Entry e : c.done) done.put(e.toJson());
            cats.put(new JSONObject().put("id", c.id).put("name", c.name).put("count", c.count)
                    .put("points", c.points).put("total", c.total).put("done", done));
        }
        return new JSONObject().put("points", points).put("count", count)
                .put("recent", recents).put("categories", cats);
    }

    static Achievements fromJson(JSONObject o) {
        Achievements a = new Achievements();
        a.points = o.optInt("points");
        a.count = o.optInt("count");
        JSONArray recents = o.optJSONArray("recent");
        for (int i = 0; recents != null && i < recents.length(); i++) {
            if (recents.optJSONObject(i) != null) a.recent.add(Entry.fromJson(recents.optJSONObject(i)));
        }
        JSONArray cats = o.optJSONArray("categories");
        for (int i = 0; cats != null && i < cats.length(); i++) {
            JSONObject j = cats.optJSONObject(i);
            if (j == null) continue;
            Category c = new Category();
            c.id = j.optInt("id");
            c.name = j.optString("name");
            c.count = j.optInt("count");
            c.points = j.optInt("points");
            c.total = j.optInt("total");
            JSONArray done = j.optJSONArray("done");
            for (int k = 0; done != null && k < done.length(); k++) {
                if (done.optJSONObject(k) != null) c.done.add(Entry.fromJson(done.optJSONObject(k)));
            }
            a.categories.add(c);
        }
        return a;
    }
}
