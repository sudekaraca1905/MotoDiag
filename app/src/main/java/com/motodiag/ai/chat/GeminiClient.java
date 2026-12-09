package com.motodiag.ai.chat;

import android.os.Handler;
import android.os.Looper;

import com.motodiag.ai.BuildConfig;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Gemini API ile konuşan sınıf.
 *
 * - İstekler arka plan thread'inde gönderilir, sonuç ana (UI) thread'e döner.
 * - Sohbet geçmişi tutulur; böylece AI önceki mesajları hatırlar.
 * - Arıza kodu / canlı veri bağlamı her istekte sistem talimatına eklenir.
 *
 * Ek kütüphane gerekmez: Android'in kendi HttpURLConnection ve org.json sınıfları kullanılır.
 */
public class GeminiClient {

    /** Sonucu ekrana iletmek için kullanılan arayüz. Her iki metot da ana thread'de çağrılır. */
    public interface Callback {
        void onSuccess(String reply);

        void onError(String message);
    }

    /** Kullanılan model. 404 "model not found" hatası alınırsa "gemini-2.5-flash" yazılabilir. */
    private static final String MODEL = "gemini-3.5-flash";

    private static final String ENDPOINT =
            "https://generativelanguage.googleapis.com/v1beta/models/" + MODEL + ":generateContent";

    /** Geçmişte tutulacak en fazla mesaj sayısı (kullanıcı + AI). Fazlası en eskiden silinir. */
    private static final int MAX_HISTORY = 20;

    private static final int CONNECT_TIMEOUT_MS = 15_000;
    private static final int READ_TIMEOUT_MS = 60_000;

    private static final String SYSTEM_PROMPT =
            "Sen MotoDiag AI uygulamasının motosiklet arıza asistanısın.\n"
                    + "Kullanıcı, ELM327 adaptörüyle motosikletinden OBD-II arıza kodu (DTC) ve canlı veri okuyor.\n"
                    + "\n"
                    + "Kurallar:\n"
                    + "1. Her zaman Türkçe, sade ve teknik olmayan bir dille yanıt ver. Teknik terim kullanırsan kısaca açıkla.\n"
                    + "2. Yanıtların kısa olsun: en fazla 3-4 kısa paragraf ya da madde listesi.\n"
                    + "3. Aşağıda verilen bağlamı (arıza kodu, açıklaması, canlı veriler) kullan. Bağlamda olmayan değerleri uydurma.\n"
                    + "4. Arıza kodlarının anlamı üreticiye göre değişebilir. Emin olmadığın durumda bunu açıkça söyle.\n"
                    + "5. Olası nedenleri en sık görülenden başlayarak sırala ve kullanıcının kendi yapabileceği basit kontrolleri öner "
                    + "(bağlantı, sigorta, soket, akü voltajı gibi).\n"
                    + "6. Fren, yakıt kaçağı, yanık kokusu, aşırı ısınma, yağ basıncı ya da direksiyon/süspansiyon gibi güvenliği "
                    + "ilgilendiren durumlarda motosikletin kullanılmamasını ve yetkili servise gidilmesini açıkça söyle.\n"
                    + "7. Sen profesyonel servis teşhisinin yerine geçmezsin. Karmaşık onarımlar için servise yönlendir.\n"
                    + "8. Motosiklet ve araç arızaları dışındaki konulara girme; kibarca konuya geri dön.\n"
                    + "9. Veri 'mock' (sahte test verisi) olarak işaretliyse, bunun gerçek araç verisi olmadığını hatırlat.\n"
                    + "10. Bağlamda anlık canlı veriler varsa ve kullanıcı bir belirti anlatıyorsa (tekleme, titreme, zor çalışma, "
                    + "güç kaybı, ısınma, stop etme gibi), yanıtına 'Şu anki değerleriniz:' başlıklı kısa bir bölümle başla. "
                    + "Bu bölümde belirtiyle ilgili 2-4 değeri sayısı ve birimiyle yaz ve her birinin normal görünüp görünmediğini "
                    + "tek cümleyle söyle. Ardından bu değerleri arıza kodlarıyla birlikte yorumla.\n"
                    + "11. Normal aralıklar motor tipine göre değişir; kesin olmadığında 'genellikle' gibi ifadeler kullan. "
                    + "Devir ve hıza bakarak motorun durduğunu, rölantide mi yoksa yolda mı olduğunu çıkar ve yorumu buna göre yap.\n"
                    + "12. 'Okunamadı' olarak işaretli değerler hakkında yorum yapma. Canlı veri hiç yoksa, gerekiyorsa kullanıcıya "
                    + "adaptöre bağlanıp kontağı açmasını öner.\n"
                    + "13. Markdown kullanma (yıldız, diyez işareti gibi); düz metin ve '•' ile başlayan maddeler kullan.";

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    /** Sohbet geçmişi. Her eleman: {rol, metin}. Rol "user" ya da "model". Yalnızca ana thread'de değiştirilir. */
    private final List<String[]> history = new ArrayList<>();

    private boolean busy = false;

    /** Şu anda bir yanıt bekleniyor mu? */
    public boolean isBusy() {
        return busy;
    }

    /** Sohbet geçmişini siler (örneğin farklı bir arıza koduna geçildiğinde). */
    public void clearHistory() {
        history.clear();
    }

    /**
     * Kullanıcının mesajını AI'ye gönderir. Ana thread'den çağrılmalıdır.
     *
     * @param userMessage Kullanıcının yazdığı soru.
     * @param context     Arıza kodu, açıklaması ve anlık canlı veri gibi bağlam bilgisi. Boş olabilir.
     * @param callback    Sonuç geldiğinde çağrılır (ana thread'de).
     */
    public void send(final String userMessage, final String context, final Callback callback) {
        final String apiKey = BuildConfig.GEMINI_API_KEY;
        if (apiKey == null || apiKey.trim().isEmpty()) {
            callback.onError("API anahtarı bulunamadı. local.properties dosyasına GEMINI_API_KEY ekleyip projeyi yeniden derleyin.");
            return;
        }
        if (busy) {
            callback.onError("Önceki yanıt bekleniyor, lütfen biraz bekleyin.");
            return;
        }
        if (executor.isShutdown()) {
            return; // ekran kapanmış
        }
        busy = true;

        final List<String[]> snapshot = new ArrayList<>(history);

        executor.execute(() -> {
            try {
                final String reply = request(apiKey.trim(), snapshot, userMessage, context);
                mainHandler.post(() -> {
                    busy = false;
                    history.add(new String[]{"user", userMessage});
                    history.add(new String[]{"model", reply});
                    while (history.size() > MAX_HISTORY) {
                        history.remove(0);
                    }
                    callback.onSuccess(reply);
                });
            } catch (Exception e) {
                final String message = toFriendlyMessage(e);
                mainHandler.post(() -> {
                    busy = false;
                    callback.onError(message);
                });
            }
        });
    }

    /** Fragment kapanırken çağrılmalı; arka plan thread'ini durdurur. */
    public void shutdown() {
        executor.shutdownNow();
    }

    // ------------------------------------------------------------------------------------------
    // İç işler
    // ------------------------------------------------------------------------------------------

    private String request(String apiKey, List<String[]> pastMessages, String userMessage, String context)
            throws Exception {

        JSONObject body = buildRequestBody(pastMessages, userMessage, context);

        HttpURLConnection conn = (HttpURLConnection) new URL(ENDPOINT).openConnection();
        try {
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            conn.setRequestProperty("x-goog-api-key", apiKey);

            byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(payload);
            }

            int code = conn.getResponseCode();
            InputStream stream = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
            String responseText = readAll(stream);

            if (code < 200 || code >= 300) {
                throw new ApiException(code, extractApiError(responseText));
            }
            return parseReply(responseText);
        } finally {
            conn.disconnect();
        }
    }

    private JSONObject buildRequestBody(List<String[]> pastMessages, String userMessage, String context)
            throws Exception {

        String systemText = SYSTEM_PROMPT;
        if (context != null && !context.trim().isEmpty()) {
            systemText += "\n\nGüncel bağlam:\n" + context.trim();
        } else {
            systemText += "\n\nGüncel bağlam: Henüz bir arıza kodu seçilmedi.";
        }

        JSONObject systemInstruction = new JSONObject()
                .put("parts", new JSONArray().put(new JSONObject().put("text", systemText)));

        JSONArray contents = new JSONArray();
        for (String[] msg : pastMessages) {
            contents.put(makeContent(msg[0], msg[1]));
        }
        contents.put(makeContent("user", userMessage));

        JSONObject generationConfig = new JSONObject()
                .put("temperature", 0.4)
                .put("maxOutputTokens", 2048);

        return new JSONObject()
                .put("system_instruction", systemInstruction)
                .put("contents", contents)
                .put("generationConfig", generationConfig);
    }

    private static JSONObject makeContent(String role, String text) throws Exception {
        return new JSONObject()
                .put("role", role)
                .put("parts", new JSONArray().put(new JSONObject().put("text", text)));
    }

    private static String parseReply(String responseText) throws Exception {
        JSONObject json = new JSONObject(responseText);

        JSONArray candidates = json.optJSONArray("candidates");
        if (candidates == null || candidates.length() == 0) {
            JSONObject feedback = json.optJSONObject("promptFeedback");
            if (feedback != null && feedback.has("blockReason")) {
                throw new ApiException(0, "Soru güvenlik filtresine takıldı. Lütfen farklı bir şekilde sorun.");
            }
            throw new ApiException(0, "AI boş yanıt döndürdü.");
        }

        JSONObject first = candidates.getJSONObject(0);
        JSONObject content = first.optJSONObject("content");
        JSONArray parts = content != null ? content.optJSONArray("parts") : null;

        StringBuilder sb = new StringBuilder();
        if (parts != null) {
            for (int i = 0; i < parts.length(); i++) {
                JSONObject part = parts.getJSONObject(i);
                if (part.optBoolean("thought", false)) {
                    continue; // modelin iç düşünce parçalarını gösterme
                }
                String text = part.optString("text", "");
                if (!text.isEmpty()) {
                    sb.append(text);
                }
            }
        }

        String reply = sb.toString().trim();
        if (reply.isEmpty()) {
            String reason = first.optString("finishReason", "");
            if ("SAFETY".equals(reason)) {
                throw new ApiException(0, "Yanıt güvenlik filtresine takıldı. Lütfen farklı bir şekilde sorun.");
            }
            throw new ApiException(0, "AI boş yanıt döndürdü (" + reason + ").");
        }
        return reply;
    }

    private static String extractApiError(String responseText) {
        try {
            JSONObject err = new JSONObject(responseText).optJSONObject("error");
            if (err != null) {
                return err.optString("message", responseText);
            }
        } catch (Exception ignored) {
            // JSON değilse ham metni kullan
        }
        return responseText;
    }

    private static String readAll(InputStream stream) throws Exception {
        if (stream == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
            }
        }
        return sb.toString();
    }

    private static String toFriendlyMessage(Exception e) {
        if (e instanceof UnknownHostException) {
            return "İnternet bağlantısı yok. Bağlantıyı kontrol edip tekrar deneyin.";
        }
        if (e instanceof SocketTimeoutException) {
            return "AI zamanında yanıt vermedi. Lütfen tekrar deneyin.";
        }
        if (e instanceof ApiException) {
            ApiException api = (ApiException) e;
            switch (api.code) {
                case 400:
                    if (api.getMessage() != null && api.getMessage().toLowerCase().contains("api key")) {
                        return "API anahtarı geçersiz. local.properties içindeki GEMINI_API_KEY değerini kontrol edin.";
                    }
                    return "İstek hatalı: " + api.getMessage();
                case 403:
                    return "API anahtarının bu servise erişim izni yok: " + api.getMessage();
                case 404:
                    return "Model bulunamadı (" + MODEL + "). GeminiClient içindeki MODEL değerini değiştirin.";
                case 429:
                    return "Ücretsiz kullanım sınırına ulaşıldı. Bir dakika bekleyip tekrar deneyin.";
                case 500:
                case 503:
                    return "AI servisi şu an yoğun. Biraz sonra tekrar deneyin.";
                default:
                    return api.getMessage();
            }
        }
        return "Beklenmeyen hata: " + (e.getMessage() != null ? e.getMessage() : e.toString());
    }

    /** API'nin döndürdüğü hata kodunu taşıyan basit istisna sınıfı. */
    private static class ApiException extends Exception {
        final int code;

        ApiException(int code, String message) {
            super(message);
            this.code = code;
        }
    }
}
