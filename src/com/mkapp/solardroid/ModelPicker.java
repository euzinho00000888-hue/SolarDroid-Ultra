package com.mkapp.solardroid;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Escolha de modelo do OpenRouter, com busca e filtro de gratuitos. A lista vem da internet e fica guardada até o app fechar. */
public final class ModelPicker {

    private static List<AiClient.Model> cache;

    private ModelPicker() {}

    public static void show(final Activity a, final Runnable onChosen) {
        if (cache != null) {
            open(a, cache, onChosen);
            return;
        }
        Ui.toast(a, "Buscando modelos...");
        AiClient.models(new AiClient.ModelsListener() {
            @Override public void onModels(List<AiClient.Model> models) {
                cache = models;
                if (!a.isFinishing()) open(a, models, onChosen);
            }
            @Override public void onError(String message) {
                if (a.isFinishing()) return;
                Ui.confirm(a, "Não consegui buscar a lista", message
                    + "\n\nVocê pode digitar o nome do modelo na mão (ex.: openrouter/auto).", "Digitar", new Runnable() {
                        @Override public void run() { typeById(a, onChosen); }
                    });
            }
        });
    }

    private static void typeById(final Activity a, final Runnable onChosen) {
        Ui.prompt(a, "Modelo", "vendor/modelo", Prefs.aiModel(a), new Ui.TextAction() {
            @Override public void run(String text) {
                if (text.length() > 0) {
                    Prefs.setAiModel(a, text);
                    if (onChosen != null) onChosen.run();
                }
            }
        });
    }

    private static void open(final Activity a, final List<AiClient.Model> all, final Runnable onChosen) {
        final List<AiClient.Model> shown = new ArrayList<AiClient.Model>();
        final ArrayAdapter<String> adapter = new ArrayAdapter<String>(a, android.R.layout.simple_list_item_1,
            new ArrayList<String>()) {
            @Override public View getView(int position, View convert, ViewGroup parent) {
                TextView t = (TextView) super.getView(position, convert, parent);
                t.setTextColor(Ui.TEXT);
                t.setTextSize(13);
                return t;
            }
        };
        final EditText search = Ui.input(a, "Buscar (ex.: claude, gpt, qwen, free)", "");
        final CheckBox freeOnly = new CheckBox(a);
        freeOnly.setText("Só gratuitos");
        freeOnly.setTextColor(Ui.TEXT);
        final ListView list = new ListView(a);
        list.setAdapter(adapter);

        final Runnable refresh = new Runnable() {
            @Override public void run() {
                String q = search.getText().toString().trim().toLowerCase(Locale.US);
                shown.clear();
                adapter.clear();
                for (AiClient.Model m : all) {
                    if (freeOnly.isChecked() && !m.free) continue;
                    if (q.length() > 0 && !m.id.toLowerCase(Locale.US).contains(q)
                        && !m.name.toLowerCase(Locale.US).contains(q)) continue;
                    shown.add(m);
                    adapter.add(m.id + (m.free ? "  [grátis]" : "") + (m.context > 0 ? "  " + (m.context / 1000) + "k" : ""));
                    if (shown.size() >= 300) break;
                }
                adapter.notifyDataSetChanged();
            }
        };
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int x, int y, int z) {}
            @Override public void onTextChanged(CharSequence s, int x, int y, int z) {}
            @Override public void afterTextChanged(Editable s) { refresh.run(); }
        });
        freeOnly.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean checked) { refresh.run(); }
        });
        refresh.run();

        LinearLayout box = Ui.padded(a, search, freeOnly);
        box.addView(list, new LinearLayout.LayoutParams(-1, Ui.dp(a, 320)));
        final AlertDialog d = Ui.dialog(a).setTitle("Modelo da IA").setView(box)
            .setNeutralButton("Digitar", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface dd, int w) { typeById(a, onChosen); }
            })
            .setNegativeButton("Cancelar", null).create();
        list.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            @Override public void onItemClick(android.widget.AdapterView<?> p, View v, int pos, long id) {
                if (pos < 0 || pos >= shown.size()) return;
                Prefs.setAiModel(a, shown.get(pos).id);
                d.dismiss();
                if (onChosen != null) onChosen.run();
            }
        });
        d.show();
    }
}
