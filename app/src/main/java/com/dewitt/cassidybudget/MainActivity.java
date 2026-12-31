package com.dewitt.cassidybudget;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Wave 1 shared engine: form -> save -> re-edit -> export PDF/Word,
 * bilingual EN/ES, smart-template help offline, included free Gemini
 * AI help through Cassidy's capped proxy (no customer key/account),
 * optional advanced own-key path, Ask Cassidy paid funnel.
 * All document data stays on the phone. No ads. Minimal battery:
 * work happens only while the app is open.
 */
public class MainActivity extends Activity {

    private enum Screen { HOME, EDITOR, SETTINGS }
    private Screen screen = Screen.HOME;
    private OnBackInvokedCallback backCallback;
    private SharedPreferences prefs;
    private boolean es;
    private int currentDoc = -1;
    private final Map<String, EditText> inputs = new LinkedHashMap<>();
    private EditText nameInput;
    private TextView summaryView;
    private byte[] pendingBytes;
    private static final int REQ_EXPORT = 41;
    // Parent injects the verified Cloudflare Worker URL here before the
    // Chris test build is sent. Empty = included AI fails safely to
    // smart offline tips + Ask Cassidy; never guess a workers.dev URL.
    private static final String AI_PROXY_URL = "https://cassidy-ai-help.dewittinfl1.workers.dev";
    private static final String AI_STUDIO_KEYS_URL =
            "https://aistudio.google.com/apikey";

    private String t(String en, String esText) {
        return es ? esText : en;
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = getSharedPreferences("app", MODE_PRIVATE);
        es = prefs.getBoolean("es", false);
        // Predictive back (targetSdk 35): onBackPressed alone is not
        // dispatched on Android 15+, so register the system callback.
        // Both paths funnel into handleBack().
        if (Build.VERSION.SDK_INT >= 33) {
            backCallback = this::handleBack;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, backCallback);
        }
        showHome();
    }

    // ---------- back navigation ----------
    // Editor/settings -> home (editor auto-saves first so unsaved work
    // is preserved); AI dialogs dismiss back to the screen beneath;
    // home -> exit only.
    private void handleBack() {
        if (screen == Screen.EDITOR) {
            persistIfContent();
            showHome();
        } else if (screen == Screen.SETTINGS) {
            showHome();
        } else {
            finish();
        }
    }

    @Override
    public void onBackPressed() {
        handleBack();
    }

    private void persistIfContent() {
        boolean any = nameInput != null
                && !nameInput.getText().toString().trim().isEmpty();
        if (!any) {
            for (EditText e : inputs.values()) {
                if (!e.getText().toString().trim().isEmpty()) { any = true; break; }
            }
        }
        // Existing documents always persist (even if cleared on purpose);
        // a brand-new untouched form creates no empty document.
        if (any || currentDoc >= 0) persist();
    }

    // ---------- storage ----------
    private JSONArray docs() {
        try {
            return new JSONArray(prefs.getString("docs", "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    private void saveDocs(JSONArray d) {
        prefs.edit().putString("docs", d.toString()).apply();
    }

    // ---------- home ----------
    private LinearLayout root() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 20);
        col.setPadding(pad, pad, pad, pad);
        scroll.addView(col);
        setContentView(scroll);
        Ui.applyInsets(this);
        return col;
    }

    private void showHome() {
        screen = Screen.HOME;
        currentDoc = -1;
        inputs.clear();
        LinearLayout col = root();
        col.addView(Ui.title(this, es ? AppConfig.TITLE_ES : AppConfig.TITLE_EN));
        col.addView(Ui.body(this, es ? AppConfig.TAGLINE_ES : AppConfig.TAGLINE_EN));

        Button lang = Ui.secondary(this, es ? "English" : "Español");
        lang.setOnClickListener(v -> {
            es = !es;
            prefs.edit().putBoolean("es", es).apply();
            showHome();
        });
        col.addView(lang, Ui.matchWrap(this, 14));

        Button fresh = Ui.primary(this, t("+ New document", "+ Nuevo documento"));
        fresh.setOnClickListener(v -> openEditor(-1));
        col.addView(fresh, Ui.matchWrap(this, 10));

        JSONArray d = docs();
        if (d.length() > 0) {
            col.addView(Ui.heading(this, t("Your documents", "Tus documentos")));
            for (int i = 0; i < d.length(); i++) {
                final int idx = i;
                String name = d.optJSONObject(i) == null ? "?"
                        : d.optJSONObject(i).optString("name", "?");
                LinearLayout row = Ui.row(this, name,
                        t("Tap to open, edit, redo, export",
                                "Toca para abrir, editar y exportar"));
                row.setOnClickListener(v -> openEditor(idx));
                row.setOnLongClickListener(v -> {
                    confirmDelete(idx);
                    return true;
                });
                col.addView(row, Ui.matchWrap(this, 8));
            }
            col.addView(Ui.body(this, t("Long-press a document to delete it.",
                    "Mantén presionado un documento para borrarlo.")));
        }

        col.addView(Ui.heading(this, t("Smart help (offline)", "Ayuda inteligente (sin internet)")));
        for (String tip : (es ? AppConfig.TIPS_ES : AppConfig.TIPS_EN)) {
            col.addView(Ui.body(this, "• " + tip));
        }

        col.addView(Ui.heading(this, t("AI help included — no key or account needed",
                "Ayuda con IA incluida — sin clave ni cuenta")));
        col.addView(Ui.body(this, t(
                "Just tap AI help and type your question. Typing, editing, saving and exporting work fully offline. Internet is used only when you tap AI help, and only the help text you type in that box leaves your phone — never your budget numbers. Included AI help is free with daily limits; if the free limit is used up, smart offline tips still work. Advanced users may optionally use their own Gemini key in Advanced settings.",
                "Solo toca Ayuda con IA y escribe tu pregunta. Escribir, editar, guardar y exportar funciona sin internet. Internet se usa solo cuando tocas Ayuda con IA, y solo sale de tu teléfono el texto que escribes en esa caja, nunca tus números. La ayuda con IA incluida es gratis con límites diarios; si se acaba el límite gratis, los consejos inteligentes sin internet siguen funcionando. Usuarios avanzados pueden usar opcionalmente su propia clave de Gemini en Ajustes avanzados.")));
        Button aiHome = Ui.primary(this, t("AI help (included)",
                "Ayuda con IA (incluida)"));
        aiHome.setOnClickListener(v -> aiHelp(false));
        col.addView(aiHome, Ui.matchWrap(this, 8));
        Button advanced = Ui.secondary(this, prefs.contains("byok")
                ? t("Advanced settings: my Gemini key (saved)",
                        "Ajustes avanzados: mi clave de Gemini (guardada)")
                : t("Advanced settings: use my own Gemini key (optional)",
                        "Ajustes avanzados: usar mi propia clave de Gemini (opcional)"));
        advanced.setOnClickListener(v -> showAdvancedSettings());
        col.addView(advanced, Ui.matchWrap(this, 8));

        col.addView(Ui.heading(this, t("Want Cassidy to do it for you?",
                "¿Quieres que Cassidy lo haga por ti?")));
        col.addView(Ui.body(this, (es ? AppConfig.SERVICE_ES : AppConfig.SERVICE_EN)));
        Button ask = Ui.primary(this, t("Ask Cassidy", "Preguntar a Cassidy"));
        ask.setOnClickListener(v -> askCassidy(""));
        col.addView(ask, Ui.matchWrap(this, 8));

        col.addView(Ui.heading(this, t("Good to know", "Bueno saber")));
        col.addView(Ui.body(this, t(
                "No ads. Very minimal battery drain — this app only works while you have it open. Your documents stay on your phone; nothing is uploaded unless you use the optional AI button or email Cassidy yourself.",
                "Sin anuncios. Consumo de batería muy mínimo: la app solo trabaja mientras la tienes abierta. Tus documentos se quedan en tu teléfono; nada se sube a menos que uses el botón opcional de IA o le escribas a Cassidy.")));
        col.addView(Ui.body(this, es ? AppConfig.DISCLAIMER_ES : AppConfig.DISCLAIMER_EN));
    }

    private void confirmDelete(int idx) {
        new AlertDialog.Builder(this)
                .setTitle(t("Delete document?", "¿Borrar documento?"))
                .setPositiveButton(t("Delete", "Borrar"), (d, w) -> {
                    JSONArray all = docs();
                    JSONArray kept = new JSONArray();
                    for (int i = 0; i < all.length(); i++) {
                        if (i != idx) kept.put(all.opt(i));
                    }
                    saveDocs(kept);
                    showHome();
                })
                .setNegativeButton(t("Cancel", "Cancelar"), null)
                .show();
    }

    private void showAdvancedSettings() {
        screen = Screen.SETTINGS;
        LinearLayout col = root();
        Button back = Ui.secondary(this, t("← Back", "← Atrás"));
        back.setOnClickListener(v -> handleBack());
        col.addView(back, Ui.matchWrap(this, 0));
        col.addView(Ui.title(this, t("Advanced settings",
                "Ajustes avanzados")));
        col.addView(Ui.heading(this, t("Use my own Gemini key (optional)",
                "Usar mi propia clave de Gemini (opcional)")));
        col.addView(Ui.body(this, t(
                "Most people do not need this. Included AI help already works with no key and no account. Use this only if you already have, or want, your own free Gemini key.\n\n"
                        + "How to find and add your key:\n"
                        + "1. Tap “Open Google AI Studio” below and sign in with your Google account.\n"
                        + "2. If Google already made a key for you, find it on the API keys page. If not, tap “Create API key” and follow Google's steps.\n"
                        + "3. Tap Copy next to your key. Treat the key like a password — never share it with anyone, not even Cassidy.\n"
                        + "4. Come back to this app, paste the key in the box below, and tap Save key.\n"
                        + "5. Tap Test key. A new key can take about a minute to start working.\n"
                        + "6. To stop using it, tap Remove key. You can remove it anytime.\n\n"
                        + "Your key stays only on this phone. It is sent only to Google when you choose AI help with your own key. Do not turn on Google billing unless you understand it; Google sets the free limits. Never type passwords, account numbers, or ID numbers into AI help.",
                "La mayoría de las personas no necesita esto. La ayuda con IA incluida ya funciona sin clave y sin cuenta. Usa esto solo si ya tienes, o quieres, tu propia clave gratuita de Gemini.\n\n"
                        + "Cómo encontrar y agregar tu clave:\n"
                        + "1. Toca “Abrir Google AI Studio” abajo e inicia sesión con tu cuenta de Google.\n"
                        + "2. Si Google ya creó una clave para ti, búscala en la página de claves API. Si no, toca “Create API key” y sigue los pasos de Google.\n"
                        + "3. Toca Copiar junto a tu clave. Trata la clave como una contraseña: nunca la compartas con nadie, ni siquiera con Cassidy.\n"
                        + "4. Vuelve a esta app, pega la clave en la caja de abajo y toca Guardar clave.\n"
                        + "5. Toca Probar clave. Una clave nueva puede tardar alrededor de un minuto en empezar a funcionar.\n"
                        + "6. Para dejar de usarla, toca Quitar clave. Puedes quitarla cuando quieras.\n\n"
                        + "Tu clave se queda solo en este teléfono. Se envía solo a Google cuando eliges ayuda con IA usando tu propia clave. No actives la facturación de Google a menos que la entiendas; Google pone los límites gratis. Nunca escribas contraseñas, números de cuenta ni números de identificación en la ayuda con IA.")));
        Button openStudio = Ui.secondary(this, t("Open Google AI Studio",
                "Abrir Google AI Studio"));
        openStudio.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse(AI_STUDIO_KEYS_URL)));
            } catch (Exception e) {
                Ui.toast(this, AI_STUDIO_KEYS_URL);
            }
        });
        col.addView(openStudio, Ui.matchWrap(this, 12));

        col.addView(Ui.body(this, prefs.contains("byok")
                ? t("A key is saved on this phone. Paste a new key only if you want to replace it.",
                        "Hay una clave guardada en este teléfono. Pega una clave nueva solo si quieres reemplazarla.")
                : t("No key is saved yet.", "Todavía no hay una clave guardada.")));
        EditText input = new EditText(this);
        input.setHint(t("Paste your Gemini key here",
                "Pega tu clave de Gemini aquí"));
        input.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        input.setTextColor(Ui.TEXT);
        input.setHintTextColor(Ui.MUTED);
        col.addView(input, Ui.matchWrap(this, 8));

        Button saveKey = Ui.primary(this, t("Save key", "Guardar clave"));
        saveKey.setOnClickListener(v -> {
            String k = input.getText().toString().trim();
            if (k.isEmpty()) {
                Ui.toast(this, t("Paste your key first, then tap Save key",
                        "Primero pega tu clave y luego toca Guardar clave"));
                return;
            }
            prefs.edit().putString("byok", k).apply();
            input.setText("");
            Ui.toast(this, t("Key saved only on this phone",
                    "Clave guardada solo en este teléfono"));
            showAdvancedSettings();
        });
        col.addView(saveKey, Ui.matchWrap(this, 10));

        Button testKey = Ui.secondary(this, t("Test key", "Probar clave"));
        testKey.setOnClickListener(v -> {
            String entered = input.getText().toString().trim();
            String k = entered.isEmpty()
                    ? prefs.getString("byok", "") : entered;
            if (k.isEmpty()) {
                Ui.toast(this, t("Paste or save your key first",
                        "Primero pega o guarda tu clave"));
                return;
            }
            testOwnKey(k);
        });
        col.addView(testKey, Ui.matchWrap(this, 8));

        Button ownAi = Ui.secondary(this, t("AI help with my own key",
                "Ayuda con IA usando mi propia clave"));
        ownAi.setOnClickListener(v -> aiHelp(true));
        col.addView(ownAi, Ui.matchWrap(this, 8));

        if (prefs.contains("byok")) {
            Button removeKey = Ui.secondary(this,
                    t("Remove key", "Quitar clave"));
            removeKey.setOnClickListener(v -> {
                prefs.edit().remove("byok").apply();
                Ui.toast(this, t("Key removed from this phone",
                        "Clave quitada de este teléfono"));
                showAdvancedSettings();
            });
            col.addView(removeKey, Ui.matchWrap(this, 8));
        }
    }

    private void askCassidy(String extra) {
        Intent mail = new Intent(Intent.ACTION_SENDTO,
                Uri.parse("mailto:dewitt3089@hotmail.com"));
        mail.putExtra(Intent.EXTRA_SUBJECT,
                (es ? AppConfig.TITLE_ES : AppConfig.TITLE_EN) + " — "
                        + t("Ask Cassidy", "Preguntar a Cassidy"));
        mail.putExtra(Intent.EXTRA_TEXT, extra);
        try {
            startActivity(mail);
        } catch (Exception e) {
            Ui.toast(this, "dewitt3089@hotmail.com");
        }
    }

    // ---------- editor ----------
    private void openEditor(int idx) {
        screen = Screen.EDITOR;
        currentDoc = idx;
        inputs.clear();
        JSONObject doc = idx >= 0 ? docs().optJSONObject(idx) : null;
        JSONObject values = doc == null ? new JSONObject()
                : doc.optJSONObject("values");
        if (values == null) values = new JSONObject();

        LinearLayout col = root();
        Button back = Ui.secondary(this, t("← Back", "← Atrás"));
        back.setOnClickListener(v -> handleBack());
        col.addView(back, Ui.matchWrap(this, 0));
        col.addView(Ui.title(this, es ? AppConfig.TITLE_ES : AppConfig.TITLE_EN));

        nameInput = field(col, t("Document name", "Nombre del documento"),
                doc == null ? "" : doc.optString("name", ""), false, false);

        String lastSection = "";
        for (String[] f : AppConfig.FIELDS) {
            String section = es ? f[5] : f[4];
            if (!section.equals(lastSection)) {
                col.addView(Ui.heading(this, section));
                lastSection = section;
            }
            boolean number = f[3].equals("number");
            boolean multi = f[3].equals("multi");
            EditText e = field(col, es ? f[2] : f[1],
                    values.optString(f[0], ""), number, multi);
            inputs.put(f[0], e);
            e.addTextChangedListener(new android.text.TextWatcher() {
                public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
                public void onTextChanged(CharSequence s, int a, int b, int c) { }
                public void afterTextChanged(android.text.Editable s) {
                    refreshSummary();
                }
            });
        }

        col.addView(Ui.heading(this, t("Summary", "Resumen")));
        summaryView = Ui.body(this, "");
        col.addView(summaryView);
        refreshSummary();

        if (AppConfig.MODE.equals("review")) {
            Button drafts = Ui.primary(this,
                    t("Generate reply drafts", "Generar borradores de respuesta"));
            drafts.setOnClickListener(v -> showDrafts());
            col.addView(drafts, Ui.matchWrap(this, 12));
        }

        Button save = Ui.primary(this, t("Save", "Guardar"));
        save.setOnClickListener(v -> {
            persist();
            Ui.toast(this, t("Saved on this phone", "Guardado en este teléfono"));
        });
        col.addView(save, Ui.matchWrap(this, 12));

        Button pdf = Ui.secondary(this, t("Export PDF", "Exportar PDF"));
        pdf.setOnClickListener(v -> exportDoc(true, false));
        col.addView(pdf, Ui.matchWrap(this, 8));
        Button word = Ui.secondary(this, t("Export Word (.docx)", "Exportar Word (.docx)"));
        word.setOnClickListener(v -> exportDoc(false, false));
        col.addView(word, Ui.matchWrap(this, 8));
        Button share = Ui.secondary(this, t("Share PDF", "Compartir PDF"));
        share.setOnClickListener(v -> exportDoc(true, true));
        col.addView(share, Ui.matchWrap(this, 8));

        Button ai = Ui.secondary(this, t("AI help (included)",
                "Ayuda con IA (incluida)"));
        ai.setOnClickListener(v -> aiHelp(false));
        col.addView(ai, Ui.matchWrap(this, 14));

        Button ask = Ui.primary(this, t("Ask Cassidy to do it for me",
                "Pedir a Cassidy que lo haga por mí"));
        ask.setOnClickListener(v -> askCassidy(documentText()));
        col.addView(ask, Ui.matchWrap(this, 8));
        col.addView(Ui.body(this, es ? AppConfig.DISCLAIMER_ES : AppConfig.DISCLAIMER_EN));
    }

    private EditText field(LinearLayout col, String label, String value,
                           boolean number, boolean multi) {
        TextView lab = Ui.body(this, label);
        lab.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 2));
        col.addView(lab);
        EditText e = new EditText(this);
        e.setText(value);
        e.setTextColor(Ui.TEXT);
        e.setHintTextColor(Ui.MUTED);
        if (number) {
            e.setInputType(InputType.TYPE_CLASS_NUMBER
                    | InputType.TYPE_NUMBER_FLAG_DECIMAL
                    | InputType.TYPE_NUMBER_FLAG_SIGNED);
        } else if (multi) {
            e.setInputType(InputType.TYPE_CLASS_TEXT
                    | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
            e.setMinLines(3);
            e.setGravity(android.view.Gravity.TOP);
        }
        col.addView(e, Ui.matchWrap(this, 0));
        return e;
    }

    private double num(String key) {
        EditText e = inputs.get(key);
        if (e == null) return 0;
        try {
            return Double.parseDouble(e.getText().toString().trim()
                    .replace("$", "").replace(",", ""));
        } catch (Exception ex) {
            return 0;
        }
    }

    private String val(String key) {
        EditText e = inputs.get(key);
        return e == null ? "" : e.getText().toString().trim();
    }

    private String money(double v) {
        return String.format(Locale.US, "$%,.2f", v);
    }

    private List<String> summaryLines() {
        List<String> out = new ArrayList<>();
        double inc = 0, exp = 0, debt = 0, mins = 0, amt = 0, spent = 0;
        boolean hasInc = false, hasExp = false, hasDebt = false,
                hasAmt = false, hasSpent = false;
        for (String k : inputs.keySet()) {
            if (k.startsWith("inc_")) { inc += num(k); hasInc = true; }
            else if (k.startsWith("exp_")) { exp += num(k); hasExp = true; }
            else if (k.startsWith("debtbal_")) { debt += num(k); hasDebt = true; }
            else if (k.startsWith("debtmin_")) { mins += num(k); }
            else if (k.startsWith("amt_")) { amt += num(k); hasAmt = true; }
            else if (k.startsWith("spent_")) { spent += num(k); hasSpent = true; }
        }
        if (hasInc || hasExp) {
            out.add(t("Income: ", "Ingresos: ") + money(inc));
            out.add(t("Expenses: ", "Gastos: ") + money(exp));
            out.add(t("Left over: ", "Sobrante: ") + money(inc - exp)
                    + (inc - exp < 0
                    ? t("  ⚠ spending is over income", "  ⚠ gastas más de lo que entra")
                    : ""));
            if (inc > 0) {
                out.add(t("50/30/20 guide — needs ", "Guía 50/30/20 — necesidades ")
                        + money(inc * 0.5) + t(", wants ", ", gustos ")
                        + money(inc * 0.3) + t(", savings/debt ", ", ahorro/deuda ")
                        + money(inc * 0.2));
            }
        }
        if (hasDebt) {
            out.add(t("Total debt: ", "Deuda total: ") + money(debt));
            out.add(t("Total minimums: ", "Mínimos totales: ") + money(mins)
                    + t("/month", "/mes"));
            double extra = num("extra");
            if (mins + extra > 0 && debt > 0) {
                int months = (int) Math.ceil(debt / (mins + extra));
                out.add(t("Rough payoff time at ", "Tiempo aproximado de pago con ")
                        + money(mins + extra) + t("/month: about ", "/mes: unos ")
                        + months + t(" months (before interest)",
                        " meses (antes de intereses)"));
            }
            // smallest-first (snowball) order
            List<String[]> debts = new ArrayList<>();
            for (int i = 1; i <= 6; i++) {
                double b = num("debtbal_" + i);
                if (b > 0) {
                    String n = val("debtname_" + i);
                    debts.add(new String[]{n.isEmpty() ? ("#" + i) : n,
                            String.valueOf(b)});
                }
            }
            debts.sort((a, b) -> Double.compare(
                    Double.parseDouble(a[1]), Double.parseDouble(b[1])));
            if (!debts.isEmpty()) {
                StringBuilder order = new StringBuilder(
                        t("Snowball order (smallest first): ",
                                "Orden bola de nieve (menor primero): "));
                for (int i = 0; i < debts.size(); i++) {
                    if (i > 0) order.append(" → ");
                    order.append(debts.get(i)[0])
                            .append(" (").append(money(Double.parseDouble(debts.get(i)[1])))
                            .append(")");
                }
                out.add(order.toString());
            }
        }
        if (hasAmt) {
            double taxRate = num("taxrate");
            double tax = amt * taxRate / 100.0;
            double paid = num("paid");
            out.add(t("Subtotal: ", "Subtotal: ") + money(amt));
            if (taxRate > 0) {
                out.add(t("Tax (", "Impuesto (") + taxRate + "%): " + money(tax));
            }
            out.add(t("Total: ", "Total: ") + money(amt + tax));
            if (paid > 0) {
                out.add(t("Paid: ", "Pagado: ") + money(paid));
                out.add(t("Balance due: ", "Saldo pendiente: ")
                        + money(amt + tax - paid));
            }
        }
        if (hasSpent) {
            double budget = num("budget_total");
            out.add(t("Spent so far: ", "Gastado hasta ahora: ") + money(spent));
            if (budget > 0) {
                out.add(t("Budget: ", "Presupuesto: ") + money(budget)
                        + t("  •  Remaining: ", "  •  Restante: ")
                        + money(budget - spent));
            }
        }
        if (out.isEmpty()) {
            out.add(t("Fill in the form — totals and guidance appear here.",
                    "Completa el formulario: aquí aparecen totales y guía."));
        }
        return out;
    }

    private void refreshSummary() {
        if (summaryView == null) return;
        StringBuilder b = new StringBuilder();
        for (String line : summaryLines()) b.append(line).append("\n");
        summaryView.setText(b.toString().trim());
    }

    private void persist() {
        try {
            JSONArray all = docs();
            JSONObject doc = new JSONObject();
            String name = nameInput.getText().toString().trim();
            if (name.isEmpty()) {
                name = (es ? AppConfig.TITLE_ES : AppConfig.TITLE_EN)
                        + " " + (all.length() + 1);
                nameInput.setText(name);
            }
            doc.put("name", name);
            JSONObject values = new JSONObject();
            for (Map.Entry<String, EditText> e : inputs.entrySet()) {
                values.put(e.getKey(), e.getValue().getText().toString());
            }
            doc.put("values", values);
            if (currentDoc >= 0 && currentDoc < all.length()) {
                all.put(currentDoc, doc);
            } else {
                all.put(doc);
                currentDoc = all.length() - 1;
            }
            saveDocs(all);
        } catch (Exception ignored) {
        }
    }

    private String documentTitle() {
        String name = nameInput == null ? ""
                : nameInput.getText().toString().trim();
        return name.isEmpty()
                ? (es ? AppConfig.TITLE_ES : AppConfig.TITLE_EN) : name;
    }

    private List<String> documentLines() {
        List<String> lines = new ArrayList<>();
        String lastSection = "";
        for (String[] f : AppConfig.FIELDS) {
            String v = val(f[0]);
            if (v.isEmpty()) continue;
            String section = es ? f[5] : f[4];
            if (!section.equals(lastSection)) {
                lines.add("## " + section);
                lastSection = section;
            }
            lines.add((es ? f[2] : f[1]) + ": " + v);
        }
        lines.add("");
        lines.add("## " + t("Summary", "Resumen"));
        lines.addAll(summaryLines());
        lines.add("");
        lines.add(es ? AppConfig.DISCLAIMER_ES : AppConfig.DISCLAIMER_EN);
        return lines;
    }

    private String documentText() {
        StringBuilder b = new StringBuilder(documentTitle()).append("\n\n");
        for (String l : documentLines()) b.append(l).append("\n");
        return b.toString();
    }

    private void exportDoc(boolean pdf, boolean share) {
        persist();
        try {
            byte[] data = pdf
                    ? Exporter.pdf(documentTitle(), documentLines())
                    : Exporter.docx(documentTitle(), documentLines());
            String fileName = documentTitle().replaceAll("[^A-Za-z0-9 _-]", "")
                    .trim().replace(' ', '_');
            if (fileName.isEmpty()) fileName = "document";
            fileName += pdf ? ".pdf" : ".docx";
            if (share) {
                File dir = new File(getCacheDir(), "shared");
                if (!dir.exists()) dir.mkdirs();
                File f = new File(dir, fileName);
                try (FileOutputStream out = new FileOutputStream(f)) {
                    out.write(data);
                }
                Intent send = new Intent(Intent.ACTION_SEND);
                send.setType(pdf ? "application/pdf"
                        : "application/vnd.openxmlformats-officedocument.wordprocessingml.document");
                send.putExtra(Intent.EXTRA_STREAM, ShareProvider.uriFor(f));
                send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(Intent.createChooser(send,
                        t("Share", "Compartir")));
            } else {
                pendingBytes = data;
                Intent create = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                create.addCategory(Intent.CATEGORY_OPENABLE);
                create.setType(pdf ? "application/pdf"
                        : "application/vnd.openxmlformats-officedocument.wordprocessingml.document");
                create.putExtra(Intent.EXTRA_TITLE, fileName);
                startActivityForResult(create, REQ_EXPORT);
            }
        } catch (Exception e) {
            Ui.toast(this, t("Export failed: ", "Error al exportar: ") + e.getMessage());
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == REQ_EXPORT && result == RESULT_OK && data != null
                && data.getData() != null && pendingBytes != null) {
            try (OutputStream out = getContentResolver()
                    .openOutputStream(data.getData())) {
                if (out != null) Exporter.write(out, pendingBytes);
                Ui.toast(this, t("Exported — editable redo anytime in this app",
                        "Exportado — puedes rehacerlo cuando quieras en la app"));
            } catch (Exception e) {
                Ui.toast(this, t("Save failed: ", "Error al guardar: ")
                        + e.getMessage());
            }
            pendingBytes = null;
        }
    }

    // ---------- review reply drafts (smart templates) ----------
    private void showDrafts() {
        String biz = val("biz");
        if (biz.isEmpty()) biz = t("our business", "nuestro negocio");
        double stars = num("stars");
        String[] drafts;
        if (es) {
            if (stars >= 4) {
                drafts = new String[]{
                        "¡Muchas gracias por tu reseña! En " + biz + " nos alegra saber que tu experiencia fue excelente. Esperamos verte pronto.",
                        "Gracias por tomarte el tiempo de compartir esto. Tu apoyo significa mucho para todo el equipo de " + biz + ".",
                        "¡Qué alegría leer esto! Gracias por elegir " + biz + ". Si necesitas algo más, aquí estamos."};
            } else if (stars == 3) {
                drafts = new String[]{
                        "Gracias por tu honestidad. En " + biz + " queremos hacerlo mejor; cuéntanos qué podemos mejorar en tu próxima visita.",
                        "Apreciamos tu reseña. Tomamos nota de tus comentarios y ya estamos trabajando en mejorar.",
                        "Gracias por visitarnos. Tu opinión nos ayuda a crecer; esperamos darte una mejor experiencia la próxima vez."};
            } else {
                drafts = new String[]{
                        "Lamentamos mucho tu experiencia. Esto no es el nivel que buscamos en " + biz + ". Por favor contáctanos directamente para hacerlo bien.",
                        "Gracias por decirnos esto, y perdón por la mala experiencia. Queremos resolverlo: escríbenos y lo atendemos de inmediato.",
                        "Sentimos no haber cumplido tus expectativas. Tu comentario ya está con nuestro equipo y nos gustaría una oportunidad de corregirlo."};
            }
        } else {
            if (stars >= 4) {
                drafts = new String[]{
                        "Thank you so much for the kind review! Everyone at " + biz + " is glad you had a great experience. We hope to see you again soon.",
                        "Thanks for taking the time to share this — your support means a lot to the whole team at " + biz + ".",
                        "This made our day! Thank you for choosing " + biz + ". If you need anything else, we are here."};
            } else if (stars == 3) {
                drafts = new String[]{
                        "Thank you for the honest feedback. At " + biz + " we want to do better — please tell us what we can improve on your next visit.",
                        "We appreciate your review. We have noted your comments and are already working on improving.",
                        "Thanks for visiting us. Your feedback helps us grow, and we hope to give you a better experience next time."};
            } else {
                drafts = new String[]{
                        "We are very sorry about your experience. This is not the standard we aim for at " + biz + ". Please contact us directly so we can make it right.",
                        "Thank you for telling us, and we apologize for the poor experience. We want to fix this — please reach out and we will take care of it right away.",
                        "We are sorry we fell short of your expectations. Your feedback is with our team, and we would value a chance to make it right."};
            }
        }
        StringBuilder msg = new StringBuilder();
        for (int i = 0; i < drafts.length; i++) {
            msg.append(i + 1).append(". ").append(drafts[i]).append("\n\n");
        }
        final String all = msg.toString().trim();
        new AlertDialog.Builder(this)
                .setTitle(t("Reply drafts", "Borradores de respuesta"))
                .setMessage(all)
                .setPositiveButton(t("Copy", "Copiar"), (d, w) -> {
                    android.content.ClipboardManager cm =
                            (android.content.ClipboardManager)
                                    getSystemService(CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(android.content.ClipData
                            .newPlainText("reply", all));
                    Ui.toast(this, t("Copied", "Copiado"));
                })
                .setNegativeButton(t("Close", "Cerrar"), null)
                .show();
    }

    // ---------- AI help: included proxy first, own key optional ----------
    private String installId() {
        String id = prefs.getString("install_id", "");
        if (id.length() < 8) {
            id = UUID.randomUUID().toString();
            prefs.edit().putString("install_id", id).apply();
        }
        return id;
    }

    private void aiHelp(boolean ownKey) {
        if (ownKey && prefs.getString("byok", "").isEmpty()) {
            Ui.toast(this, t("Save your own key in Advanced settings first",
                    "Primero guarda tu propia clave en Ajustes avanzados"));
            showAdvancedSettings();
            return;
        }
        if (!prefs.getBoolean("ai_consent", false)) {
            new AlertDialog.Builder(this)
                    .setTitle(t("Before AI help", "Antes de la ayuda con IA"))
                    .setMessage(t(
                            "Internet is used only for AI help. Only the text you type in the AI box is sent — never your budget numbers or documents. Free AI: Google may use sent text to improve its products. Don't type passwords, account numbers, or ID numbers.",
                            "Internet se usa solo para la ayuda con IA. Solo se envía el texto que escribes en la caja de IA, nunca tus números ni documentos. IA gratis: Google puede usar el texto enviado para mejorar sus productos. No escribas contraseñas, números de cuenta ni números de identificación."))
                    .setPositiveButton(t("I understand", "Entiendo"), (d, w) -> {
                        prefs.edit().putBoolean("ai_consent", true).apply();
                        aiHelp(ownKey);
                    })
                    .setNegativeButton(t("Cancel", "Cancelar"), null)
                    .show();
            return;
        }
        EditText question = new EditText(this);
        question.setHint(t("Type your question here (500 characters max)",
                "Escribe tu pregunta aquí (máximo 500 caracteres)"));
        question.setMinLines(3);
        question.setTextColor(Ui.TEXT);
        question.setHintTextColor(Ui.MUTED);
        new AlertDialog.Builder(this)
                .setTitle(ownKey
                        ? t("AI help with my own key",
                                "Ayuda con IA usando mi propia clave")
                        : t("AI help (included)", "Ayuda con IA (incluida)"))
                .setMessage(t("Internet connects only now, and only the text you type in this box is sent — your budget numbers stay on your phone.",
                        "Internet se conecta solo ahora, y solo se envía el texto que escribes en esta caja; tus números se quedan en tu teléfono."))
                .setView(question)
                .setPositiveButton(t("Ask AI", "Preguntar a la IA"), (d, w) -> {
                    String typed = question.getText().toString().trim();
                    if (typed.isEmpty()) return;
                    if (typed.length() > 500) {
                        showAiFallback(t(
                                "Please shorten your question to 500 characters or less, then try again.",
                                "Acorta tu pregunta a 500 caracteres o menos y vuelve a intentarlo."));
                        return;
                    }
                    if (ownKey) sendAiOwnKey(prefs.getString("byok", ""), typed);
                    else sendAiIncluded(typed);
                })
                .setNegativeButton(t("Cancel", "Cancelar"), null)
                .show();
    }

    private void showAiAnswer(String shown) {
        runOnUiThread(() -> new AlertDialog.Builder(this)
                .setTitle(t("AI help", "Ayuda con IA"))
                .setMessage(shown)
                .setPositiveButton(t("Close", "Cerrar"), null)
                .show());
    }

    private void showAiFallback(String reason) {
        StringBuilder msg = new StringBuilder(reason).append("\n\n")
                .append(t("Smart offline tips:\n", "Consejos inteligentes sin internet:\n"));
        for (String tip : (es ? AppConfig.TIPS_ES : AppConfig.TIPS_EN)) {
            msg.append("• ").append(tip).append("\n");
        }
        final String shown = msg.toString().trim();
        runOnUiThread(() -> new AlertDialog.Builder(this)
                .setTitle(t("AI help", "Ayuda con IA"))
                .setMessage(shown)
                .setPositiveButton(t("Ask Cassidy", "Preguntar a Cassidy"),
                        (d, w) -> askCassidy(""))
                .setNegativeButton(t("Close", "Cerrar"), null)
                .show());
    }

    private String postJson(String endpoint, JSONObject body,
                            String ownKey) throws Exception {
        HttpURLConnection conn = (HttpURLConnection)
                new URL(endpoint).openConnection();
        conn.setRequestMethod("POST");
        conn.setRequestProperty("Content-Type", "application/json");
        if (ownKey != null && !ownKey.isEmpty()) {
            conn.setRequestProperty("x-goog-api-key", ownKey);
        }
        conn.setDoOutput(true);
        conn.setConnectTimeout(20000);
        conn.setReadTimeout(60000);
        try (OutputStream out = conn.getOutputStream()) {
            out.write(body.toString().getBytes(StandardCharsets.UTF_8));
        }
        int code = conn.getResponseCode();
        java.io.InputStream stream = code >= 200 && code < 300
                ? conn.getInputStream() : conn.getErrorStream();
        StringBuilder sb = new StringBuilder();
        if (stream != null) {
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(stream, StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) sb.append(line);
        }
        if (code < 200 || code >= 300) {
            throw new Exception("HTTP " + code + " " + sb);
        }
        return sb.toString();
    }

    private void sendAiIncluded(String typed) {
        if (AI_PROXY_URL.isEmpty()) {
            showAiFallback(t(
                    "Included AI help is being connected in this test build. Smart tips and Ask Cassidy work now; advanced users can use their own key in Advanced settings.",
                    "La ayuda con IA incluida se está conectando en esta versión de prueba. Los consejos inteligentes y Preguntar a Cassidy funcionan ahora; usuarios avanzados pueden usar su propia clave en Ajustes avanzados."));
            return;
        }
        Ui.toast(this, t("Asking AI…", "Preguntando a la IA…"));
        new Thread(() -> {
            try {
                JSONObject body = new JSONObject();
                body.put("app", "budget");
                body.put("text", typed);
                body.put("install", installId());
                body.put("lang", es ? "es" : "en");
                JSONObject json = new JSONObject(
                        postJson(AI_PROXY_URL, body, null));
                String out = json.optString("text", "").trim();
                if (out.isEmpty()) {
                    String message = json.optString("message", "").trim();
                    showAiFallback(message.isEmpty()
                            ? t("Free AI help is unavailable right now.",
                                    "La ayuda gratis con IA no está disponible ahora.")
                            : message);
                } else {
                    showAiAnswer(out);
                }
            } catch (Exception e) {
                showAiFallback(t(
                        "Free AI help is unavailable or today's free limit is used up. Smart tips still work.",
                        "La ayuda gratis con IA no está disponible o se acabó el límite gratis de hoy. Los consejos inteligentes siguen funcionando."));
            }
        }).start();
    }

    private String ownKeyPrompt(String typed) {
        return (es
                ? "Eres Cassidy, ayuda con IA dentro de una app de presupuesto. Responde en español, claro y cálido, menos de 180 palabras, solo educación, sin garantías financieras ni legales. Pregunta del usuario: "
                : "You are Cassidy AI help inside a budgeting app. Reply in English, plain and warm, under 180 words, educational only, no financial or legal guarantees. User question: ")
                + typed;
    }

    private String callGeminiOwnKey(String key, String prompt) throws Exception {
        JSONObject part = new JSONObject();
        part.put("text", prompt);
        JSONObject content = new JSONObject();
        content.put("parts", new JSONArray().put(part));
        JSONObject generation = new JSONObject();
        generation.put("maxOutputTokens", 300);
        generation.put("temperature", 0.4);
        JSONObject body = new JSONObject();
        body.put("contents", new JSONArray().put(content));
        body.put("generationConfig", generation);
        String response = postJson(
                "https://generativelanguage.googleapis.com/v1beta/models/"
                        + "gemini-3.5-flash-lite:generateContent",
                body, key);
        JSONObject json = new JSONObject(response);
        JSONArray candidates = json.optJSONArray("candidates");
        if (candidates == null || candidates.length() == 0) return "";
        JSONObject firstContent = candidates.optJSONObject(0) == null
                ? null : candidates.optJSONObject(0).optJSONObject("content");
        JSONArray parts = firstContent == null
                ? null : firstContent.optJSONArray("parts");
        if (parts == null) return "";
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < parts.length(); i++) {
            JSONObject p = parts.optJSONObject(i);
            if (p != null) out.append(p.optString("text", ""));
        }
        return out.toString().trim();
    }

    private void sendAiOwnKey(String key, String typed) {
        Ui.toast(this, t("Asking AI…", "Preguntando a la IA…"));
        new Thread(() -> {
            try {
                String out = callGeminiOwnKey(key, ownKeyPrompt(typed));
                if (out.isEmpty()) {
                    showAiFallback(t("AI returned no answer. Try again in a minute.",
                            "La IA no devolvió respuesta. Inténtalo otra vez en un minuto."));
                } else {
                    showAiAnswer(out);
                }
            } catch (Exception e) {
                showAiFallback(t(
                        "AI request failed. Check your key in Advanced settings, wait about a minute if the key is new, and check Google's free limits.",
                        "La solicitud de IA falló. Revisa tu clave en Ajustes avanzados, espera alrededor de un minuto si la clave es nueva y revisa los límites gratis de Google."));
            }
        }).start();
    }

    private void testOwnKey(String key) {
        Ui.toast(this, t("Testing key…", "Probando clave…"));
        new Thread(() -> {
            try {
                String out = callGeminiOwnKey(key,
                        "Reply with exactly: OK");
                if (out.isEmpty()) {
                    showAiFallback(t("Key test returned no answer. Wait about a minute and test again.",
                            "La prueba de clave no devolvió respuesta. Espera alrededor de un minuto y prueba otra vez."));
                } else {
                    showAiAnswer(t("Your key works. You can use “AI help with my own key” in Advanced settings.",
                            "Tu clave funciona. Puedes usar “Ayuda con IA usando mi propia clave” en Ajustes avanzados."));
                }
            } catch (Exception e) {
                showAiFallback(t(
                        "Key test failed. Copy the key again from Google AI Studio, paste it here, save, wait about a minute if it is new, then test again. Never share your key with anyone.",
                        "La prueba de clave falló. Copia la clave otra vez desde Google AI Studio, pégala aquí, guarda, espera alrededor de un minuto si es nueva y prueba otra vez. Nunca compartas tu clave con nadie."));
            }
        }).start();
    }
}
