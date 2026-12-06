package com.motodiag.ai.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.Navigation;

import com.motodiag.ai.R;
import com.motodiag.ai.Session;
import com.motodiag.ai.data.MockDtcRepository;
import com.motodiag.ai.databinding.FragmentDashboardBinding;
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
        binding.btnReadCodes.setOnClickListener(v -> {
            Session session = Session.get();
            // Mode 03 komutu (gerçek veya mock) kuyruğa girer, yanıt loga düşer; parse henüz yok → mock liste
            session.getSpp().getCommandQueue().enqueueReadDtcs();
            session.setLastDtcs(MockDtcRepository.sampleCodes());
            Navigation.findNavController(v).navigate(R.id.action_dashboard_to_dtc_list);
        });
        binding.btnDisconnect.setOnClickListener(v -> {
            Session.get().getSpp().disconnect();
            refreshStatus();
            Navigation.findNavController(v).navigate(R.id.action_dashboard_to_device);
        });
        binding.btnOpenChat.setOnClickListener(v ->
                Navigation.findNavController(v).navigate(R.id.action_dashboard_to_chat));
        binding.btnOpenTest.setOnClickListener(v ->
                Navigation.findNavController(v).navigate(R.id.action_dashboard_to_test));
    }

    private void refreshStatus() {
        SppConnectionService spp = Session.get().getSpp();
        if (spp.isConnected()) {
            binding.txtConnectionStatus.setText(
                    getString(R.string.status_connected, spp.getDeviceName()));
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