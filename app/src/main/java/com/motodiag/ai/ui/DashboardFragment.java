package com.motodiag.ai.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.Navigation;

import com.motodiag.ai.R;
import com.motodiag.ai.Session;
import com.motodiag.ai.data.MockDtcRepository;
import com.motodiag.ai.databinding.FragmentDashboardBinding;
import com.motodiag.ai.obd.DtcReader;
import com.motodiag.ai.obd.SppConnectionService;

public class DashboardFragment extends Fragment {

    private FragmentDashboardBinding binding;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentDashboardBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        refreshStatus();
        Session.get().getSpp().getStateLive().observe(getViewLifecycleOwner(), st -> refreshStatus());
        String summary = Session.get().getLastReadSummary();
        if (summary != null) {
            binding.txtLastRead.setText(summary);
        }
        binding.btnReadCodes.setOnClickListener(v -> readCodes());
        binding.btnDisconnect.setOnClickListener(v -> {
            Session.get().getSpp().disconnect();
            Session.get().clearDiagnostics();
            refreshStatus();
            Navigation.findNavController(v).navigate(R.id.action_dashboard_to_device);
        });
        binding.btnOpenChat.setOnClickListener(v -> {
            // Ana panelden açılan sohbette tek bir kod seçili olmasın;
            // AI yine son okumadaki tüm kodları bağlam olarak görür.
            Session.get().setSelectedDtc(null);
            Navigation.findNavController(v).navigate(R.id.action_dashboard_to_chat);
        });
        binding.btnOpenLive.setOnClickListener(v ->
                Navigation.findNavController(v).navigate(R.id.action_dashboard_to_live));
        binding.btnOpenTest.setOnClickListener(v ->
                Navigation.findNavController(v).navigate(R.id.action_dashboard_to_test));
    }

    private void readCodes() {
        Session session = Session.get();
        SppConnectionService spp = session.getSpp();
        if (spp.isMock()) {
            // Mock mod: UI geliştirmek için örnek liste
            DtcReader.record(MockDtcRepository.sampleCodes(), true);
            Navigation.findNavController(binding.getRoot()).navigate(R.id.action_dashboard_to_dtc_list);
            return;
        }
        if (!spp.isConnected()) {
            Toast.makeText(requireContext(), R.string.status_disconnected, Toast.LENGTH_SHORT).show();
            return;
        }
        binding.btnReadCodes.setEnabled(false);
        DtcReader.read(spp, result -> {
            FragmentDashboardBinding b = binding;
            if (b == null) {
                return;
            }
            b.getRoot().post(() -> {
                if (binding == null) {
                    return;
                }
                binding.btnReadCodes.setEnabled(true);
                if (result.ok) {
                    String summary = Session.get().getLastReadSummary();
                    if (summary != null) {
                        binding.txtLastRead.setText(summary);
                    }
                    Navigation.findNavController(binding.getRoot())
                            .navigate(R.id.action_dashboard_to_dtc_list);
                } else {
                    Toast.makeText(requireContext(),
                            getString(R.string.dtc_read_failed, result.error), Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    private void refreshStatus() {
        SppConnectionService spp = Session.get().getSpp();
        if (spp.isConnected()) {
            binding.txtConnectionStatus.setText(
                    getString(R.string.status_connected, spp.getDeviceName())
                            + (spp.isMock() ? " (mock)" : ""));
        } else if (spp.getState() == SppConnectionService.State.FAILED) {
            binding.txtConnectionStatus.setText(R.string.status_lost);
        } else {
            binding.txtConnectionStatus.setText(R.string.status_disconnected);
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
