package dev.diegogl.foreverwidget;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Map;

/**
 * Dibuja la tarjeta del personaje. Todas las medidas van en dp.
 * Tiene tres pantallas: Equipo, Logros y una categoría de logros, con las pestañas debajo del marco.
 *
 * La maqueta mide 360 x 516. Las filas, pestañas y franjas son fracciones del tamaño porque
 * widget.xml coloca las zonas táctiles con los mismos pesos: si cambias unas, cambian las otras.
 */
final class Card {
    private static final float DW = 360f, DH = 516f;
    /** Primera fila del equipo, paso entre filas y tamaño de ranura (fracciones del alto). */
    private static final float TOP = 73f / DH, ROW = 41f / DH, SLOT = 54f / DH;
    /** Franja táctil lateral y paso horizontal de las armas (fracciones del ancho). */
    private static final float SIDE = .21f, WSTEP = 41f / DW, MARGIN = 19f / DW;
    /** Marco: arriba y abajo, en fracciones del alto. */
    private static final float FRAME_TOP = 8f / DH, FRAME_BOTTOM = 474f / DH;
    /** Pestañas: franja táctil de abajo y su reparto horizontal (fracciones del ancho). */
    static final float TABS_ZONE = .915f;
    private static final float TAB_X = 26f / DW, TAB_W = 104f / DW, TAB_GAP = 6f / DW;
    /** Primera fila de categorías de logros y su alto; zona de la flecha de volver. */
    static final float CAT_TOP = 155f / DH, CAT_ROW = 33f / DH, BACK_RIGHT = .20f, BACK_BOTTOM = .26f;
    private static final float CHAMFER = 7f;
    /** Alto en dp por debajo del cual el widget se dibuja compacto (hasta unos 2 bloques). */
    static final float COMPACT_BELOW = 170f;
    /** Compacto: primera fila y alto de fila, en fracciones del alto (widget_compact.xml usa los mismos). */
    static final float C_TOP = .15f, C_ROW = .10f;
    static final String[] LEFT = {"HEAD", "NECK", "SHOULDER", "BACK", "CHEST", "SHIRT", "TABARD", "WRIST"};
    static final String[] RIGHT = {"HANDS", "WAIST", "LEGS", "FEET", "FINGER_1", "FINGER_2", "TRINKET_1", "TRINKET_2"};
    static final String[] WEAPONS = {"MAIN_HAND", "OFF_HAND", "RANGED"};
    private static final String[] MONTHS = {"ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic"};
    private static final int WHITE = 0xFFFFFFFF, GOLD = 0xFFFFD100, GREEN = 0xFF4BE35A;
    private static final int LINE = 0xFF6F6A62;

    /** Imágenes del marco, las pestañas, las ranuras y el fondo. Se leen una vez. */
    private static Bitmap frameArt, tabArt, slotArt, textureArt;

    private final Canvas canvas;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint crisp = new Paint();
    private final float w, h, k, u;
    private final boolean compact;
    private final Hero hero;
    private final Bitmap render;
    private final Map<Integer, Bitmap> icons;
    private final String selected;

    private Card(Canvas canvas, float w, float h, Hero hero, Bitmap render, Map<Integer, Bitmap> icons,
                 String selected) {
        this.selected = selected;
        this.canvas = canvas;
        this.w = w;
        this.h = h;
        this.u = Math.min(w / DW, h / DH);
        this.k = Math.max(.6f, Math.min(1.3f, u));
        this.compact = isCompact(h);
        this.hero = hero;
        this.render = render;
        this.icons = icons;
        crisp.setFilterBitmap(false);
    }

    /** Con dos bloques de alto solo se dibuja el equipo: sin datos de abajo, logros ni pestañas. */
    static boolean isCompact(float hDp) {
        return hDp < COMPACT_BELOW;
    }

    private static synchronized void load(Context context) {
        if (frameArt != null) return;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inScaled = false;
        frameArt = BitmapFactory.decodeResource(context.getResources(), R.drawable.ui_frame, o);
        tabArt = BitmapFactory.decodeResource(context.getResources(), R.drawable.ui_tab, o);
        slotArt = BitmapFactory.decodeResource(context.getResources(), R.drawable.ui_slot, o);
        textureArt = BitmapFactory.decodeResource(context.getResources(), R.drawable.ui_texture, o);
    }

    /**
     * @param view     "" (equipo), "ach" (logros) o "cat:{id}" (una categoría)
     * @param selected ranura del equipo con la ficha abierta, o ""
     */
    static Bitmap draw(Context context, Hero hero, Bitmap render, Map<Integer, Bitmap> icons, String view,
                       String selected, String message, float wDp, float hDp, float scale) {
        load(context);
        Bitmap out = Bitmap.createBitmap(Math.max(1, Math.round(wDp * scale)),
                Math.max(1, Math.round(hDp * scale)), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        canvas.scale(scale, scale);
        Card card = new Card(canvas, wDp, hDp, hero, render, icons, selected);
        card.background();
        if (hero == null) {
            card.message(message);
            card.border();
            return out;
        }
        Achievements.Category open = null;
        if (view.startsWith("cat:") && hero.achievements != null) {
            open = hero.achievements.category(number(view.substring(4)));
        }
        boolean logros = (view.equals("ach") || open != null) && !card.compact;
        card.header();
        if (logros) card.achievementsTab(open);
        else card.sheet();
        card.border();
        if (!card.compact) card.tabs(logros);
        return out;
    }

    /** Hueco del marco: de arriba a abajo y a los lados. */
    private RectF frame() {
        float side = 8 * u;
        if (compact) return new RectF(side / 2, h * .015f, w - side / 2, h * .985f);
        return new RectF(side, h * FRAME_TOP, w - side, h * FRAME_BOTTOM);
    }

    private Path chamfered(RectF r, float c) {
        Path p = new Path();
        p.moveTo(r.left + c, r.top);
        p.lineTo(r.right - c, r.top);
        p.lineTo(r.right, r.top + c);
        p.lineTo(r.right, r.bottom - c);
        p.lineTo(r.right - c, r.bottom);
        p.lineTo(r.left + c, r.bottom);
        p.lineTo(r.left, r.bottom - c);
        p.lineTo(r.left, r.top + c);
        p.close();
        return p;
    }

    private void texture(Path clip, boolean light) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new BitmapShader(textureArt, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
        canvas.drawPath(clip, p);
        if (light) {
            Paint l = new Paint(Paint.ANTI_ALIAS_FLAG);
            l.setColor(0x0DFFFFFF);
            canvas.drawPath(clip, l);
        }
    }

    private void background() {
        RectF f = frame();
        texture(chamfered(f, CHAMFER), false);
    }

    /** Marco de tres píxeles con las esquinas cortadas, encima del contenido. */
    private void border() {
        nine(frameArt, frame(), 10, 10, true);
    }

    /** Dibuja una imagen de nueve partes a 1:1: las esquinas no se estiran y los lados sí. */
    private void nine(Bitmap b, RectF d, int slice, float bw, boolean top) {
        int[] xs = {0, slice, b.getWidth() - slice, b.getWidth()};
        int[] ys = {0, slice, b.getHeight() - slice, b.getHeight()};
        float[] dx = {d.left, d.left + bw, d.right - bw, d.right};
        float[] dy = {d.top, top ? d.top + bw : d.top, d.bottom - bw, d.bottom};
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 3; c++) {
                if (r == 1 && c == 1) continue;
                if (!top && r == 0) continue;
                int sr = !top && r == 1 ? 1 : r;
                canvas.drawBitmap(b, new Rect(xs[c], ys[sr], xs[c + 1], ys[sr + 1]),
                        new RectF(dx[c], dy[r], dx[c + 1], dy[r + 1]), paint);
            }
        }
    }

    private void message(String message) {
        float y = h / 2 - 4;
        text(w / 2, y, "Forever Widget", 18 * k, WHITE, true, w - 48, Paint.Align.CENTER);
        text(w / 2, y + 22 * k, message, 13 * k, GOLD, false, w - 48, Paint.Align.CENTER);
    }

    private float y(float px) { return px * h / DH; }

    private float pad() { return 23 * u; }

    /** Nombre, nivel y hermandad, centrados bajo el borde de arriba. */
    private void header() {
        float max = w - 48 * u;
        if (compact) {
            text(w / 2, h * .105f, hero.name + " " + hero.surname, Math.min(14 * k, h * .085f), WHITE, true, max, Paint.Align.CENTER);
            return;
        }
        text(w / 2, y(36), hero.name + " " + hero.surname, 16 * k, WHITE, true, max, Paint.Align.CENTER);
        text(w / 2, y(52), summary(13 * k, max), 13 * k, GOLD, false, max, Paint.Align.CENTER);
        if (!hero.guild.isEmpty()) {
            text(w / 2, y(67), "<" + hero.guild + ">", 13 * k, GOLD, false, max, Paint.Align.CENTER);
        }
    }

    /** Pestañas colgadas bajo el marco, con las esquinas de abajo cortadas. */
    private void tabs(boolean achievements) {
        RectF f = frame();
        for (int i = 0; i < 2; i++) {
            boolean on = (i == 1) == achievements;
            float left = w * (TAB_X + i * (TAB_W + TAB_GAP)), right = left + w * TAB_W;
            float top = f.bottom - 2 * u, bottom = top + (on ? 30 : 26) * u;
            RectF r = new RectF(left, top, right, bottom);
            float c = 9.5f;
            Path p = new Path();
            p.moveTo(r.left, r.top);
            p.lineTo(r.right, r.top);
            p.lineTo(r.right, r.bottom - c);
            p.lineTo(r.right - c, r.bottom);
            p.lineTo(r.left + c, r.bottom);
            p.lineTo(r.left, r.bottom - c);
            p.close();
            texture(p, on);
            nine(tabArt, r, 10, 10, false);
            text(r.centerX(), (f.bottom + r.bottom - 3) / 2 + 4.2f * k, i == 0 ? "Equipo" : "Logros", 12 * k,
                    on ? WHITE : GOLD, true, r.width() - 12, Paint.Align.CENTER);
        }
    }

    /**
     * Equipo a los lados, figura en el centro, armas a sus pies y datos debajo.
     */
    private void sheet() {
        float rowTop = compact ? h * C_TOP : h * TOP, pitch = compact ? h * C_ROW : h * ROW;
        float size = Math.min(compact ? pitch * 1.32f : h * SLOT, w * .15f);
        float x0 = w * MARGIN;
        Hero.Item open = hero.items.get(selected);

        RectF middle = new RectF(x0 + size + 6 * u, rowTop, w - x0 - size - 6 * u, rowTop + pitch * 7);
        if (open == null) figure(middle);
        else details(open, middle, k);

        for (int i = 0; i < 8; i++) {
            float y = rowTop + i * pitch;
            slot(LEFT[i], x0, y, size);
            slot(RIGHT[i], w - x0 - size, y, size);
        }
        for (int i = 0; i < 3; i++) {
            slot(WEAPONS[i], w / 2 + (i - 1) * w * WSTEP - size / 2, rowTop + 7 * pitch, size);
        }

        if (compact) return;
        // Datos del personaje, a dos columnas, bajo las ranuras.
        float top = y(419), px = w * MARGIN + 6 * u, mid = w / 2 + 4 * u, right = w - w * MARGIN - 6 * u;
        int worn = 0;
        for (String s : LEFT) if (hero.items.containsKey(s)) worn++;
        for (String s : RIGHT) if (hero.items.containsKey(s)) worn++;
        stat(px, mid - 14 * u, top + 17 * k, "Nivel de objeto", hero.itemLevel > 0 ? String.valueOf(hero.itemLevel) : "—");
        stat(px, mid - 14 * u, top + 34 * k, "Equipo", worn + "/16");
        stat(mid, right, top + 17 * k, "Nivel", String.valueOf(hero.level));
        stat(mid, right, top + 34 * k, "Clase", hero.className);
    }

    /** Etiqueta amarilla a la izquierda y valor blanco a la derecha. */
    private void stat(float left, float right, float base, String label, String value) {
        paint.setTextSize(13 * k);
        font(false);
        float valueWidth = Math.min(paint.measureText(value), (right - left) * .6f);
        text(right, base, value, 13 * k, WHITE, false, (right - left) * .6f, Paint.Align.RIGHT);
        text(left, base, label, 13 * k, GOLD, false, right - left - valueWidth - 6, Paint.Align.LEFT);
    }

    private void achievementsTab(Achievements.Category open) {
        Achievements a = hero.achievements;
        if (a == null) {
            text(w / 2, h * .45f, "Sin datos de logros todavía", 14 * k, WHITE, false, w - 48, Paint.Align.CENTER);
            text(w / 2, h * .45f + 20 * k, "Se cargan al actualizar el personaje", 12 * k, GOLD, false, w - 48, Paint.Align.CENTER);
        } else if (open != null) {
            category(open);
        } else {
            overview(a);
        }
    }

    private void heading(String s, float baseline) {
        float pad = pad();
        text(pad, y(baseline), s, 12 * k, GOLD, true, w - pad * 2, Paint.Align.LEFT);
        paint.setColor(LINE);
        canvas.drawRect(pad, y(baseline + 3), w - pad, y(baseline + 3) + 1, paint);
        paint.setColor(WHITE);
    }

    private void overview(Achievements a) {
        float pad = pad();
        String total = String.valueOf(a.points);
        font(true);
        paint.setTextSize(30 * k);
        float numberWidth = Math.min(paint.measureText(total), w * .4f);
        text(pad + 8, y(105), total, 30 * k, GOLD, true, w * .4f, Paint.Align.LEFT);
        float x = pad + 8 + numberWidth + 12, max = w - x - pad;
        text(x, y(94), "puntos de logro", 13 * k, WHITE, false, max, Paint.Align.LEFT);
        text(x, y(110), a.count + " logros completados", 13 * k, GOLD, false, max, Paint.Align.LEFT);

        heading("CATEGORÍAS", 142);
        for (int i = 0; i < a.categories.size(); i++) {
            Achievements.Category c = a.categories.get(i);
            float top = h * (CAT_TOP + i * CAT_ROW), base = top + y(12);
            String right = (c.total > 0 ? c.count + "/" + c.total : c.count + " logros") + " · " + c.points + " pts";
            font(false);
            paint.setTextSize(13 * k);
            float rightWidth = Math.min(paint.measureText(right), w * .6f);
            text(w - pad, base, right, 13 * k, WHITE, false, w * .6f, Paint.Align.RIGHT);
            text(pad, base, c.name, 13 * k, GOLD, false, w - pad * 2 - rightWidth - 10, Paint.Align.LEFT);
            if (c.total > 0) bar(pad, top + y(18), w - pad * 2, Math.max(5, y(8)), (float) c.count / c.total);
        }

        if (!a.recent.isEmpty()) {
            heading("RECIENTES", 299);
            for (int i = 0; i < a.recent.size(); i++) entry(a.recent.get(i), y(312) + i * y(46), y(46));
        }
    }

    private void category(Achievements.Category c) {
        float pad = pad(), left = pad + 34;
        text(pad, y(98), "‹", 30 * k, WHITE, false, 30, Paint.Align.LEFT);
        text(left, y(90), c.name, 18 * k, GOLD, true, w - left - pad, Paint.Align.LEFT);
        String sub = (c.total > 0 ? c.count + " de " + c.total : c.count + " logros") + " · " + c.points + " puntos";
        text(left, y(106), sub, 12 * k, WHITE, false, w - left - pad, Paint.Align.LEFT);
        if (c.total > 0) bar(pad, y(116), w - pad * 2, Math.max(5, y(8)), (float) c.count / c.total);
        for (int i = 0; i < c.done.size(); i++) entry(c.done.get(i), y(138) + i * y(48), y(48));
        int more = Math.max(0, c.count - c.done.size());
        text(w / 2, y(442), "Más recientes primero" + (more > 0 ? " · " + more + " más" : ""),
                12 * k, GOLD, false, w - 48, Paint.Align.CENTER);
    }

    /** Barra de progreso verde con un filo gris, como las de reputación. */
    private void bar(float x, float y, float width, float height, float fraction) {
        paint.setColor(LINE);
        canvas.drawRoundRect(new RectF(x - 1, y - 1, x + width + 1, y + height + 1), 3, 3, paint);
        paint.setColor(0xFF000000);
        canvas.drawRoundRect(new RectF(x, y, x + width, y + height), 2, 2, paint);
        paint.setColor(0xFF1B1A18);
        RectF in = new RectF(x + 1, y + 1, x + width - 1, y + height - 1);
        canvas.drawRect(in, paint);
        float fill = Math.max(in.height(), in.width() * Math.min(1, fraction));
        paint.setShader(new LinearGradient(0, in.top, 0, in.bottom, 0xFF3FA23F, 0xFF176017, Shader.TileMode.CLAMP));
        canvas.drawRect(new RectF(in.left, in.top, in.left + Math.min(fill, in.width()), in.bottom), paint);
        paint.setShader(null);
        paint.setColor(WHITE);
    }

    /** Un logro: icono en su ranura, nombre, cuándo se consiguió y puntos. */
    private void entry(Achievements.Entry e, float top, float rowH) {
        float pad = pad(), box = Math.min(rowH * .87f, 40 * u), iy = top + (rowH - box) / 2;
        icon(icons.get(-e.id), pad, iy, box, 0xFF2E86F0, e.id);

        float textX = pad + box + 8, reserve = e.points >= 0 ? 44 * k : 0, mid = top + rowH / 2;
        float max = w - textX - pad - reserve;
        text(textX, mid - 1.5f * k, e.name, 13 * k, WHITE, false, max, Paint.Align.LEFT);
        text(textX, mid + 13 * k, ago(e.time), 12 * k, GOLD, false, max, Paint.Align.LEFT);
        if (e.points >= 0) text(w - pad, mid + 4.5f * k, e.points + " pts", 13 * k, WHITE, false, reserve, Paint.Align.RIGHT);
    }

    /** Ficha del objeto en el sitio de la figura. La letra encoge hasta que cabe. */
    private void details(Hero.Item item, RectF box, float k) {
        int quality = qualityColor(item.quality);
        Path card = chamfered(box, 6);
        paint.setColor(0xF2070605);
        canvas.drawPath(card, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.2f);
        paint.setColor(0xFF000000 | quality);
        canvas.drawPath(card, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(WHITE);

        float in = 9, max = box.width() - in * 2, room = box.height() - in * 2;
        String name = item.name.isEmpty() ? "Sin datos todavía" : item.name;
        float size = 13.5f * k;
        List<String> title, body;
        List<Integer> colors = new ArrayList<>();
        while (true) {
            title = wrap(name, size * 1.15f, true, max);
            body = new ArrayList<>();
            colors.clear();
            for (int i = 0; i < item.lines.size(); i++) {
                String line = item.lines.get(i);
                for (String part : wrap(line.substring(1), size, false, max)) {
                    body.add(part);
                    colors.add(line.charAt(0) == '+' ? GREEN : i == 0 ? GOLD : WHITE);
                }
            }
            if (title.size() * size * 1.4f + body.size() * size * 1.32f <= room || size <= 9.5f) break;
            size -= .5f;
        }
        float y = box.top + in + size;
        for (String part : title) {
            text(box.left + in, y, part, size * 1.15f, quality, true, max, Paint.Align.LEFT);
            y += size * 1.4f;
        }
        for (int i = 0; i < body.size(); i++) {
            boolean last = i + 1 < body.size() && y + size * 1.32f > box.bottom - in * .6f;
            text(box.left + in, y, last ? "…" : body.get(i), size, colors.get(i), false, max, Paint.Align.LEFT);
            if (last) break;
            y += size * 1.32f;
        }
    }

    private List<String> wrap(String s, float size, boolean serif, float max) {
        font(serif);
        paint.setTextSize(size);
        List<String> out = new ArrayList<>();
        String line = "";
        for (String word : s.split(" ")) {
            String next = line.isEmpty() ? word : line + " " + word;
            if (!line.isEmpty() && paint.measureText(next) > max) {
                out.add(line);
                line = word;
            } else {
                line = next;
            }
        }
        out.add(line);
        return out;
    }

    /** Ranura en un punto dado en fracciones (0..1) del ancho y del alto, o "". */
    static String slotAt(float fx, float fy) {
        int row = (int) Math.floor((fy - TOP) / ROW);
        if (row < 0 || row > 7) return "";
        if (fx < SIDE) return LEFT[row];
        if (fx >= 1 - SIDE) return RIGHT[row];
        int weapon = (int) Math.floor((fx - .5f) / WSTEP + 1.5f);
        return row == 7 && weapon >= 0 && weapon <= 2 ? WEAPONS[weapon] : "";
    }

    /**
     * Qué hay bajo un toque (fx, fy en fracciones, 0..1) en la pantalla {@code view}:
     * "view:" + pantalla a la que ir, "slot:" + ranura tocada, o "" si nada.
     */
    static String hit(Hero hero, String view, float fx, float fy) {
        if (fy >= TABS_ZONE) {
            if (fx >= TAB_X && fx < TAB_X + TAB_W) return "view:";
            if (fx >= TAB_X + TAB_W + TAB_GAP && fx < TAB_X + TAB_W * 2 + TAB_GAP) return "view:ach";
            return "";
        }
        if (view.equals("")) {
            String slot = slotAt(fx, fy);
            return slot.isEmpty() ? "" : "slot:" + slot;
        }
        Achievements a = hero == null ? null : hero.achievements;
        if (view.equals("ach")) {
            int row = (int) Math.floor((fy - CAT_TOP) / CAT_ROW);
            if (a == null || row < 0 || row >= a.categories.size()) return "";
            Achievements.Category c = a.categories.get(row);
            return c.done.isEmpty() ? "" : "view:cat:" + c.id;
        }
        return fx < BACK_RIGHT && fy < BACK_BOTTOM && fy > .12f ? "view:ach" : "";
    }

    private void figure(RectF box) {
        float cx = box.centerX(), r = Math.max(box.width(), box.height()) * .62f;
        paint.setShader(new RadialGradient(cx, box.top + box.height() * .45f, r,
                0x593D3024, 0x003D3024, Shader.TileMode.CLAMP));
        canvas.drawRect(box.left - 8, box.top - 8, box.right + 8, box.bottom + 12, paint);
        paint.setShader(null);
        if (render == null) {
            text(cx, box.centerY(), "Sin imagen aún", 12, GOLD, false, box.width(), Paint.Align.CENTER);
            return;
        }
        float k = Math.min(box.width() / render.getWidth(), box.height() / render.getHeight());
        float rw = render.getWidth() * k, rh = render.getHeight() * k;
        canvas.drawBitmap(render, new Rect(0, 0, render.getWidth(), render.getHeight()),
                new RectF(cx - rw / 2, box.bottom - rh, cx + rw / 2, box.bottom), paint);
    }

    private void slot(String slot, float x, float y, float size) {
        Hero.Item item = hero.items.get(slot);
        boolean open = item != null && slot.equals(selected);
        icon(item == null ? null : icons.get(item.id), x, y, size, item == null ? 0 : qualityColor(item.quality), -1);
        if (item != null && icons.get(item.id) == null) tintInner(x, y, size, qualityColor(item.quality));
        if (open) {
            RectF in = inner(x, y, size);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2);
            paint.setColor(WHITE);
            canvas.drawRect(new RectF(in.left + 1, in.top + 1, in.right - 1, in.bottom - 1), paint);
            paint.setStyle(Paint.Style.FILL);
        }
    }

    /** Zona negra de la ranura, dentro del marco de piedra de la imagen. */
    private static RectF inner(float x, float y, float size) {
        return new RectF(x + size * .2f - .5f, y + size * .1746f - .5f, x + size * .8615f + .5f, y + size * .857f + .5f);
    }

    private void tintInner(float x, float y, float size, int color) {
        RectF in = inner(x, y, size);
        paint.setColor((0x55 << 24) | (color & 0xFFFFFF));
        canvas.drawRect(in, paint);
        paint.setColor(WHITE);
    }

    /**
     * Una ranura: fondo negro, icono recortado, línea del color de calidad y encima el marco con picos.
     * Cada ranura se pinta después de la anterior, así que sus esquinas se superponen.
     */
    private void icon(Bitmap bitmap, float x, float y, float size, int quality, int seed) {
        RectF in = inner(x, y, size);
        paint.setColor(0xFF050505);
        canvas.drawRect(in, paint);
        if (bitmap != null) {
            // Se recorta el marco que ya traen los iconos del juego.
            int m = bitmap.getWidth() / 14;
            canvas.drawBitmap(bitmap, new Rect(m, m, bitmap.getWidth() - m, bitmap.getHeight() - m), in, paint);
        } else if (seed >= 0) {
            paint.setColor(mix(0xFF2A2F3C, quality, (seed % 5) / 10f + .1f));
            canvas.drawRect(in, paint);
        }
        if (quality != 0) {
            // Borde de color macizo, dentro del hueco y sin trazos con antialias.
            float t = Math.max(1f, size * .02f);
            RectF o = new RectF(in.left + .5f, in.top + .5f, in.right - .5f, in.bottom - .5f);
            paint.setColor(0xFF000000 | quality);
            canvas.drawRect(o.left, o.top, o.right, o.top + t, paint);
            canvas.drawRect(o.left, o.bottom - t, o.right, o.bottom, paint);
            canvas.drawRect(o.left, o.top, o.left + t, o.bottom, paint);
            canvas.drawRect(o.right - t, o.top, o.right, o.bottom, paint);
        }
        paint.setColor(WHITE);
        canvas.drawBitmap(slotArt, new Rect(0, 0, slotArt.getWidth(), slotArt.getHeight()),
                new RectF(x, y, x + size, y + size), paint);
    }

    private void font(boolean serif) {
        paint.setTypeface(Typeface.create(serif ? "serif" : "sans-serif", serif ? Typeface.BOLD : Typeface.NORMAL));
    }

    /** Una línea: primero encoge un poco y, si aun así no cabe, corta con puntos. */
    private void text(float x, float y, String s, float size, int color, boolean serif, float max, Paint.Align align) {
        font(serif);
        paint.setTextAlign(align);
        paint.setColor(color);
        paint.setTextSize(size);
        float width = paint.measureText(s);
        if (width > max) paint.setTextSize(Math.max(size * .75f, Math.min(size, 11)));
        if (width > max && paint.measureText(s) < max) paint.setTextSize(size * max / width);
        if (paint.measureText(s) > max + .5f) {
            int n = s.length();
            while (n > 1 && paint.measureText(s.substring(0, n).trim() + "…") > max) n--;
            s = s.substring(0, n).trim() + "…";
        }
        canvas.drawText(s, x, y, paint);
        paint.setColor(Color.WHITE);
    }

    /** Nivel, raza y clase; si no cabe, se sacrifica la raza. */
    private String summary(float size, float max) {
        String full = "Nivel " + hero.level + " " + raceClass();
        font(false);
        paint.setTextSize(size * .85f);
        return paint.measureText(full) <= max ? full : "Nivel " + hero.level + " " + hero.className;
    }

    private String raceClass() { return (hero.race + " " + hero.className).trim(); }

    /** "hoy", "ayer", "hace 5 días" y, pasadas dos semanas, la fecha. */
    static String ago(long time) {
        long days = (System.currentTimeMillis() - time) / 86400000L;
        if (days <= 0) return "hoy";
        if (days == 1) return "ayer";
        if (days < 14) return "hace " + days + " días";
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(time);
        return c.get(Calendar.DAY_OF_MONTH) + " " + MONTHS[c.get(Calendar.MONTH)] + " " + c.get(Calendar.YEAR);
    }

    private static int number(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    static String describe(Hero h, String view) {
        String base = h.name + " " + h.surname + ", nivel " + h.level;
        if (view.startsWith("cat:") && h.achievements != null) {
            Achievements.Category c = h.achievements.category(number(view.substring(4)));
            if (c != null) return "Logros de " + c.name + " de " + base + ": " + c.count + " logros, " + c.points + " puntos";
        }
        if (view.equals("ach") && h.achievements != null) {
            return "Logros de " + base + ": " + h.achievements.count + " logros, " + h.achievements.points + " puntos";
        }
        return base + ", " + h.race + " " + h.className
                + (h.guild.isEmpty() ? "" : ", hermandad " + h.guild)
                + (h.itemLevel > 0 ? ", nivel de objeto " + h.itemLevel : "");
    }

    private static int mix(int a, int b, float t) {
        int r = Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * t);
        int g = Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * t);
        int bl = Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    private static int qualityColor(String type) {
        switch (type) {
            case "POOR": return 0xFF8A8A8A;
            case "UNCOMMON": return 0xFF1EDB2A;
            case "RARE": return 0xFF2E86F0;
            case "EPIC": return 0xFFB356F2;
            case "LEGENDARY": return 0xFFFF8000;
            case "ARTIFACT": return 0xFFE6CC80;
            case "HEIRLOOM": return 0xFF00CCFF;
            default: return 0xFFC9CCD3;
        }
    }
}
