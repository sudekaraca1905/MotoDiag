package com.motodiag.ai;

import android.os.Bundle;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;
import androidx.navigation.ui.NavigationUI;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.IOException;

import com.motodiag.ai.data.DtcDictionary;
import com.motodiag.ai.databinding.ActivityMainBinding;
import com.motodiag.ai.obd.ObdLogger;
import com.motodiag.ai.obd.ReadHistory;
import com.motodiag.ai.obd.SppConnectionService;

public class MainActivity extends AppCompatActivity {

    private ActivityMainBinding binding;
    private androidx.appcompat.app.AlertDialog lostDialog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ObdLogger.get().init(getApplicationContext());
        loadDtcDictionary();
        ReadHistory.init(this);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        setSupportActionBar(binding.toolbar);

        NavHostFragment host = (NavHostFragment) getSupportFragmentManager()
                .findFragmentById(R.id.nav_host);
        if (host != null) {
            NavController nav = host.getNavController();
            NavigationUI.setupActionBarWithNavController(this, nav);
        }

        // Kurulmuş bağlantı beklenmedik şekilde koparsa, hangi ekranda olunursa olunsun uyar.
        Session.get().getSpp().setLostListener(reason ->
                runOnUiThread(() -> showLostDialog(reason)));
    }

    private void loadDtcDictionary() {
        try {
            DtcDictionary.loadEnglish(getAssets().open(DtcDictionary.ASSET_NAME));
        } catch (IOException e) {
            ObdLogger.get().log("!!", "Kod sözlüğü yüklenemedi: " + e.getMessage());
        }
    }

    private void showLostDialog(String reason) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        if (lostDialog != null && lostDialog.isShowing()) {
            lostDialog.dismiss();
        }
        final SppConnectionService spp = Session.get().getSpp();
        MaterialAlertDialogBuilder b = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.conn_lost_title)
                .setMessage(getString(R.string.conn_lost_message,
                        reason != null ? reason : "?"))
                .setNegativeButton(R.string.conn_close, null)
                .setNeutralButton(R.string.conn_choose_device, (d, w) -> goToDeviceSelect());
        if (spp.canReconnect()) {
            b.setPositiveButton(R.string.conn_reconnect, (d, w) -> reconnect());
        }
        lostDialog = b.show();
    }

    private void reconnect() {
        final SppConnectionService spp = Session.get().getSpp();
        Toast.makeText(this, R.string.conn_reconnecting, Toast.LENGTH_SHORT).show();
        spp.setCallback((state, detail) -> runOnUiThread(() -> {
            if (state == SppConnectionService.State.CONNECTED) {
                spp.setCallback(null);
                Toast.makeText(this, R.string.conn_reconnected, Toast.LENGTH_SHORT).show();
            } else if (state == SppConnectionService.State.FAILED) {
                spp.setCallback(null);
                showLostDialog(detail); // tekrar dene / cihaz seç seçeneği
            }
        }));
        spp.reconnect();
    }

    private void goToDeviceSelect() {
        NavHostFragment host = (NavHostFragment) getSupportFragmentManager()
                .findFragmentById(R.id.nav_host);
        if (host != null) {
            host.getNavController().popBackStack(R.id.deviceSelectFragment, false);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        Session.get().getSpp().setLostListener(null);
        if (lostDialog != null && lostDialog.isShowing()) {
            lostDialog.dismiss();
        }
    }

    @Override
    public boolean onSupportNavigateUp() {
        NavHostFragment host = (NavHostFragment) getSupportFragmentManager()
                .findFragmentById(R.id.nav_host);
        if (host != null) {
            return host.getNavController().navigateUp() || super.onSupportNavigateUp();
        }
        return super.onSupportNavigateUp();
    }
}