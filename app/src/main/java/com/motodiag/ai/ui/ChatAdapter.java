package com.motodiag.ai.ui;

import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.StyleSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.motodiag.ai.R;

import java.util.ArrayList;
import java.util.List;

/** Mesajları balon olarak çizer: kullanıcı sağda, asistan solda. */
class ChatAdapter extends RecyclerView.Adapter<ChatAdapter.Holder> {

    /** Balon en fazla liste genişliğinin bu kadarı olur. */
    private static final float MAX_WIDTH_RATIO = 0.82f;

    private final List<ChatMessage> items = new ArrayList<>();

    static class Holder extends RecyclerView.ViewHolder {
        final TextView text;

        Holder(View itemView) {
            super(itemView);
            text = itemView.findViewById(R.id.txtBubble);
        }
    }

    void submit(List<ChatMessage> messages) {
        items.clear();
        items.addAll(messages);
        notifyDataSetChanged();
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    @Override
    public int getItemViewType(int position) {
        return items.get(position).type == ChatMessage.Type.USER
                ? R.layout.item_chat_user : R.layout.item_chat_bot;
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        Holder h = new Holder(LayoutInflater.from(parent.getContext()).inflate(viewType, parent, false));
        if (parent.getMeasuredWidth() > 0) {
            h.text.setMaxWidth((int) (parent.getMeasuredWidth() * MAX_WIDTH_RATIO));
        }
        return h;
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        ChatMessage m = items.get(position);
        holder.text.setText(withBold(m.text));
        holder.text.setAlpha(m.type == ChatMessage.Type.TYPING ? 0.6f : 1f);
        if (m.type != ChatMessage.Type.USER) {
            holder.text.setBackgroundResource(m.type == ChatMessage.Type.ERROR
                    ? R.drawable.bg_bubble_error : R.drawable.bg_bubble_bot);
        }
    }

    /** **kalın** işaretlerini gerçek kalın yazıya çevirir. */
    private static CharSequence withBold(String text) {
        String[] parts = text.split("\\*\\*", -1);
        SpannableStringBuilder out = new SpannableStringBuilder();
        for (int i = 0; i < parts.length; i++) {
            int start = out.length();
            out.append(parts[i]);
            // tek numaralı parçalar iki ** arasında kalır (kapanışı olmayan hariç)
            if (i % 2 == 1 && i < parts.length - 1) {
                out.setSpan(new StyleSpan(Typeface.BOLD), start, out.length(),
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        return out;
    }
}
