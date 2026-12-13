package com.motodiag.ai.ui;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;
import androidx.fragment.app.Fragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import com.motodiag.ai.R;
import com.motodiag.ai.Session;
import com.motodiag.ai.databinding.FragmentObdTestBinding;
import com.motodiag.ai.obd.ObdLogger;
import com.motodiag.ai.obd.SppConnectionService;

import java.io.File;

/** Komut gönder, test sekansını çalıştır, logu paylaş. */
public class ObdTestFragment extends Fragment {

    private FragmentObdTestBinding binding;

    private final ObdLogger.Listener logListener = line -> {
        FragmentObdTestBinding b = binding;
        if (b == null) {
            return;
        }
        b.getRoot().post(() -> {
            if (binding != null) {
                appendLine(line);
            }
        });
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentObdTestBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        SppConnectionService spp = Session.get().getSpp();
        if (spp.isConnected()) {
            String mode = spp.isMock() ? " (mock)" : "";
            binding.txtTestStatus.setText(getString(R.string.status_connected, spp.getDeviceName()) + mode);
        } else {
            binding.txtTestStatus.setText(R.string.status_disconnected);
        }

        binding.txtLog.setText(ObdLogger.get().dump());
        scrollToEnd();
        ObdLogger.get().setListener(logListener);

        binding.btnSendCmd.setOnClickListener(v -> {
            String cmd = binding.editCmd.getText() != null
                    ? binding.editCmd.getText().toString().trim() : "";
            if (cmd.isEmpty()) {
                return;
            }
            // Mode 04 arıza kayıtlarını siler; yanlışlıkla gönderilmesin.
            if (cmd.replace(" ", "").startsWith("04")) {
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle(R.string.clear_codes_title)
                        .setMessage(R.string.clear_codes_message)
                        .setNegativeButton(R.string.clear_codes_cancel, null)
                        .setPositiveButton(R.string.clear_codes_send, (d, w) -> send(cmd))
                        .show();
                return;
            }
            send(cmd);
        });

        binding.btnRunTest.setOnClickListener(v -> {
            if (!spp.isConnected()) {
                Toast.makeText(requireContext(), R.string.status_disconnected, Toast.LENGTH_SHORT).show();
                return;
            }
            ObdLogger.get().log("##", "Test sekansı başlatıldı");
            spp.getCommandQueue().enqueueTestSequence();
        });

        binding.btnShareLog.setOnClickListener(v -> shareLog());

        binding.btnClearLog.setOnClickListener(v -> {
            ObdLogger.get().clear();
            binding.txtLog.setText(ObdLogger.get().dump());
        });
    }

    private void send(String cmd) {
        Session.get().getSpp().getCommandQueue().enqueue(cmd);
        if (binding != null) {
            binding.editCmd.setText("");
        }
    }

    private void appendLine(String line) {
        binding.txtLog.append(line + "\n");
        scrollToEnd();
    }

    private void scrollToEnd() {
        binding.scrollLog.post(() -> {
            if (binding != null) {
                binding.scrollLog.fullScroll(View.FOCUS_DOWN);
            }
        });
    }

    private void shareLog() {
        File f = ObdLogger.get().getFile();
        if (f == null || !f.exists()) {
            Toast.makeText(requireContext(), R.string.log_no_file, Toast.LENGTH_SHORT).show();
            return;
        }
        Uri uri = FileProvider.getUriForFile(requireContext(),
                requireContext().getPackageName() + ".fileprovider", f);
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_STREAM, uri);
        send.putExtra(Intent.EXTRA_SUBJECT, f.getName());
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(send, getString(R.string.btn_share_log)));
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        ObdLogger.get().setListener(null);
        binding = null;
    }
}
