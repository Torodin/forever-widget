package dev.diegogl.foreverwidget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.view.View;
import android.widget.RemoteViews;

import java.util.Collections;

public final class CharacterWidget extends AppWidgetProvider {
    private static final String SELECT = "dev.diegogl.foreverwidget.SELECT";
    private static final String VIEW = "dev.diegogl.foreverwidget.VIEW";
    private static final int[] LEFT = {R.id.l0, R.id.l1, R.id.l2, R.id.l3, R.id.l4, R.id.l5, R.id.l6, R.id.l7};
    private static final int[] RIGHT = {R.id.r0, R.id.r1, R.id.r2, R.id.r3, R.id.r4, R.id.r5, R.id.r6, R.id.r7};
    private static final int[] WEAPONS = {R.id.w0, R.id.w1, R.id.w2};
    private static final int[] CATEGORIES = {R.id.c0, R.id.c1, R.id.c2, R.id.c3};

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (!SELECT.equals(action) && !VIEW.equals(action)) {
            super.onReceive(context, intent);
            return;
        }
        int id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0);
        Store store = new Store(context);
        if (store.target(id) == null) return;
        if (VIEW.equals(action)) {
            String view = intent.getStringExtra("view");
            store.setView(id, view == null ? "" : view);
        } else {
            // Tocar el objeto abierto lo cierra.
            String slot = intent.getStringExtra("slot");
            store.select(id, slot == null || slot.equals(store.selected(id)) ? "" : slot);
        }
        draw(context, AppWidgetManager.getInstance(context), id);
    }

    private static PendingIntent select(Context context, int id, String slot) {
        Intent intent = new Intent(context, CharacterWidget.class).setAction(SELECT)
                .setData(Uri.parse("widget:" + id + "/" + slot))
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id).putExtra("slot", slot)
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
        return PendingIntent.getBroadcast(context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent view(Context context, int id, String view) {
        Intent intent = new Intent(context, CharacterWidget.class).setAction(VIEW)
                .setData(Uri.parse("widget:" + id + "/view/" + view))
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id).putExtra("view", view)
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
        return PendingIntent.getBroadcast(context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static void bind(Context context, RemoteViews views, int id, Hero hero, int[] cells, String[] slots) {
        for (int i = 0; i < cells.length; i++) {
            Hero.Item item = hero.items.get(slots[i]);
            // Una ranura vacía solo cierra la ficha que hubiera abierta.
            views.setOnClickPendingIntent(cells[i], select(context, id, item == null ? "" : slots[i]));
            views.setContentDescription(cells[i], item == null ? "Ranura vacía" : item.name);
        }
    }

    /** Llega al añadirlo, al reiniciar el móvil y cada hora. */
    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        for (int id : ids) draw(context, manager, id);
        SyncJob.schedule(context);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager manager, int id, Bundle options) {
        draw(context, manager, id);
    }

    @Override
    public void onDeleted(Context context, int[] ids) {
        Store store = new Store(context);
        for (int id : ids) store.forget(id);
    }

    static int[] ids(Context context) {
        return AppWidgetManager.getInstance(context)
                .getAppWidgetIds(new ComponentName(context, CharacterWidget.class));
    }

    static void draw(Context context, AppWidgetManager manager, int id) {
        Bundle o = manager.getAppWidgetOptions(id);
        // En vertical, el tamaño real es ancho mínimo x alto máximo.
        float w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
        float h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
        if (w <= 0 || h <= 0) {
            w = 320;
            h = 450;
        }
        Store store = new Store(context);
        String[] target = store.target(id);
        Hero hero = target == null ? null : store.hero(target);
        String view = store.view(id);
        // Una categoría que ya no existe (datos nuevos) vuelve a la lista de logros.
        if (hero != null && view.startsWith("cat:") && (hero.achievements == null || !hasCategory(hero, view))) {
            view = "ach";
        }

        // Con dos bloques de alto solo hay equipo: sin logros ni pestañas.
        boolean compact = Card.isCompact(h);
        if (compact) view = "";
        RemoteViews views = new RemoteViews(context.getPackageName(),
                compact ? R.layout.widget_compact : R.layout.widget);
        views.setImageViewBitmap(R.id.card, bitmap(context, store, target, hero, view, store.selected(id), w, h));
        boolean on = hero != null;
        if (compact) {
            views.setViewVisibility(R.id.cells, on ? View.VISIBLE : View.GONE);
        } else {
            views.setViewVisibility(R.id.tabs, on ? View.VISIBLE : View.GONE);
            views.setViewVisibility(R.id.cells, on && view.isEmpty() ? View.VISIBLE : View.GONE);
            views.setViewVisibility(R.id.achCells, on && view.equals("ach") ? View.VISIBLE : View.GONE);
            views.setViewVisibility(R.id.backZone, on && view.startsWith("cat:") ? View.VISIBLE : View.GONE);
        }
        if (on) {
            views.setContentDescription(R.id.card, Card.describe(hero, view));
            if (!compact) {
                views.setOnClickPendingIntent(R.id.tab0, view(context, id, ""));
                views.setOnClickPendingIntent(R.id.tab1, view(context, id, "ach"));
                views.setContentDescription(R.id.tab0, "Equipo");
                views.setContentDescription(R.id.tab1, "Logros");
            }
            bind(context, views, id, hero, LEFT, Card.LEFT);
            bind(context, views, id, hero, RIGHT, Card.RIGHT);
            bind(context, views, id, hero, WEAPONS, Card.WEAPONS);
            for (int i = 0; !compact && i < CATEGORIES.length; i++) {
                Achievements.Category c = hero.achievements != null && i < hero.achievements.categories.size()
                        ? hero.achievements.categories.get(i) : null;
                // Sin lista de logros (datos del juego sin cargar), la fila no abre nada.
                boolean opens = c != null && !c.done.isEmpty();
                views.setOnClickPendingIntent(CATEGORIES[i], view(context, id, opens ? "cat:" + c.id : "ach"));
                views.setContentDescription(CATEGORIES[i], c == null ? "" : c.name);
            }
            if (!compact) {
                views.setOnClickPendingIntent(R.id.back, view(context, id, "ach"));
                views.setContentDescription(R.id.back, "Volver a logros");
            }
        }

        Intent open = new Intent(context, SetupActivity.class)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .setData(Uri.parse("widget:" + id))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        // Con una ficha abierta, tocar fuera la cierra; si no, abre la app.
        boolean closing = on && view.isEmpty() && hero.items.containsKey(store.selected(id));
        views.setOnClickPendingIntent(R.id.card, closing ? select(context, id, "")
                : PendingIntent.getActivity(context, id, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        manager.updateAppWidget(id, views);
    }

    private static boolean hasCategory(Hero hero, String view) {
        try {
            return hero.achievements.category(Integer.parseInt(view.substring(4))) != null;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    static Bitmap bitmap(Context context, Store store, String[] target, Hero hero,
                         String view, String selected, float w, float h) {
        DisplayMetrics m = context.getResources().getDisplayMetrics();
        // Android rechaza widgets con más píxeles que pantalla y media.
        float limit = (float) Math.sqrt((double) m.widthPixels * m.heightPixels / (w * h));
        float scale = Math.min(m.density, limit);
        String message = target == null ? "Toca para elegir personaje" : "Toca para cargar a " + target[0];
        return Card.draw(context, hero, hero == null ? null : store.render(target),
                hero == null ? Collections.<Integer, Bitmap>emptyMap() : store.icons(hero),
                view, selected, message, w, h, scale);
    }
}
