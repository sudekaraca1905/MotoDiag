package com.motodiag.ai.ui;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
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
import com.motodiag.ai.databinding.FragmentPermissionsBinding;

public class PermissionsFragment extends Fragment {

    private FragmentPermissionsBinding binding;
    private final ActivityResultLauncher<String[]> permissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                updateStatus();
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentPermissionsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        binding.btnRequestPermissions.setOnClickListener(v -> requestNeeded());
        View.OnClickListener checkClick = v -> {
            if (!hasAll()) {
                requestNeeded();
            }
            updateStatus(); // işareti gerçek izin durumuna geri çek
        };
        binding.chkBluetooth.setOnClickListener(checkClick);
        binding.chkLocation.setOnClickListener(checkClick);
        binding.btnContinue.setOnClickListener(v -> {
            if (!Session.get().isDisclaimerAccepted()) {
                Toast.makeText(requireContext(), R.string.disclaimer_required, Toast.LENGTH_SHORT).show();
                Navigation.findNavController(v).navigate(R.id.action_permissions_to_disclaimer);
                return;
            }
            Session.get().setPermissionsDone(true);
            Navigation.findNavController(v).navigate(R.id.action_permissions_to_device);
        });
        binding.btnDisclaimer.setOnClickListener(v ->
                Navigation.findNavController(v).navigate(R.id.action_permissions_to_disclaimer));
        updateStatus();
    }

    private void requestNeeded() {
        permissionLauncher.launch(neededPermissions());
    }

    private String[] neededPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return new String[]{
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.BLUETOOTH_SCAN
            };
        }
        return new String[]{
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.BLUETOOTH,
                Manifest.permission.BLUETOOTH_ADMIN
        };
    }

    private void updateStatus() {
        boolean ok = hasAll();
        binding.txtPermissionStatus.setText(ok
                ? getString(R.string.permissions_granted)
                : getString(R.string.permissions_needed));
        // "Devam" izinsiz de açık kalır: mock mod Bluetooth izni istemez.

        boolean s = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S;
        // Android 12+: BLUETOOTH_CONNECT + SCAN; eski sürümlerde BLUETOOTH izinleri normal izindir (otomatik verilir)
        binding.chkBluetooth.setChecked(!s || (granted(Manifest.permission.BLUETOOTH_CONNECT)
                && granted(Manifest.permission.BLUETOOTH_SCAN)));
        // Konum yalnızca Android 11 ve altında Bluetooth Classic taraması için gerekir
        if (s) {
            binding.chkLocation.setChecked(true);
            binding.chkLocation.setEnabled(false);
        } else {
            binding.chkLocation.setChecked(granted(Manifest.permission.ACCESS_FINE_LOCATION));
        }
    }

    private boolean granted(String permission) {
        return ContextCompat.checkSelfPermission(requireContext(), permission)
                == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (binding != null) {
            updateStatus(); // kullanıcı izni ayarlardan verip dönmüş olabilir
        }
    }

    private boolean hasAll() {
        for (String p : neededPermissions()) {
            if (ContextCompat.checkSelfPermission(requireContext(), p)
                    != PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}