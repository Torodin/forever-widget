package dev.diegogl.foreverwidget;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Lo que el widget necesita saber de un personaje. Se guarda en disco como JSON. */
final class Hero {
    static final class Item {
        int id;
        String quality = "COMMON";
        /** Endpoint que devuelve el icono; solo se usa durante la descarga. */
        String mediaHref = "";
        String name = "";
        /** Líneas de la ficha. Las que empiezan por "+" son efectos y van en verde. */
        final List<String> lines = new ArrayList<>();

        private void line(Object text, boolean effect) {
            // Quita los códigos de color del juego (|cFFxxxxxx ... |r).
            String s = text(text).replaceAll("\\|c[0-9a-fA-F]{8}|\\|r", "").replaceAll("\\s+", " ").trim();
            if (!s.isEmpty()) lines.add((effect ? "+" : " ") + s);
        }

        private void read(JSONObject o) {
            name = text(o.opt("name"));
            String slot = at(o, "inventory_type", "name"), kind = at(o, "item_subclass", "name");
            line(slot.isEmpty() || kind.isEmpty() || slot.equals(kind) ? slot + kind.replace(slot, "")
                    : slot + " · " + kind, false);
            line(at(o, "weapon", "damage", "display_string"), false);
            line(at(o, "weapon", "dps", "display_string"), false);
            line(at(o, "weapon", "attack_speed", "display_string"), false);
            line(at(o, "armor", "display", "display_string"), false);
            line(at(o, "shield_block", "display", "display_string"), false);
            for (JSONObject s : list(o, "stats")) line(at(s, "display", "display_string"), s.optBoolean("is_equip_bonus"));
            for (JSONObject e : list(o, "enchantments")) line(e.opt("display_string"), true);
            for (JSONObject s : list(o, "spells")) line(s.opt("description"), true);
            line(at(o, "set", "display_string"), false);
            line(at(o, "requirements", "level", "display_string"), false);
            line(at(o, "durability", "display_string"), false);
            line(at(o, "binding", "name"), false);
        }
    }

    private static String at(JSONObject o, String... path) {
        for (int i = 0; o != null && i < path.length - 1; i++) o = o.optJSONObject(path[i]);
        return o == null ? "" : text(o.opt(path[path.length - 1]));
    }

    private static List<JSONObject> list(JSONObject o, String key) {
        List<JSONObject> out = new ArrayList<>();
        JSONArray a = o.optJSONArray(key);
        for (int i = 0; a != null && i < a.length(); i++) {
            if (a.optJSONObject(i) != null) out.add(a.optJSONObject(i));
        }
        return out;
    }

    String name = "";
    String surname = "";
    String race = "";
    String className = "";
    String guild = "";
    int classId;
    int level;
    int itemLevel;
    long fetchedAt;
    /** ALLIANCE o HORDE. */
    String faction = "";
    Achievements achievements;
    /** Por tipo de ranura: HEAD, CHEST, MAIN_HAND... */
    final Map<String, Item> items = new LinkedHashMap<>();

    static Hero fromApi(JSONObject profile, JSONObject equipment) {
        Hero h = new Hero();
        h.name = profile.optString("name");
        h.surname = profile.optString("surname");
        h.level = profile.optInt("level");
        JSONObject faction = profile.optJSONObject("faction");
        if (faction != null) h.faction = faction.optString("type");
        h.itemLevel = profile.optInt("equipped_item_level", profile.optInt("average_item_level"));
        JSONObject cls = profile.optJSONObject("character_class");
        if (cls != null) {
            h.classId = cls.optInt("id");
            h.className = text(cls.opt("name"));
        }
        JSONObject race = profile.optJSONObject("race");
        if (race != null) h.race = text(race.opt("name"));
        JSONObject guild = profile.optJSONObject("guild");
        if (guild != null) h.guild = text(guild.opt("name"));

        JSONArray list = equipment == null ? null : equipment.optJSONArray("equipped_items");
        for (int i = 0; list != null && i < list.length(); i++) {
            JSONObject o = list.optJSONObject(i);
            if (o == null || o.optJSONObject("slot") == null || o.optJSONObject("item") == null) continue;
            Item item = new Item();
            item.id = o.optJSONObject("item").optInt("id");
            JSONObject q = o.optJSONObject("quality");
            if (q != null) item.quality = q.optString("type", "COMMON");
            JSONObject media = o.optJSONObject("media");
            JSONObject key = media == null ? null : media.optJSONObject("key");
            if (key != null) item.mediaHref = key.optString("href");
            item.read(o);
            h.items.put(o.optJSONObject("slot").optString("type"), item);
        }
        return h;
    }

    /** Los textos llegan como cadena o, si se ignora el locale, como mapa de idiomas. */
    static String text(Object value) {
        if (value instanceof String) return (String) value;
        if (value instanceof JSONObject) {
            JSONObject o = (JSONObject) value;
            for (String locale : new String[]{"es_ES", "es_MX", "en_GB", "en_US"}) {
                if (o.opt(locale) instanceof String) return o.optString(locale);
            }
        }
        return "";
    }

    JSONObject toJson() throws JSONException {
        JSONObject equipped = new JSONObject();
        for (Map.Entry<String, Item> e : items.entrySet()) {
            equipped.put(e.getKey(), new JSONObject()
                    .put("id", e.getValue().id).put("quality", e.getValue().quality)
                    .put("name", e.getValue().name).put("lines", new JSONArray(e.getValue().lines)));
        }
        JSONObject out = new JSONObject().put("name", name).put("surname", surname).put("race", race)
                .put("className", className).put("classId", classId).put("guild", guild)
                .put("level", level).put("itemLevel", itemLevel).put("fetchedAt", fetchedAt)
                .put("items", equipped).put("faction", faction);
        if (achievements != null) out.put("achievements", achievements.toJson());
        return out;
    }

    static Hero fromJson(JSONObject o) {
        Hero h = new Hero();
        h.name = o.optString("name");
        h.surname = o.optString("surname");
        h.race = o.optString("race");
        h.className = o.optString("className");
        h.classId = o.optInt("classId");
        h.guild = o.optString("guild");
        h.level = o.optInt("level");
        h.itemLevel = o.optInt("itemLevel");
        h.fetchedAt = o.optLong("fetchedAt");
        h.faction = o.optString("faction");
        if (o.optJSONObject("achievements") != null) h.achievements = Achievements.fromJson(o.optJSONObject("achievements"));
        JSONObject equipped = o.optJSONObject("items");
        if (equipped != null) {
            for (Iterator<String> it = equipped.keys(); it.hasNext(); ) {
                String slot = it.next();
                JSONObject v = equipped.optJSONObject(slot);
                if (v == null) continue;
                Item item = new Item();
                item.id = v.optInt("id");
                item.quality = v.optString("quality", "COMMON");
                item.name = v.optString("name");
                JSONArray lines = v.optJSONArray("lines");
                for (int i = 0; lines != null && i < lines.length(); i++) item.lines.add(lines.optString(i));
                h.items.put(slot, item);
            }
        }
        return h;
    }
}
