package com.motodiag.ai.ui;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.Navigation;

import com.motodiag.ai.R;
import com.motodiag.ai.Session;
import com.motodiag.ai.databinding.FragmentDeviceSelectBinding;
import com.motodiag.ai.obd.SppConnectionService;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class DeviceSelectFragment extends Fragment {

    private FragmentDeviceSelectBinding binding;
    private final List<String> labels = new ArrayList<>();
    private final List<String> addresses = new ArrayList<>();
    private ArrayAdapter<String> adapter;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentDeviceSelectBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        adapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_list_item_single_choice, labels);
        binding.listDevices.setAdapter(adapter);
        binding.listDevices.setChoiceMode(android.widget.ListView.CHOICE_MODE_SINGLE);

        binding.btnRefresh.setOnClickListener(v -> loadPaired());
        binding.btnConnect.setOnClickListener(v -> connectSelected());
        binding.btnSkipMock.setOnClickListener(v -> {
            Session.get().getSpp().connectStub("ELM327-Mock-V1.5", "00:00:00:00:00:01");
            Navigation.findNavController(v).navigate(R.id.action_device_to_dashboard);
        });

        loadPaired();
    }

    @SuppressLint("MissingPermission")
    private void loadPaired() {
        labels.clear();
        addresses.clear();
        BluetoothAdapter adapterBt = BluetoothAdapter.getDefaultAdapter();
        if (adapterBt == null) {
            labels.add("Bluetooth yok — mock kullanın");
            addresses.add("");
        } else if (!adapterBt.isEnabled()) {
            labels.add("Bluetooth kapalı — mock kullanın");
            addresses.add("");
        } else {
            try {
                Set<BluetoothDevice> bonded = adapterBt.getBondedDevices();
                if (bonded == null || bonded.isEmpty()) {
                    labels.add("Eşleşmiş cihaz yok — mock kullanın");
                    addresses.add("");
                } else {
                    for (BluetoothDevice d : bonded) {
                        String name = d.getName() != null ? d.getName() : "Bilinmeyen";
                        labels.add(name + " (" + d.getAddress() + ")");
                        addresses.add(d.getAddress());
                    }
                }
            } catch (SecurityException e) {
                labels.add("İzin gerekli — mock kullanın");
                addresses.add("");
            }
        }
        adapter.notifyDataSetChanged();
        if (!labels.isEmpty()) {
            binding.listDevices.setItemChecked(0, true);
        }
    }

    @SuppressLint("MissingPermission")
    private void connectSelected() {
        int idx = binding.listDevices.getCheckedItemPosition();
        if (idx < 0 || idx >= addresses.size() || addresses.get(idx).isEmpty()) {
            Toast.makeText(requireContext(), R.string.select_device_hint, Toast.LENGTH_SHORT).show();
            return;
        }
        String address = addresses.get(idx);
        BluetoothAdapter adapterBt = BluetoothAdapter.getDefaultAdapter();
        if (adapterBt == null) {
            return;
        }
        final SppConnectionService spp = Session.get().getSpp();
        binding.btnConnect.setEnabled(false);
        spp.setCallback((state, detail) -> {
            Activity act = getActivity();
            if (act == null) {
                return;
            }
            act.runOnUiThread(() -> {
                if (binding == null) {
                    return;
                }
                if (state == SppConnectionService.State.CONNECTED) {
                    spp.setCallback(null);
                    Navigation.findNavController(binding.getRoot())
                            .navigate(R.id.action_device_to_dashboard);
                } else if (state == SppConnectionService.State.FAILED) {
                    spp.setCallback(null);
                    binding.btnConnect.setEnabled(true);
                    Toast.makeText(requireContext(), detail, Toast.LENGTH_LONG).show();
                } else if (state == SppConnectionService.State.CONNECTING) {
                    Toast.makeText(requireContext(), detail, Toast.LENGTH_SHORT).show();
                }
            });
        });
        try {
            spp.connect(adapterBt.getRemoteDevice(address));
        } catch (IllegalArgumentException e) {
            spp.setCallback(null);
            binding.btnConnect.setEnabled(true);
            Toast.makeText(requireContext(), e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        Session.get().getSpp().setCallback(null);
        binding = null;
    }
}