# MotoDiag AI (Android / Java)

Motosiklet OBD-II arıza kodlarını (DTC) ELM327 Bluetooth adaptörüyle okuyan, canlı veri gösteren ve AI sohbet arayüzü sunan Android uygulaması. KTO Karatay İleri Araştırma Konuları dersi grup projesi.

## Durum

| Özellik | Durum |
|---|---|
| Bluetooth Classic SPP (RFCOMM) bağlantısı, ELM327 V1.5 | Çalışıyor, gerçek cihazda denendi |
| AT komut kuyruğu ve başlatma sekansı (ATZ, ATE0, ATL0, ATH0, ATSP0) | Çalışıyor |
| Mode 03 arıza kodu okuma ve çözme | Çalışıyor (CAN, çok çerçeveli CAN, eski protokol formatı) |
| Canlı veri (Mode 01): devir, hız, soğutma suyu, gaz kelebeği, motor yükü, MAP, emme havası, ateşleme avansı, akü voltajı | Çalışıyor |
| Bağlantı kopma algılama, uyarı ve yeniden bağlanma | Eklendi, gerçek cihazda denenmedi |
| Test / Log ekranı: elle komut, test sekansı, log paylaşma | Çalışıyor |
| DTC açıklama sözlüğü | Küçük (17 genel OBD-II kodu); üreticiye özel kodlar yok |
| AI sohbet | Yer tutucu yanıt veriyor, gerçek AI bağlı değil |
| Mock mod (araç / adaptör yokken arayüz geliştirme) | Çalışıyor |

Gerçek motosiklette alınan loglarda protokol ISO 15765-4 (CAN 11 bit, 500 kbps) çıktı. Arıza kodu bulunmayan bir motorda `03` yanıtı `43 00` döndü. Gerçek bir arıza koduyla henüz denenmedi; parse örnek yanıtlarla test edildi.

## Çalıştırma

1. Android Studio → File → Open → proje klasörünü seç, Gradle sync tamamlansın.
2. Gerçek bağlantı için fiziksel telefon gerekir (emülatörde Bluetooth çalışmaz): telefonda geliştirici seçenekleri ve USB hata ayıklamayı aç, USB ile bağla, Run.
3. ELM327'yi önce telefonun Bluetooth ayarlarından eşleştir (şifre genelde 1234 veya 0000).
4. Uygulamada izinleri ver, cihazı seç, Bağlan. Araç yokken "Mock ile devam" kullanılabilir.

## Ekranlar

Açılış / izinler → Feragatname → Cihaz seçimi → Ana panel → (Arıza kodu listesi → Kod detayı → AI sohbet) / Canlı veri / Test ve log.

Ana panelde en altta, açık kırmızı çerçeveli **Bağlantıyı kes** butonu var.

## Test ve log

Ana panel → Test / Log:

- Komut kutusundan elle komut gönderilir (örn. `0100`, `03`).
- **Test sekansını çalıştır**: ATZ, ATE0, ATL0, ATH0, ATSP0, ATRV, 0100, ATDP, 0101, 03.
- Her satır `saat >> komut` / `saat << yanıt` biçiminde loglanır. Dosya `files/logs/motodiag_log_*.txt` altındadır.
- **Logu paylaş** Android paylaşım menüsünü açar (dosya izni gerekmez).

## Proje yapısı

Tek modül `:app`, paket `com.motodiag.ai`, minSdk 26, Java 11, ViewBinding, Navigation.

- `obd/SppConnectionService`: RFCOMM bağlantısı, komut gönderme ve yanıt okuma (`>` istemine kadar). Tüm işler tek bir arka plan thread'inde sırayla yapılır. Mock mod, bağlantı kopma algılama ve 5 saniyede bir `ATRV` ile bağlantı kontrolü (heartbeat) burada.
- `obd/AtCommandQueue`: komut kuyruğu, yanıt handler'ları, başlatma ve test sekansları.
- `obd/DtcParser`: Mode 03 yanıtını çözer (saf Java).
- `obd/PidParser`: Mode 01 yanıtlarını çözer ve biçimler (saf Java).
- `obd/DtcReader`: Mode 03'ü gönderir, sonucu `Session`'a yazar, "Son okuma" özetini üretir.
- `obd/ObdLogger`: bellek ve dosya logu.
- `data/DtcDictionary`, `data/MockDtcRepository`: kod açıklamaları ve mock örnek veri.
- `ui/`: ekranlar (fragment'lar).
- `Session`: süreç içi oturum durumu (feragatname, bağlantı servisi, son okunan kodlar).

## Bilinen sınırlar

- Canlı veri turu her seferinde 9 komut gönderir; adaptöre ve ECU'ya bağlı olarak tur yaklaşık bir saniye sürebilir.
- ECU'nun desteklemediği PID'ler ekranda `—` olarak görünür.
- Bağlantı koparsa uygulama uyarı gösterir; yeniden bağlanma kullanıcı onayıyla yapılır (otomatik değil).
- Mode 03 dışında Mode 07 (bekleyen kodlar) ve Mode 04 (kod silme) yok.

## Yapılacaklar

- Gerçek AI sohbet entegrasyonu (arıza kodu bağlamıyla).
- DTC sözlüğünü genişletmek.
- Gerçek bir arıza koduyla Mode 03 doğrulaması.
