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
import com.motodiag.ai.databinding.FragmentAiChatBinding;
import com.motodiag.ai.model.DtcCode;

import java.util.ArrayList;
import java.util.List;

public class AiChatFragment extends Fragment {

    private FragmentAiChatBinding binding;
    private final List<String> messages = new ArrayList<>();
    private ArrayAdapter<String> adapter;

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
        String context = dtc != null
                ? getString(R.string.chat_context, dtc.getCode())
                : getString(R.string.chat_context_none);
        binding.txtContext.setText(context);

        adapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_list_item_1, messages);
        binding.listMessages.setAdapter(adapter);

        if (messages.isEmpty()) {
            messages.add(getString(R.string.chat_bot_hello));
            adapter.notifyDataSetChanged();
        }

        binding.btnSend.setOnClickListener(v -> {
            String text = binding.editMessage.getText() != null
                    ? binding.editMessage.getText().toString().trim() : "";
            if (text.isEmpty()) {
                return;
            }
            messages.add(getString(R.string.chat_you, text));
            messages.add(placeholderReply(text, dtc));
            adapter.notifyDataSetChanged();
            binding.editMessage.setText("");
            binding.listMessages.smoothScrollToPosition(messages.size() - 1);
        });
    }

    private String placeholderReply(String userText, DtcCode dtc) {
        String code = dtc != null ? dtc.getCode() : "genel";
        return getString(R.string.chat_bot_placeholder, code, userText);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}