# MotoDiag AI (Android / Java)

Motorsiklet OBD (ELM327 Bluetooth SPP) arıza kodu okuma + mock AI sohbet iskeleti — Sprint A.

## Android Studio ile açma

**Android Studio → File → Open → `C:\Users\user\Projects\MotoDiag`** klasörünü seçin; Gradle sync tamamlanınca Run.

## İçerik (Sprint A)

- Tek modül `:app`, Java, `minSdk 26`, paket `com.motodiag.ai`
- 6 wireframe ekranı + DTC detay fragment
- Mock DTC listesi; SPP / AT komut kuyruğu stub (ELM327 V1.5)
- Türkçe `strings.xml`

## Sprint B (başlangıç)

- Gerçek SPP (RFCOMM) bağlantısı: `obd/SppConnectionService`, komutlar `obd/AtCommandQueue` ile sırayla gider
- Dashboard → **Test / Log**: elle komut, test sekansı (ATZ…03), log paylaşma
- Loglar `files/logs/motodiag_log_*.txt` altında; "Logu paylaş" ile telefondan gönderilir

## Notlar

- Mode 03 parse henüz yok; DTC listesi hâlâ mock (komut gerçek gider, yanıt loga yazılır).
- AI sohbet yer tutucu yanıtlar döner.