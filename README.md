# MotoDiag AI (Android / Java)

Motorsiklet OBD (ELM327 Bluetooth SPP) arıza kodu okuma + mock AI sohbet iskeleti — Sprint A.

## Android Studio ile açma

**Android Studio → File → Open → `C:\Users\user\Projects\MotoDiag`** klasörünü seçin; Gradle sync tamamlanınca Run.

## İçerik (Sprint A)

- Tek modül `:app`, Java, `minSdk 26`, paket `com.motodiag.ai`
- 6 wireframe ekranı + DTC detay fragment
- Mock DTC listesi; SPP / AT komut kuyruğu stub (ELM327 V1.5)
- Türkçe `strings.xml`

## Notlar

- Gerçek Mode 03 parse ve canlı SPP henüz yok; bağlantı sonrası mock liste fallback kullanılır.
- AI sohbet yer tutucu yanıtlar döner.