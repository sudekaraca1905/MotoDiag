package com.motodiag.ai.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.motodiag.ai.R;
import com.motodiag.ai.Session;
import com.motodiag.ai.chat.GeminiClient;
import com.motodiag.ai.data.DtcDictionary;
import com.motodiag.ai.databinding.FragmentAiChatBinding;
import com.motodiag.ai.model.DtcCode;

import java.util.ArrayList;
import java.util.List;

/**
 * AI sohbet ekranı.
 * Kullanıcının sorusu, seçili arıza kodu ve son okuma bilgisiyle birlikte Gemini'ye gönderilir.
 */
public class AiChatFragment extends Fragment {

    private static final String BOT_HELLO =
            "Bot: Merhaba! Ben MotoDiag AI asistanıyım. Seçili arıza kodu veya motosikletinizdeki "
                    + "belirtiler hakkında soru sorabilirsiniz. Yanıtlarım bilgilendirme amaçlıdır, "
                    + "servis teşhisinin yerine geçmez.";
    private static final String BOT_TYPING = "Bot: yazıyor…";

    private FragmentAiChatBinding binding;
    private final List<String> messages = new ArrayList<>();
    private ArrayAdapter<String> adapter;
    private GeminiClient gemini;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        gemini = new GeminiClient();
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentAiChatBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        DtcCode dtc = Session.get().getSelectedDtc();
        String contextLabel = dtc != null
                ? getString(R.string.chat_context, dtc.getCode())
                : getString(R.string.chat_context_none);
        binding.txtContext.setText(contextLabel);

        adapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_list_item_1, messages);
        binding.listMessages.setAdapter(adapter);

        if (messages.isEmpty()) {
            messages.add(BOT_HELLO);
            adapter.notifyDataSetChanged();
        }

        binding.btnSend.setOnClickListener(v -> sendMessage());
        updateSendButton();
    }

    private void sendMessage() {
        if (binding == null || gemini.isBusy()) {
            return;
        }
        String text = binding.editMessage.getText() != null
                ? binding.editMessage.getText().toString().trim() : "";
        if (text.isEmpty()) {
            return;
        }

        messages.add(getString(R.string.chat_you, text));
        messages.add(BOT_TYPING);
        final int typingIndex = messages.size() - 1;
        refreshList();
        binding.editMessage.setText("");

        gemini.send(text, buildAiContext(), new GeminiClient.Callback() {
            @Override
            public void onSuccess(String reply) {
                replaceTyping(typingIndex, "Bot: " + cleanMarkdown(reply));
            }

            @Override
            public void onError(String message) {
                replaceTyping(typingIndex, "Bot: ⚠ " + message);
            }
        });
        updateSendButton();
    }

    /** "yazıyor…" satırını gelen yanıtla değiştirir. */
    private void replaceTyping(int index, String newText) {
        if (index >= 0 && index < messages.size() && BOT_TYPING.equals(messages.get(index))) {
            messages.set(index, newText);
        } else {
            messages.add(newText);
        }
        refreshList();
        updateSendButton();
    }

    private void refreshList() {
        if (binding == null || adapter == null) {
            return; // ekran kapanmışsa sadece listeyi güncelle, arayüze dokunma
        }
        adapter.notifyDataSetChanged();
        binding.listMessages.smoothScrollToPosition(messages.size() - 1);
    }

    private void updateSendButton() {
        if (binding == null) {
            return;
        }
        boolean busy = gemini.isBusy();
        binding.btnSend.setEnabled(!busy);
        binding.btnSend.setAlpha(busy ? 0.5f : 1f);
    }

    /** AI'ye gönderilecek bağlam metnini Session'daki bilgilerden oluşturur. */
    private String buildAiContext() {
        Session s = Session.get();
        StringBuilder sb = new StringBuilder();

        DtcCode selected = s.getSelectedDtc();
        if (selected != null) {
            sb.append("Kullanıcının seçtiği arıza kodu: ")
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
        return sb.toString();
    }

    /** Basit liste görünümünde düzgün görünmesi için Markdown işaretlerini temizler. */
    private static String cleanMarkdown(String text) {
        String out = text.replace("**", "").replace("__", "");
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
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (gemini != null) {
            gemini.shutdown();
        }
    }
}
