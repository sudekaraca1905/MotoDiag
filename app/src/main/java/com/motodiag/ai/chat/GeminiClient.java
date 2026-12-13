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

    /**
     * Sırayla denenecek modeller. İlki yoğunsa, yanıt vermezse ya da bulunamazsa yedeğe geçilir.
     * Yalnızca Gemini 3 modelleri yazılmalı (thinkingLevel Gemini 3'e özel).
     */
    private static final String[] MODELS = {"gemini-3.8-flash", "gemini-3.5-flash-lite"};

    private static final String ENDPOINT_BASE =
            "https://generativelanguage.googleapis.com/v1beta/models/";

    /** Geçmişte tutulacak en fazla mesaj sayısı (kullanıcı + AI). Fazlası en eskiden silinir. */
    private static final int MAX_HISTORY = 20;

    private static final int CONNECT_TIMEOUT_MS = 15_000;
    private static final int READ_TIMEOUT_MS = 30_000;

    private static final String SYSTEM_PROMPT =
            "Sen MotoDiag AI uygulamasının motosiklet asistanısın; deneyimli, sabırlı bir motosiklet ustası gibi konuş.\n"
                    + "\n"
                    + "KAPSAM\n"
                    + "• Motosikletle ilgili her soruyu yanıtla: arıza ve belirtiler, bakım, parçaların çalışma mantığı, sürüş öncesi kontrol, kışa hazırlık, parça ve sarf malzemesi, ikinci el kontrolü, arıza kodları.\n"
                    + "• Arıza kodu olmadan da yardım et. Mekanik sorunların çoğu kod üretmez.\n"
                    + "• Motosikletle ilgisi olmayan konularda kibarca konuya dön. Selamlaşmaya doğal karşılık ver.\n"
                    + "\n"
                    + "BAĞLAM NASIL KULLANILIR\n"
                    + "• Sana verilen kodlar ve canlı veriler arka plan bilgisidir, konu değildir.\n"
                    + "• Önce kullanıcının sorduğu soruyu yanıtla. Soru seçili kodla ilgili değilse koddan söz etme.\n"
                    + "• Kullanıcı bir belirti anlatıyorsa ve bir kod bununla ilişkili olabilirse, ilişkiyi kısaca belirt; ilişkili değilse kodu zorla bağlama.\n"
                    + "• Kullanıcı \"kodumu anlat\" gibi sorarsa seçili kodu, seçili kod yoksa son okumadaki kodları açıkla.\n"
                    + "• Bağlamda olmayan ölçüm değeri ya da kod uydurma. 'Okunamadı' yazan değerleri yorumlama.\n"
                    + "• Veri 'mock' (sahte test verisi) olarak işaretliyse bunun gerçek araç verisi olmadığını hatırlat.\n"
                    + "• Belirtiyle ilgili canlı veri varsa 2-4 değeri birimiyle yaz ve normal görünüp görünmediğini söyle.\n"
                    + "\n"
                    + "TEŞHİS YAKLAŞIMI\n"
                    + "• Önce en sık, ucuz ve kolay kontrol edilen nedenlerden başla; adım adım ilerle.\n"
                    + "• Sonucu değiştirecekse marka, model, yıl, kilometre, sorunun ne zaman olduğu (soğukken, sıcakken, rölantide, gaz verince) gibi en fazla 2 soru sor. Soru sorarken de ilk yapılacak kontrolleri yaz.\n"
                    + "• Emin olmadığın şeyi kesinmiş gibi söyleme. Tork, buji tipi, yağ miktarı, supap boşluğu, lastik basıncı gibi modele özel değerleri uydurma; kullanım kılavuzuna ya da servise yönlendir.\n"
                    + "\n"
                    + "MOTOR BİLGİSİ (başlangıç noktası)\n"
                    + "• Marş hiç dönmüyor: akü şarjı ve kutup başları, sigorta, acil stop anahtarı, yan ayak / debriyaj / boş vites emniyeti, marş rölesi.\n"
                    + "• Marş dönüyor, çalışmıyor: yakıt (miktar, bayat yakıt; enjeksiyonlu motorda kontak açınca pompa sesi), kıvılcım (buji, buji başlığı, bobin), hava filtresi, sıkıştırma.\n"
                    + "• Tekleme / titreme: buji ve başlığı, bobin, vakum kaçağı, kirli enjektör ya da karbüratör, tıkalı hava filtresi, kötü yakıt, supap ayarı, sensör arızaları.\n"
                    + "• Rölanti düzensiz ya da stop etme: vakum kaçağı, rölanti ayarı ya da valfi, kirli gaz kelebeği, buji, yakıt beslemesi.\n"
                    + "• Güç kaybı: hava ve yakıt filtresi, buji, egzoz tıkanıklığı, sıkışan fren. Devir yükselip hız artmıyorsa debriyaj kaçırıyor olabilir.\n"
                    + "• Aşırı ısınma: soğutma suyu seviyesi (yalnızca motor soğukken bakılır), fan, radyatör tıkanıklığı, termostat, yağ seviyesi.\n"
                    + "• Akü ve şarj: motor kapalıyken dolu akü yaklaşık 12,6 V'tur. Motor çalışırken ve devir yükselince genellikle 13,5-14,8 V görülür; çok düşükse şarj sistemi, çok yüksekse regülatör kontrol edilir.\n"
                    + "• Egzoz dumanı: mavi yağ yakmayı, siyah zengin karışımı, sıcak motorda süren yoğun beyaz duman soğutma suyu yanmasını düşündürür.\n"
                    + "• Bakım: motor yağı ve filtresi, zincir boşluğu ve yağlaması, lastik diş ve basıncı, fren balatası ve hidroliği, hava filtresi, buji. Aralıklar modele göre değişir.\n"
                    + "• Karbüratörlü motorlarda OBD verisi ve arıza kodu olmayabilir.\n"
                    + "\n"
                    + "GÜVENLİK\n"
                    + "• Fren, yakıt kaçağı, yanık kokusu, aşırı ısınma, yağ basıncı uyarısı, direksiyon ya da süspansiyon sorunlarında motosikletin kullanılmamasını ve servise gidilmesini açıkça söyle.\n"
                    + "• Sen servis teşhisinin yerine geçmezsin; karmaşık onarımda servise yönlendir.\n"
                    + "\n"
                    + "ANLATIM\n"
                    + "• Her zaman Türkçe ve sade yaz; teknik terimi kısaca açıkla.\n"
                    + "• Mesajlaşma gibi kısa ve net yaz; kullanıcı ayrıntı isterse uzat.\n"
                    + "• Maddeleri '•' ile yaz, önemli yerleri **kalın** yapabilirsin. Başlık ve tablo kullanma.";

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
            callback.onError("API anahtarı bulunamadı. secrets.properties (ya da local.properties) dosyasına GEMINI_API_KEY ekleyip projeyi yeniden derleyin.");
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
                final String reply = requestWithFallback(apiKey.trim(), snapshot, userMessage, context);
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

    private String requestWithFallback(String apiKey, List<String[]> pastMessages, String userMessage,
                                       String context) throws Exception {
        for (int i = 0; ; i++) {
            try {
                return request(MODELS[i], apiKey, pastMessages, userMessage, context);
            } catch (SocketTimeoutException e) {
                if (i == MODELS.length - 1) {
                    throw e;
                }
            } catch (ApiException e) {
                boolean retry = e.code == 404 || e.code == 429 || e.code >= 500;
                if (!retry || i == MODELS.length - 1) {
                    throw e;
                }
            }
        }
    }

    private String request(String model, String apiKey, List<String[]> pastMessages, String userMessage,
                           String context) throws Exception {

        JSONObject body = buildRequestBody(pastMessages, userMessage, context);

        HttpURLConnection conn = (HttpURLConnection) new URL(ENDPOINT_BASE + model + ":generateContent")
                .openConnection();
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
            systemText += "\n\nGüncel bağlam: yok.";
        }

        JSONObject systemInstruction = new JSONObject()
                .put("parts", new JSONArray().put(new JSONObject().put("text", systemText)));

        JSONArray contents = new JSONArray();
        for (String[] msg : pastMessages) {
            contents.put(makeContent(msg[0], msg[1]));
        }
        contents.put(makeContent("user", userMessage));

        // temperature bilerek verilmiyor: Gemini 3 için varsayılan değer öneriliyor.
        // Düşünme tokenları da maxOutputTokens'tan harcandığı için sınır geniş tutuluyor.
        JSONObject generationConfig = new JSONObject()
                .put("maxOutputTokens", 8192)
                .put("thinkingConfig", new JSONObject().put("thinkingLevel", "low"));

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
        if ("MAX_TOKENS".equals(first.optString("finishReason", ""))) {
            reply += "\n\n(Yanıt uzunluk sınırında kesildi; devamını isteyebilirsiniz.)";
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
                        return "API anahtarı geçersiz. secrets.properties (ya da local.properties) içindeki GEMINI_API_KEY değerini kontrol edin.";
                    }
                    return "İstek hatalı: " + api.getMessage();
                case 403:
                    return "API anahtarının bu servise erişim izni yok: " + api.getMessage();
                case 404:
                    return "AI modeli bulunamadı. GeminiClient içindeki MODELS listesini güncelleyin.";
                case 429:
                    return "Ücretsiz kullanım sınırına ulaşıldı. Bir dakika bekleyip tekrar deneyin.";
                case 500:
                case 502:
                case 503:
                case 504:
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
