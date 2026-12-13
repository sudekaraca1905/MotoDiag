package com.motodiag.ai.ui;

import android.os.Bundle;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.motodiag.ai.R;
import com.motodiag.ai.Session;
import com.motodiag.ai.databinding.FragmentAiChatBinding;
import com.motodiag.ai.model.DtcCode;

/**
 * AI sohbet ekranı. Sohbetin kendisi {@link AiChatViewModel} içinde tutulur.
 * Soru gönderilince önce adaptörden anlık bir canlı veri turu okunur; ardından soru,
 * seçili arıza kodu, son okuma bilgisi ve canlı verilerle birlikte Gemini'ye gönderilir.
 */
public class AiChatFragment extends Fragment {

    private FragmentAiChatBinding binding;
    private AiChatViewModel viewModel;
    private ChatAdapter adapter;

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

        viewModel = new ViewModelProvider(requireActivity()).get(AiChatViewModel.class);
        viewModel.syncWithSession();

        LinearLayoutManager layout = new LinearLayoutManager(requireContext());
        layout.setStackFromEnd(true); // son mesaj yazı kutusunun hemen üstünde
        binding.listMessages.setLayoutManager(layout);
        // Adapter kendi kopyasını tutar; ekran arka plandayken gelen değişiklikler güvenle uygulanır.
        adapter = new ChatAdapter();
        binding.listMessages.setAdapter(adapter);

        viewModel.getRevision().observe(getViewLifecycleOwner(), r -> render());
        viewModel.getFailedDraft().observe(getViewLifecycleOwner(), draft -> {
            if (draft == null || binding == null) {
                return;
            }
            if (binding.editMessage.getText() == null || binding.editMessage.getText().length() == 0) {
                binding.editMessage.setText(draft);
            }
            viewModel.consumeFailedDraft();
        });

        binding.btnSend.setOnClickListener(v -> sendMessage());

        // Uzun mesaj alt satıra kaysın ama klavyede satır başı yerine "Gönder" tuşu çıksın.
        binding.editMessage.setRawInputType(
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        binding.editMessage.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendMessage();
                return true;
            }
            return false;
        });
        // Fiziksel klavye / emülatör: Enter gönderir, Shift+Enter alt satıra geçer.
        binding.editMessage.setOnKeyListener((v, keyCode, event) -> {
            boolean enter = keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER;
            if (!enter || event.isShiftPressed()) {
                return false;
            }
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                sendMessage();
            }
            return true;
        });
    }

    private void sendMessage() {
        if (binding == null || viewModel.isBusy()) {
            return;
        }
        String text = binding.editMessage.getText() != null
                ? binding.editMessage.getText().toString().trim() : "";
        if (text.isEmpty()) {
            return;
        }
        binding.editMessage.setText("");
        viewModel.send(text);
    }

    private void render() {
        if (binding == null) {
            return;
        }
        adapter.submit(viewModel.getMessages());
        binding.listMessages.scrollToPosition(adapter.getItemCount() - 1);

        boolean busy = viewModel.isBusy();
        binding.btnSend.setEnabled(!busy);
        binding.btnSend.setAlpha(busy ? 0.5f : 1f);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
