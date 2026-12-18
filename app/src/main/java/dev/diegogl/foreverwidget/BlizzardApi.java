package dev.diegogl.foreverwidget;

import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.Locale;

/**
 * Cliente mínimo de la Profile API de WoW: Forever.
 * Forever no tiene reinos: el personaje es {nombre}-{apellido} en minúsculas
 * y el namespace es profile-forever-{region}.
 */
final class BlizzardApi {
    /** Error con un mensaje que se puede enseñar tal cual. */
    static final class ApiException extends IOException {
        final int status;

        ApiException(int status, String message) {
            super(message);
            this.status = status;
        }
    }

    private final String id;
    private final String secret;
    private final String region;
    private final String apiHost;
    private final String tokenUrl;
    private String token;

    BlizzardApi(String id, String secret, String region) {
        this(id, secret, region, "https://" + region + ".api.blizzard.com", "https://oauth.battle.net/token");
    }

    BlizzardApi(String id, String secret, String region, String apiHost, String tokenUrl) {
        this.id = id;
        this.secret = secret;
        this.region = region;
        this.apiHost = apiHost;
        this.tokenUrl = tokenUrl;
    }

    static String slug(String name, String surname) {
        return (name.trim() + "-" + surname.trim()).toLowerCase(Locale.ROOT);
    }

    Hero hero(String slug) throws IOException {
        JSONObject profile;
        try {
            profile = get(characterUrl(slug, ""));
        } catch (ApiException e) {
            if (e.status == 404) {
                throw new ApiException(404, "No encuentro ese personaje. Tiene que ser nivel 10 o más y haber salido del juego al menos una vez.");
            }
            throw e;
        }
        JSONObject equipment = getOrNull(characterUrl(slug, "/equipment"));
        return Hero.fromApi(profile, equipment);
    }

    /** URL del render de cuerpo entero, o null si Blizzard aún no lo ha generado. */
    String renderUrl(String slug) throws IOException {
        JSONObject media = getOrNull(characterUrl(slug, "/character-media"));
        String url = asset(media, "main-raw");
        return url != null ? url : asset(media, "main-sd-raw");
    }

    /** Resumen de logros del personaje, o null si no hay. */
    JSONObject achievementSummary(String slug) throws IOException {
        return getOrNull(characterUrl(slug, "/achievements"));
    }

    /** Datos del juego (logros, categorías, imágenes), o null si no existen. */
    JSONObject staticData(String path) throws IOException {
        return getOrNull(apiHost + "/data/wow/" + path + "?namespace=static-forever-" + region + "&locale=es_ES");
    }

    /** URL del icono de un logro, o null. */
    String achievementIconUrl(int id) throws IOException {
        return asset(staticData("media/achievement/" + id), "icon");
    }

    /** URL del icono de un objeto, o null. */
    String iconUrl(Hero.Item item) throws IOException {
        // El token solo viaja a la API: un enlace a otro host se ignora.
        if (!item.mediaHref.startsWith(apiHost + "/")) return null;
        return asset(getOrNull(item.mediaHref), "icon");
    }

    /** Descarga una imagen. Devuelve null si no ha cambiado desde {@code since}. */
    byte[] image(String url, long since) throws IOException {
        HttpURLConnection c = open(url);
        try {
            if (since > 0) c.setIfModifiedSince(since);
            int status = c.getResponseCode();
            if (status == 304) return null;
            if (status != 200) throw new ApiException(status, "No se pudo descargar la imagen (" + status + ").");
            return read(c.getInputStream());
        } finally {
            c.disconnect();
        }
    }

    private String characterUrl(String slug, String suffix) throws IOException {
        return apiHost + "/profile/wow/character/" + URLEncoder.encode(slug, "UTF-8").replace("+", "%20")
                + suffix + "?namespace=profile-forever-" + region + "&locale=es_ES";
    }

    private static String asset(JSONObject media, String key) {
        JSONArray assets = media == null ? null : media.optJSONArray("assets");
        for (int i = 0; assets != null && i < assets.length(); i++) {
            JSONObject a = assets.optJSONObject(i);
            if (a != null && key.equals(a.optString("key"))) {
                String value = a.optString("value");
                return value.contains("://") ? value : "https://" + value;
            }
        }
        return null;
    }

    private JSONObject getOrNull(String url) throws IOException {
        try {
            return get(url);
        } catch (ApiException e) {
            if (e.status == 404 || e.status == 403) return null;
            throw e;
        }
    }

    private JSONObject get(String url) throws IOException {
        if (token == null) token = fetchToken();
        HttpURLConnection c = open(url);
        try {
            c.setRequestProperty("Authorization", "Bearer " + token);
            int status = c.getResponseCode();
            if (status == 429) throw new ApiException(status, "Demasiadas consultas a Blizzard. Prueba en un rato.");
            if (status != 200) throw new ApiException(status, "La API de Blizzard ha respondido con un error " + status + ".");
            return json(c);
        } finally {
            c.disconnect();
        }
    }

    private String fetchToken() throws IOException {
        HttpURLConnection c = open(tokenUrl);
        try {
            String basic = Base64.encodeToString((id + ":" + secret).getBytes("UTF-8"), Base64.NO_WRAP);
            c.setRequestProperty("Authorization", "Basic " + basic);
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            c.setDoOutput(true);
            OutputStream out = c.getOutputStream();
            out.write("grant_type=client_credentials".getBytes("UTF-8"));
            out.close();
            int status = c.getResponseCode();
            if (status == 400 || status == 401) {
                throw new ApiException(status, "Blizzard no acepta esas claves. Revisa el Client ID y el Client Secret.");
            }
            if (status != 200) throw new ApiException(status, "No se pudo iniciar sesión en la API (" + status + ").");
            return json(c).optString("access_token");
        } finally {
            c.disconnect();
        }
    }

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        return c;
    }

    private static JSONObject json(HttpURLConnection c) throws IOException {
        try {
            return new JSONObject(new String(read(c.getInputStream()), "UTF-8"));
        } catch (JSONException e) {
            throw new IOException("Respuesta inesperada de la API de Blizzard.", e);
        }
    }

    private static byte[] read(InputStream in) throws IOException {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[16384];
            for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
            return out.toByteArray();
        } finally {
            in.close();
        }
    }
}
