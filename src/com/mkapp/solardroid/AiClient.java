package com.mkapp.solardroid;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Fala com o OpenRouter usando a chave do próprio usuário. Tudo roda em segunda linha e responde na principal. */
public final class AiClient {

    private static final String BASE = "https://openrouter.ai/api/v1";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private AiClient() {}

    public interface ChatListener {
        void onToken(String piece);
        void onDone(String full);
        void onError(String message);
    }

    public interface ModelsListener {
        void onModels(List<Model> models);
        void onError(String message);
    }

    public interface TextListener {
        void onResult(boolean ok, String message);
    }

    public static final class Model {
        public final String id, name;
        public final int context;
        public final boolean free;
        Model(String id, String name, int context, boolean free) {
            this.id = id;
            this.name = name;
            this.context = context;
            this.free = free;
        }
    }

    /** Controle de uma conversa em andamento. */
    public static final class Call {
        private volatile boolean cancelled;
        private volatile HttpURLConnection connection;

        public void cancel() {
            cancelled = true;
            HttpURLConnection c = connection;
            if (c != null) {
                final HttpURLConnection fc = c;
                new Thread(new Runnable() {
                    @Override public void run() {
                        try { fc.disconnect(); } catch (Exception ignored) { }
                    }
                }).start();
            }
        }

        public boolean isCancelled() { return cancelled; }
    }

    // ---------- conversa ----------

    /** Manda a conversa (a primeira mensagem é o prompt do sistema) e entrega a resposta aos poucos. */
    public static Call chat(final String key, final String model, final int temperature,
                            final String system, final List<AiProtocol.Msg> history, final ChatListener listener) {
        final Call call = new Call();
        new Thread(new Runnable() {
            @Override public void run() {
                StringBuilder full = new StringBuilder();
                try {
                    JSONObject body = new JSONObject();
                    body.put("model", model);
                    body.put("stream", true);
                    body.put("temperature", Math.max(0, Math.min(100, temperature)) / 100.0);
                    JSONArray messages = new JSONArray();
                    messages.put(new JSONObject().put("role", "system").put("content", system));
                    for (AiProtocol.Msg m : history) {
                        messages.put(new JSONObject().put("role", m.role).put("content", m.content));
                    }
                    body.put("messages", messages);

                    HttpURLConnection c = (HttpURLConnection) new URL(BASE + "/chat/completions").openConnection();
                    call.connection = c;
                    c.setRequestMethod("POST");
                    c.setConnectTimeout(20000);
                    c.setReadTimeout(180000);
                    c.setDoOutput(true);
                    c.setRequestProperty("Authorization", "Bearer " + key);
                    c.setRequestProperty("Content-Type", "application/json");
                    c.setRequestProperty("Accept", "text/event-stream");
                    c.setRequestProperty("X-Title", "SolarDroid");
                    OutputStream os = c.getOutputStream();
                    try {
                        os.write(body.toString().getBytes("UTF-8"));
                    } finally {
                        os.close();
                    }

                    int code = c.getResponseCode();
                    if (code != 200) {
                        postError(listener, call, httpMessage(code, readAll(c.getErrorStream())));
                        return;
                    }
                    BufferedReader in = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
                    try {
                        String line;
                        while ((line = in.readLine()) != null) {
                            if (call.cancelled) break;
                            if (line.length() == 0 || line.startsWith(":")) continue; // ": OPENROUTER PROCESSING"
                            if (!line.startsWith("data:")) continue;
                            String data = line.substring(5).trim();
                            if (data.equals("[DONE]")) break;
                            JSONObject chunk;
                            try {
                                chunk = new JSONObject(data);
                            } catch (Exception bad) {
                                continue;
                            }
                            if (chunk.has("error") && !chunk.isNull("error")) {
                                Object err = chunk.get("error");
                                String msg = err instanceof JSONObject ? ((JSONObject) err).optString("message", "erro") : String.valueOf(err);
                                postError(listener, call, "O provedor interrompeu a resposta: " + msg);
                                return;
                            }
                            JSONArray choices = chunk.optJSONArray("choices");
                            if (choices == null || choices.length() == 0) continue;
                            JSONObject delta = choices.getJSONObject(0).optJSONObject("delta");
                            if (delta == null || delta.isNull("content")) continue;
                            final String piece = delta.getString("content");
                            if (piece.length() == 0) continue;
                            full.append(piece);
                            MAIN.post(new Runnable() {
                                @Override public void run() { if (!call.cancelled) listener.onToken(piece); }
                            });
                        }
                    } finally {
                        in.close();
                    }
                    final String text = full.toString();
                    if (call.cancelled) return;
                    if (text.trim().length() == 0) {
                        postError(listener, call, "A IA não respondeu nada. Tente outro modelo.");
                        return;
                    }
                    MAIN.post(new Runnable() {
                        @Override public void run() { listener.onDone(text); }
                    });
                } catch (final Exception e) {
                    if (call.cancelled) return;
                    postError(listener, call, networkMessage(e));
                }
            }
        }).start();
        return call;
    }

    private static void postError(final ChatListener l, final Call call, final String message) {
        if (call.cancelled) return;
        MAIN.post(new Runnable() {
            @Override public void run() { l.onError(message); }
        });
    }

    // ---------- modelos ----------

    public static void models(final ModelsListener listener) {
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    HttpURLConnection c = (HttpURLConnection) new URL(BASE + "/models").openConnection();
                    c.setConnectTimeout(15000);
                    c.setReadTimeout(30000);
                    int code = c.getResponseCode();
                    if (code != 200) throw new IOException("HTTP " + code);
                    JSONArray data = new JSONObject(readAll(c.getInputStream())).getJSONArray("data");
                    final List<Model> list = new ArrayList<Model>();
                    for (int i = 0; i < data.length(); i++) {
                        JSONObject m = data.getJSONObject(i);
                        JSONObject pricing = m.optJSONObject("pricing");
                        boolean free = pricing != null && isZero(pricing.optString("prompt")) && isZero(pricing.optString("completion"));
                        list.add(new Model(m.getString("id"), m.optString("name", m.getString("id")),
                            m.optInt("context_length", 0), free));
                    }
                    Collections.sort(list, new Comparator<Model>() {
                        @Override public int compare(Model a, Model b) {
                            return a.id.toLowerCase(Locale.US).compareTo(b.id.toLowerCase(Locale.US));
                        }
                    });
                    MAIN.post(new Runnable() {
                        @Override public void run() { listener.onModels(list); }
                    });
                } catch (final Exception e) {
                    MAIN.post(new Runnable() {
                        @Override public void run() { listener.onError(networkMessage(e)); }
                    });
                }
            }
        }).start();
    }

    private static boolean isZero(String price) {
        try {
            return price.length() > 0 && Double.parseDouble(price) == 0.0;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    // ---------- teste da chave ----------

    public static void testKey(final String key, final TextListener listener) {
        new Thread(new Runnable() {
            @Override public void run() {
                String message;
                boolean ok = false;
                try {
                    HttpURLConnection c = (HttpURLConnection) new URL(BASE + "/key").openConnection();
                    c.setConnectTimeout(15000);
                    c.setReadTimeout(30000);
                    c.setRequestProperty("Authorization", "Bearer " + key);
                    int code = c.getResponseCode();
                    if (code == 200) {
                        JSONObject d = new JSONObject(readAll(c.getInputStream())).optJSONObject("data");
                        String label = d == null ? "" : d.optString("label", "");
                        double usage = d == null ? 0 : d.optDouble("usage", 0);
                        message = "Chave válida" + (label.length() > 0 ? " (" + label + ")" : "")
                            + ". Gasto até agora: US$ " + String.format(Locale.US, "%.4f", usage) + ".";
                        if (d != null && !d.isNull("limit")) {
                            message += " Limite: US$ " + String.format(Locale.US, "%.2f", d.optDouble("limit", 0)) + ".";
                        }
                        ok = true;
                    } else {
                        message = httpMessage(code, readAll(c.getErrorStream()));
                    }
                } catch (Exception e) {
                    message = networkMessage(e);
                }
                final boolean fok = ok;
                final String fmsg = message;
                MAIN.post(new Runnable() {
                    @Override public void run() { listener.onResult(fok, fmsg); }
                });
            }
        }).start();
    }

    // ---------- mensagens de erro ----------

    private static String readAll(InputStream in) throws IOException {
        if (in == null) return "";
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            FileUtil.copy(in, out);
            return out.toString("UTF-8");
        } finally {
            in.close();
        }
    }

    private static String httpMessage(int code, String body) {
        String detail = "";
        try {
            JSONObject e = new JSONObject(body).optJSONObject("error");
            if (e != null) detail = e.optString("message", "");
        } catch (Exception ignored) {
            // corpo que não é JSON
        }
        String base;
        if (code == 401) base = "Chave inválida ou apagada. Confira em Ajustes > Assistente IA.";
        else if (code == 402) base = "Sem créditos no OpenRouter. Adicione créditos ou escolha um modelo gratuito (final :free).";
        else if (code == 403) base = "O pedido foi bloqueado (moderação ou modelo não liberado para a sua conta).";
        else if (code == 404) base = "Modelo não encontrado. Escolha outro em Ajustes > Assistente IA.";
        else if (code == 408) base = "O provedor demorou demais para responder.";
        else if (code == 429) base = "Limite de uso atingido. Espere um pouco ou troque de modelo.";
        else if (code >= 500) base = "O provedor do modelo está fora do ar agora. Tente de novo ou troque de modelo.";
        else base = "Erro " + code + ".";
        return detail.length() > 0 ? base + "\n(" + detail + ")" : base;
    }

    private static String networkMessage(Exception e) {
        if (e instanceof java.net.UnknownHostException || e instanceof java.net.ConnectException) {
            return "Sem conexão com o OpenRouter. Confira a internet.";
        }
        if (e instanceof java.net.SocketTimeoutException) return "A conexão demorou demais. Tente de novo.";
        return "Falha na conexão: " + e.getClass().getSimpleName() + (e.getMessage() != null ? " - " + e.getMessage() : "");
    }
}
