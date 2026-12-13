package com.motodiag.ai.ui;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.motodiag.ai.Session;
import com.motodiag.ai.chat.GeminiClient;
import com.motodiag.ai.chat.LiveSnapshotReader;
import com.motodiag.ai.data.DtcDictionary;
import com.motodiag.ai.model.DtcCode;
import com.motodiag.ai.obd.SppConnectionService;

import java.util.ArrayList;
import java.util.List;

/**
 * Sohbetin durumu. Activity'ye bağlı olduğu için ekrandan çıkınca, telefon dönünce ya da
 * tema değişince mesajlar ve bekleyen istek kaybolmaz. Cihaz / bağlantı değişince sıfırlanır.
 * Tüm metotlar ana thread'den çağrılır.
 */
public class AiChatViewModel extends ViewModel {

    private static final String BOT_HELLO =
            "Merhaba! Ben MotoDiag AI. Motorunla ilgili her şeyi sorabilirsin: arıza belirtileri, "
                    + "bakım, arıza kodları… Yanıtlarım bilgilendirme amaçlıdır, servis teşhisinin "
                    + "yerine geçmez.";

    private final List<ChatMessage> messages = new ArrayList<>();
    /** Mesajlar ya da meşgul durumu değiştiğinde artar. */
    private final MutableLiveData<Integer> revision = new MutableLiveData<>(0);
    /** Gönderilemeyen soru; yazı kutusuna geri konur. */
    private final MutableLiveData<String> failedDraft = new MutableLiveData<>();

    private GeminiClient gemini = new GeminiClient();
    private int epoch = Session.get().getDiagnosticsEpoch();
    private boolean readingLive = false;
    private boolean cleared = false;

    public AiChatViewModel() {
        messages.add(new ChatMessage(ChatMessage.Type.BOT, BOT_HELLO));
    }

    List<ChatMessage> getMessages() {
        return messages;
    }

    LiveData<Integer> getRevision() {
        return revision;
    }

    LiveData<String> getFailedDraft() {
        return failedDraft;
    }

    void consumeFailedDraft() {
        failedDraft.setValue(null);
    }

    boolean isBusy() {
        return readingLive || gemini.isBusy();
    }

    /** Bağlantı / cihaz değiştiyse eski motosikletle ilgili sohbeti temizler. */
    void syncWithSession() {
        int current = Session.get().getDiagnosticsEpoch();
        if (current == epoch) {
            return;
        }
        epoch = current;
        gemini.shutdown();
        gemini = new GeminiClient();
        readingLive = false;
        messages.clear();
        messages.add(new ChatMessage(ChatMessage.Type.BOT, BOT_HELLO));
        failedDraft.setValue(null);
        changed();
    }

    void send(String text) {
        if (isBusy()) {
            return;
        }
        messages.add(new ChatMessage(ChatMessage.Type.USER, text));
        final ChatMessage typing = new ChatMessage(ChatMessage.Type.TYPING,
                Session.get().getSpp().isConnected() ? "Motor verileri okunuyor…" : "Yazıyor…");
        messages.add(typing);
        final int myEpoch = epoch;
        final GeminiClient client = gemini;
        readingLive = true;
        changed();

        // 1) Anlık canlı veriyi oku, 2) soruyu bu verilerle birlikte AI'ye gönder.
        LiveSnapshotReader.read(snapshot -> {
            if (cleared || myEpoch != epoch) {
                return;
            }
            readingLive = false;
            client.send(text, buildAiContext(snapshot), new GeminiClient.Callback() {
                @Override
                public void onSuccess(String reply) {
                    if (myEpoch == epoch) {
                        replaceTyping(typing,
                                new ChatMessage(ChatMessage.Type.BOT, cleanMarkdown(reply)));
                    }
                }

                @Override
                public void onError(String message) {
                    if (myEpoch == epoch) {
                        replaceTyping(typing,
                                new ChatMessage(ChatMessage.Type.ERROR, "⚠ " + message));
                        failedDraft.setValue(text);
                    }
                }
            });
            changed();
        });
    }

    /** "yazıyor…" satırını gelen yanıtla değiştirir. */
    private void replaceTyping(ChatMessage typing, ChatMessage answer) {
        int index = messages.indexOf(typing);
        if (index >= 0) {
            messages.set(index, answer);
        } else {
            messages.add(answer);
        }
        changed();
    }

    private void changed() {
        Integer r = revision.getValue();
        revision.setValue(r == null ? 1 : r + 1);
    }

    /** AI'ye gönderilecek bağlam metnini Session'daki bilgilerden ve anlık canlı veriden oluşturur. */
    private String buildAiContext(String liveSnapshot) {
        Session s = Session.get();
        StringBuilder sb = new StringBuilder();

        SppConnectionService spp = s.getSpp();
        if (spp.isConnected()) {
            sb.append("Bağlantı: adaptöre bağlı")
                    .append(spp.isMock() ? " (mock / sahte test modu)" : " (gerçek motosiklet)")
                    .append('\n');
        } else {
            sb.append("Bağlantı: adaptöre bağlı değil, canlı veri yok.\n");
        }

        DtcCode selected = s.getSelectedDtc();
        if (selected != null) {
            sb.append("Ekranda seçili arıza kodu (yalnızca soru bununla ilgiliyse kullan): ")
                    .append(selected.getCode())
                    .append(" - ")
                    .append(DtcDictionary.describe(selected.getCode()))
                    .append('\n');
        }

        List<DtcCode> all = s.getLastDtcs();
        if (!all.isEmpty()) {
            sb.append("Son okumada bulunan tüm arıza kodları:\n");
            for (DtcCode c : all) {
                sb.append("- ").append(c.getCode())
                        .append(": ").append(DtcDictionary.describe(c.getCode()))
                        .append('\n');
            }
        } else if (s.isDtcRead()) {
            sb.append("Son okumada motosiklette kayıtlı arıza kodu bulunamadı.\n");
        } else {
            sb.append("Henüz arıza kodu okuması yapılmadı.\n");
        }

        String summary = s.getLastReadSummary();
        if (summary != null && !summary.trim().isEmpty()) {
            sb.append("Son okuma özeti: ").append(summary.trim()).append('\n');
        }

        if (liveSnapshot != null && !liveSnapshot.trim().isEmpty()) {
            sb.append('\n').append(liveSnapshot.trim()).append('\n');
        }
        return sb.toString();
    }

    /** Basit liste görünümünde düzgün görünmesi için Markdown işaretlerini temizler. */
    private static String cleanMarkdown(String text) {
        String out = text.replace("__", ""); // ** kalın yazı için ChatAdapter'a bırakılır
        StringBuilder sb = new StringBuilder();
        for (String line : out.split("\n", -1)) {
            String l = line;
            String trimmed = l.trim();
            if (trimmed.startsWith("#")) {
                l = trimmed.replaceFirst("^#+\\s*", "");
            } else if (trimmed.startsWith("* ") || trimmed.startsWith("- ")) {
                l = "• " + trimmed.substring(2);
            }
            sb.append(l).append('\n');
        }
        return sb.toString().trim();
    }

    @Override
    protected void onCleared() {
        cleared = true;
        gemini.shutdown();
    }
}
