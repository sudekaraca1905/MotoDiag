package com.motodiag.ai.ui;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.navigation.Navigation;

import com.motodiag.ai.R;
import com.motodiag.ai.Session;
import com.motodiag.ai.databinding.FragmentDeviceSelectBinding;
import com.motodiag.ai.obd.SppConnectionService;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

public class DeviceSelectFragment extends Fragment {

    private FragmentDeviceSelectBinding binding;
    private final List<String> labels = new ArrayList<>();
    private final List<String> addresses = new ArrayList<>();
    private ArrayAdapter<String> adapter;

    /** Eşleştirme (bond) tamamlanmasını beklediğimiz cihaz; yoksa null. */
    private String pendingBondAddress;
    private boolean receiverRegistered;

    private final ActivityResultLauncher<String[]> scanPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                if (hasScanPermissions()) {
                    startScan();
                } else {
                    toast("Tarama için Bluetooth izni gerekli");
                }
            });

    private final BroadcastReceiver btReceiver = new BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        @Override
        public void onReceive(Context context, Intent intent) {
            if (binding == null || intent == null || intent.getAction() == null) {
                return;
            }
            switch (intent.getAction()) {
                case BluetoothDevice.ACTION_FOUND: {
                    BluetoothDevice d = extractDevice(intent);
                    if (d != null) {
                        upsertDevice(d);
                    }
                    break;
                }
                case BluetoothAdapter.ACTION_DISCOVERY_FINISHED:
                    binding.btnRefresh.setEnabled(true);
                    if (!hasRealDevices()) {
                        toast("Cihaz bulunamadı. Adaptör takılı ve araç kontağı açık mı?");
                    }
                    break;
                case BluetoothDevice.ACTION_BOND_STATE_CHANGED: {
                    BluetoothDevice d = extractDevice(intent);
                    if (d == null || pendingBondAddress == null
                            || !pendingBondAddress.equals(d.getAddress())) {
                        break;
                    }
                    int state = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE,
                            BluetoothDevice.ERROR);
                    if (state == BluetoothDevice.BOND_BONDED) {
                        pendingBondAddress = null;
                        upsertDevice(d);
                        startConnect(d);
                    } else if (state == BluetoothDevice.BOND_NONE) {
                        pendingBondAddress = null;
                        binding.btnConnect.setEnabled(true);
                        toast("Eşleştirme başarısız (PIN: 1234 veya 0000 deneyin)");
                    }
                    break;
                }
                default:
                    break;
            }
        }
    };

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

        IntentFilter filter = new IntentFilter();
        filter.addAction(BluetoothDevice.ACTION_FOUND);
        filter.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
        filter.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) {
            requireContext().registerReceiver(btReceiver, filter, Context.RECEIVER_EXPORTED);
        } else {
            requireContext().registerReceiver(btReceiver, filter);
        }
        receiverRegistered = true;

        binding.btnRefresh.setOnClickListener(v -> {
            loadPaired();
            requestScan();
        });
        binding.btnConnect.setOnClickListener(v -> connectSelected());
        binding.btnSkipMock.setOnClickListener(v -> {
            Session.get().clearDiagnostics();
            Session.get().getSpp().connectStub("ELM327-Mock-V1.5", "00:00:00:00:00:01");
            Navigation.findNavController(v).navigate(R.id.action_device_to_dashboard);
        });

        loadPaired();
        requestScan();
    }

    // ------------------------------------------------------------------ liste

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
                    labels.add("Eşleşmiş cihaz yok — taranıyor veya mock kullanın");
                    addresses.add("");
                } else {
                    for (BluetoothDevice d : bonded) {
                        labels.add(labelFor(d, true));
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

    /** Taramada bulunan / durumu değişen cihazı listeye ekler veya günceller. */
    @SuppressLint("MissingPermission")
    private void upsertDevice(BluetoothDevice d) {
        // Yer tutucu satırları ("Eşleşmiş cihaz yok" vb.) temizle
        boolean removedPlaceholder = false;
        Iterator<String> it = addresses.iterator();
        int i = 0;
        while (it.hasNext()) {
            if (it.next().isEmpty()) {
                it.remove();
                labels.remove(i);
                removedPlaceholder = true;
            } else {
                i++;
            }
        }

        String address = d.getAddress();
        boolean bonded = d.getBondState() == BluetoothDevice.BOND_BONDED;
        String label = labelFor(d, bonded);
        int idx = addresses.indexOf(address);
        if (idx >= 0) {
            labels.set(idx, label);
        } else {
            labels.add(label);
            addresses.add(address);
        }
        adapter.notifyDataSetChanged();
        if (removedPlaceholder || binding.listDevices.getCheckedItemPosition() < 0) {
            binding.listDevices.setItemChecked(0, true);
        }
    }

    @SuppressLint("MissingPermission")
    private String labelFor(BluetoothDevice d, boolean bonded) {
        String name = null;
        try {
            name = d.getName();
        } catch (SecurityException ignored) {
            // izin yoksa adres gösterilir
        }
        if (name == null || name.isEmpty()) {
            name = "Bilinmeyen";
        }
        return name + " (" + d.getAddress() + ")" + (bonded ? "" : " • eşleşmemiş");
    }

    private boolean hasRealDevices() {
        for (String a : addresses) {
            if (!a.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ tarama

    private String[] scanPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return new String[]{
                    Manifest.permission.BLUETOOTH_SCAN,
                    Manifest.permission.BLUETOOTH_CONNECT
            };
        }
        return new String[]{Manifest.permission.ACCESS_FINE_LOCATION};
    }

    private boolean hasScanPermissions() {
        for (String p : scanPermissions()) {
            if (ContextCompat.checkSelfPermission(requireContext(), p)
                    != PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }
        return true;
    }

    private void requestScan() {
        BluetoothAdapter adapterBt = BluetoothAdapter.getDefaultAdapter();
        if (adapterBt == null || !adapterBt.isEnabled()) {
            return;
        }
        if (hasScanPermissions()) {
            startScan();
        } else {
            scanPermissionLauncher.launch(scanPermissions());
        }
    }

    @SuppressLint("MissingPermission")
    private void startScan() {
        BluetoothAdapter adapterBt = BluetoothAdapter.getDefaultAdapter();
        if (adapterBt == null || !adapterBt.isEnabled() || binding == null) {
            return;
        }
        // Android 11 ve altında konum servisi kapalıysa tarama sonuç döndürmez
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            LocationManager lm = (LocationManager) requireContext()
                    .getSystemService(Context.LOCATION_SERVICE);
            boolean on = lm != null && (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
                    || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER));
            if (!on) {
                toast("Tarama için telefonun Konum özelliğini açın");
            }
        }
        try {
            if (adapterBt.isDiscovering()) {
                adapterBt.cancelDiscovery();
            }
            if (adapterBt.startDiscovery()) {
                binding.btnRefresh.setEnabled(false);
                toast("Cihazlar taranıyor…");
            } else {
                toast("Tarama başlatılamadı");
            }
        } catch (SecurityException e) {
            toast("Tarama için Bluetooth izni gerekli");
        }
    }

    // ------------------------------------------------------------------ bağlantı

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
        BluetoothDevice device;
        try {
            device = adapterBt.getRemoteDevice(address);
        } catch (IllegalArgumentException e) {
            toast(e.getMessage());
            return;
        }

        try {
            if (adapterBt.isDiscovering()) {
                adapterBt.cancelDiscovery(); // tarama bağlantıyı yavaşlatır / bozar
            }
            if (device.getBondState() == BluetoothDevice.BOND_BONDED) {
                startConnect(device);
            } else {
                // Eşleşmemiş: önce uygulama içinden eşleştir (sistem PIN penceresi açılır)
                pendingBondAddress = address;
                binding.btnConnect.setEnabled(false);
                toast("Eşleştiriliyor… PIN istenirse 1234 veya 0000");
                if (!device.createBond()) {
                    pendingBondAddress = null;
                    binding.btnConnect.setEnabled(true);
                    toast("Eşleştirme başlatılamadı");
                }
            }
        } catch (SecurityException e) {
            pendingBondAddress = null;
            binding.btnConnect.setEnabled(true);
            toast("Bluetooth izni gerekli");
        }
    }

    @SuppressLint("MissingPermission")
    private void startConnect(BluetoothDevice device) {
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
        Session.get().clearDiagnostics();
        spp.connect(device);
    }

    // ------------------------------------------------------------------ yardımcılar

    @SuppressWarnings("deprecation")
    private BluetoothDevice extractDevice(Intent intent) {
        if (Build.VERSION.SDK_INT >= 33) {
            return intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice.class);
        }
        return intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
    }

    private void toast(String msg) {
        if (isAdded() && msg != null) {
            Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show();
        }
    }

    @SuppressLint("MissingPermission")
    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (receiverRegistered) {
            try {
                requireContext().unregisterReceiver(btReceiver);
            } catch (IllegalArgumentException ignored) {
                // zaten kayıtlı değil
            }
            receiverRegistered = false;
        }
        try {
            BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
            if (a != null && a.isDiscovering()) {
                a.cancelDiscovery();
            }
        } catch (SecurityException ignored) {
            // izin yoksa zaten tarama yok
        }
        Session.get().getSpp().setCallback(null);
        binding = null;
    }
}
