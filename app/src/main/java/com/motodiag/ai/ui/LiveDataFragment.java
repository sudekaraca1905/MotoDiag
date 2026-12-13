package com.motodiag.ai.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.motodiag.ai.R;
import com.motodiag.ai.Session;
import com.motodiag.ai.databinding.FragmentLiveDataBinding;
import com.motodiag.ai.obd.AtCommandQueue;
import com.motodiag.ai.obd.PidParser;
import com.motodiag.ai.obd.SppConnectionService;

import java.util.Locale;

/**
 * Canlı veri: PID'leri döngüyle sorar (Mode 01). Her tur bittikten sonra bir sonrakini başlatır,
 * böylece yavaş adaptörde komut kuyruğu şişmez.
 */
public class LiveDataFragment extends Fragment {

    private static final int[] PIDS = {
            PidParser.RPM, PidParser.SPEED, PidParser.COOLANT, PidParser.THROTTLE,
            PidParser.LOAD, PidParser.MAP, PidParser.IAT, PidParser.TIMING
    };
    private static final long CYCLE_DELAY_MS = 150;

    private FragmentLiveDataBinding binding;
    private volatile boolean running;
    /** Her başlatma / durdurmada artar; eski döngünün gecikmiş yanıtları böylece yok sayılır. */
    private volatile int generation;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentLiveDataBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        binding.btnLiveToggle.setOnClickListener(v -> {
            if (running) {
                stop(R.string.live_stopped);
            } else {
                start();
            }
        });
        start();
    }

    private void start() {
        SppConnectionService spp = Session.get().getSpp();
        if (!spp.isConnected()) {
            binding.txtLiveStatus.setText(R.string.status_disconnected);
            return;
        }
        running = true;
        generation++;
        binding.btnLiveToggle.setText(R.string.live_stop);
        binding.txtLiveStatus.setText(R.string.live_reading);
        pollCycle(generation);
    }

    private void stop(int statusRes) {
        running = false;
        generation++;
        if (binding != null) {
            binding.btnLiveToggle.setText(R.string.live_start);
            binding.txtLiveStatus.setText(statusRes);
        }
    }

    /** UI thread'inde çağrılır. */
    private void pollCycle(int gen) {
        if (!isCurrent(gen) || binding == null) {
            return;
        }
        AtCommandQueue queue = Session.get().getSpp().getCommandQueue();
        for (final int pid : PIDS) {
            queue.enqueue(String.format(Locale.US, "01%02X", pid),
                    resp -> onPid(gen, pid, resp), () -> isCurrent(gen));
        }
        // turun son komutu: ardından yeni tur planlanır
        queue.enqueue("ATRV", resp -> onVoltage(gen, resp), () -> isCurrent(gen));
    }

    private boolean isCurrent(int gen) {
        return running && gen == generation;
    }

    /** Arka plan thread'i. */
    private void onPid(int gen, int pid, String resp) {
        if (!isCurrent(gen)) {
            return;
        }
        if (isConnectionLost(resp)) {
            postToUi(() -> stop(R.string.live_lost));
            return;
        }
        final String text = PidParser.format(pid, PidParser.data(resp, pid));
        postToUi(() -> setValue(pid, text));
    }

    /** Arka plan thread'i. */
    private void onVoltage(int gen, String resp) {
        if (!isCurrent(gen)) {
            return;
        }
        if (isConnectionLost(resp)) {
            postToUi(() -> stop(R.string.live_lost));
            return;
        }
        final String text = PidParser.formatVoltage(resp);
        postToUi(() -> {
            if (binding != null) {
                binding.valVolt.setText(text != null ? text : "—");
            }
        });
        FragmentLiveDataBinding b = binding;
        if (b != null) {
            b.getRoot().postDelayed(() -> pollCycle(gen), CYCLE_DELAY_MS);
        }
    }

    private static boolean isConnectionLost(String resp) {
        return "NOT CONNECTED".equals(resp) || "ERROR".equals(resp);
    }

    private void postToUi(Runnable r) {
        FragmentLiveDataBinding b = binding;
        if (b != null) {
            b.getRoot().post(() -> {
                if (binding != null) {
                    r.run();
                }
            });
        }
    }

    private void setValue(int pid, String text) {
        TextView tv;
        switch (pid) {
            case PidParser.RPM:
                tv = binding.valRpm;
                break;
            case PidParser.SPEED:
                tv = binding.valSpeed;
                break;
            case PidParser.COOLANT:
                tv = binding.valCoolant;
                break;
            case PidParser.THROTTLE:
                tv = binding.valThrottle;
                break;
            case PidParser.LOAD:
                tv = binding.valLoad;
                break;
            case PidParser.MAP:
                tv = binding.valMap;
                break;
            case PidParser.IAT:
                tv = binding.valIat;
                break;
            case PidParser.TIMING:
                tv = binding.valTiming;
                break;
            default:
                return;
        }
        tv.setText(text != null ? text : "—");
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        running = false;
        binding = null;
    }
}
