package com.motodiag.ai;

import com.motodiag.ai.model.DtcCode;
import com.motodiag.ai.obd.SppConnectionService;

import java.util.ArrayList;
import java.util.List;

/** Basit süreç içi oturum — feragatname, seçili DTC, bağlantı servisi. */
public final class Session {

    private static final Session INSTANCE = new Session();

    private boolean disclaimerAccepted;
    private boolean permissionsDone;
    private final SppConnectionService spp = new SppConnectionService();
    private final List<DtcCode> lastDtcs = new ArrayList<>();
    private DtcCode selectedDtc;
    private boolean dtcRead;
    private String lastReadSummary;
    private int diagnosticsEpoch;

    private Session() {
    }

    public static Session get() {
        return INSTANCE;
    }

    public boolean isDisclaimerAccepted() {
        return disclaimerAccepted;
    }

    public void setDisclaimerAccepted(boolean disclaimerAccepted) {
        this.disclaimerAccepted = disclaimerAccepted;
    }

    public boolean isPermissionsDone() {
        return permissionsDone;
    }

    public void setPermissionsDone(boolean permissionsDone) {
        this.permissionsDone = permissionsDone;
    }

    public SppConnectionService getSpp() {
        return spp;
    }

    /**
     * Okunan kodları, seçili kodu ve okuma özetini siler. Başka bir cihaza (ya da mock'a)
     * bağlanırken ve bağlantı kesilirken çağrılır; böylece eski / sahte veri yeni bağlantıya taşınmaz.
     */
    public void clearDiagnostics() {
        lastDtcs.clear();
        selectedDtc = null;
        dtcRead = false;
        lastReadSummary = null;
        diagnosticsEpoch++;
    }

    /** Her {@link #clearDiagnostics()} çağrısında artar (ör. AI sohbet geçmişini sıfırlamak için). */
    public int getDiagnosticsEpoch() {
        return diagnosticsEpoch;
    }

    public List<DtcCode> getLastDtcs() {
        return lastDtcs;
    }

    public void setLastDtcs(List<DtcCode> codes) {
        lastDtcs.clear();
        if (codes != null) {
            lastDtcs.addAll(codes);
        }
    }

    /** En az bir kez Mode 03 okuması tamamlandı mı (liste boş olsa bile). */
    public boolean isDtcRead() {
        return dtcRead;
    }

    public void setDtcRead(boolean dtcRead) {
        this.dtcRead = dtcRead;
    }

    public String getLastReadSummary() {
        return lastReadSummary;
    }

    public void setLastReadSummary(String lastReadSummary) {
        this.lastReadSummary = lastReadSummary;
    }

    public DtcCode getSelectedDtc() {
        return selectedDtc;
    }

    public void setSelectedDtc(DtcCode selectedDtc) {
        this.selectedDtc = selectedDtc;
    }
}