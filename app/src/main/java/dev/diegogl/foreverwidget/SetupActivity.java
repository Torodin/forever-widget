package dev.diegogl.foreverwidget;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.RadioGroup;
import android.widget.TextView;

import java.io.IOException;

/**
 * Pantalla única. Abierta desde el menú prueba un personaje (hueco 0);
 * abierta al añadir o tocar un widget, configura ese widget.
 */
public final class SetupActivity extends Activity {
    private static final int PREVIEW = AppWidgetManager.INVALID_APPWIDGET_ID; // 0

    private Store store;
    private int widgetId;
    private boolean adding;
    private EditText name, surname, clientId, clientSecret;
    private RadioGroup region;
    private TextView status;
    private Button save;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.setup);
        store = new Store(this);
        widgetId = getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, PREVIEW);
        adding = AppWidgetManager.ACTION_APPWIDGET_CONFIGURE.equals(getIntent().getAction());
        // Si se sale sin guardar, Android descarta el widget a medio añadir.
        if (adding) setResult(RESULT_CANCELED, result());

        name = (EditText) findViewById(R.id.name);
        surname = (EditText) findViewById(R.id.surname);
        clientId = (EditText) findViewById(R.id.client_id);
        clientSecret = (EditText) findViewById(R.id.client_secret);
        region = (RadioGroup) findViewById(R.id.region);
        status = (TextView) findViewById(R.id.status);
        save = (Button) findViewById(R.id.save);

        String[] target = store.target(widgetId);
        if (target == null) target = store.target(PREVIEW);
        if (state == null) {
            region.check(target != null && "us".equals(target[2]) ? R.id.us : R.id.eu);
            clientId.setText(store.clientId());
            if (target != null) {
                name.setText(target[0]);
                surname.setText(target[1]);
            }
        }
        if (store.hasKeys()) clientSecret.setHint("Guardado. Escribe solo para cambiarlo");
        save.setText(widgetId == PREVIEW ? "Ver personaje" : "Guardar y actualizar");
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                submit();
            }
        });
        if (target != null) showPreview(target);
    }

    private Intent result() {
        return new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId);
    }

    private void submit() {
        final String[] target = {text(name), text(surname), region.getCheckedRadioButtonId() == R.id.us ? "us" : "eu"};
        final String id = text(clientId);
        final String secret = text(clientSecret).isEmpty() ? store.clientSecret() : text(clientSecret);
        if (target[0].isEmpty() || target[1].isEmpty()) {
            say("Escribe el nombre y el apellido del personaje.");
            return;
        }
        if (id.isEmpty() || secret.isEmpty()) {
            say("Faltan el Client ID o el Client Secret.");
            return;
        }
        save.setEnabled(false);
        say("Cargando a " + target[0] + "…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                String error = null;
                try {
                    store.sync(new BlizzardApi(id, secret, target[2]), target);
                } catch (BlizzardApi.ApiException e) {
                    error = e.getMessage();
                } catch (IOException e) {
                    error = "No he podido conectar con Blizzard. Revisa la conexión y prueba otra vez.";
                }
                final String problem = error;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        finished(target, id, secret, problem);
                    }
                });
            }
        }).start();
    }

    private void finished(String[] target, String id, String secret, String problem) {
        if (isDestroyed()) return;
        save.setEnabled(true);
        if (problem != null) {
            say(problem);
            return;
        }
        store.saveKeys(id, secret);
        store.assign(widgetId, target[0], target[1], target[2]);
        if (store.target(PREVIEW) == null) store.assign(PREVIEW, target[0], target[1], target[2]);
        if (widgetId != PREVIEW) {
            CharacterWidget.draw(this, AppWidgetManager.getInstance(this), widgetId);
        }
        if (adding) {
            setResult(RESULT_OK, result());
            finish();
            return;
        }
        showPreview(target);
        say(widgetId == PREVIEW
                ? "Listo. Para ponerlo en la pantalla de inicio: mantén pulsado un hueco libre, Widgets, Forever Widget."
                : "Widget actualizado.");
        ((View) findViewById(R.id.preview)).getParent().requestChildFocus(findViewById(R.id.preview), findViewById(R.id.preview));
    }

    private void showPreview(final String[] target) { showPreview(target, "", ""); }

    /** La vista previa responde igual que el widget: pestañas, categorías y objetos. */
    private void showPreview(final String[] target, final String view, final String selected) {
        final Hero hero = store.hero(target);
        if (hero == null) return;
        ImageView preview = (ImageView) findViewById(R.id.preview);
        float width = getResources().getDisplayMetrics().widthPixels / getResources().getDisplayMetrics().density - 40;
        preview.setImageBitmap(CharacterWidget.bitmap(this, store, target, hero, view, selected, width, width * 516 / 360));
        preview.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() != MotionEvent.ACTION_UP) return true;
                String hit = Card.hit(hero, view, e.getX() / v.getWidth(), e.getY() / v.getHeight());
                if (hit.startsWith("view:")) {
                    showPreview(target, hit.substring(5), selected);
                } else if (hit.startsWith("slot:")) {
                    String slot = hit.substring(5);
                    showPreview(target, view, slot.equals(selected) || !hero.items.containsKey(slot) ? "" : slot);
                } else if (!selected.isEmpty()) {
                    showPreview(target, view, "");
                }
                return true;
            }
        });
        preview.setVisibility(View.VISIBLE);
    }

    private void say(String message) {
        status.setText(message);
        status.setVisibility(View.VISIBLE);
    }

    private static String text(EditText field) { return field.getText().toString().trim(); }
}
