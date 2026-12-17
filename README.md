# MotoDiag AI (Android / Java)

Motosikletlerde ELM327 Bluetooth adaptörüyle OBD-II arıza kodlarını (DTC) ve canlı sensör verilerini okuyan, kodları açıklayan ve Gemini tabanlı bir yapay zekâ asistanıyla motosiklet sorularını yanıtlayan Android uygulaması.

KTO Karatay Üniversitesi, İleri Araştırma Konuları dersi grup projesi (2026–2027 Güz).

> MotoDiag AI bilgilendirme amaçlıdır; profesyonel teşhis veya onarımın yerine geçmez.

## Özellikler

| Özellik | Durum |
|---|---|
| Bluetooth Classic SPP (RFCOMM) bağlantısı, ELM327 v1.5 | Çalışıyor, gerçek cihazda denendi |
| Uygulama içinden cihaz tarama ve eşleştirme | Çalışıyor |
| AT komut kuyruğu ve başlatma sekansı (`ATZ`, `ATE0`, `ATL0`, `ATH0`, `ATSP0`) | Çalışıyor |
| Mode 03 arıza kodu okuma; protokole göre çözme (`ATDPN` ile CAN / eski protokol ayrımı, çok çerçeveli CAN) | Çalışıyor, gerçek arıza koduyla denendi (P0118) |
| Canlı veri (Mode 01): devir, hız, soğutma suyu, gaz kelebeği, motor yükü, MAP, emme havası, ateşleme avansı + `ATRV` ile akü voltajı | Çalışıyor, gerçek cihazda denendi |
| Arıza kodu sözlüğü: 105 kod Türkçe, 9.533 genel OBD-II kodu İngilizce (OBDex) | Çalışıyor; üreticiye özel kodlar yok |
| Son 5 okuma geçmişi (uygulama kapansa da kalır) | Çalışıyor |
| AI sohbet (Gemini API): arıza kodları ve anlık canlı veriyle bağlamlı yanıt | Çalışıyor |
| Bağlantı kopma algılama, uyarı ve kullanıcı onayıyla yeniden bağlanma | Çalışıyor, gerçek cihazda denendi |
| Test / Log ekranı: elle komut, test sekansı, log paylaşma | Çalışıyor |
| Mock mod (araç / adaptör yokken geliştirme ve deneme) | Çalışıyor |

## Gerçek motosiklet testi

14 Aralık 2026'da RKS RZ125X motosiklet, Samsung Galaxy A20s (Android 11) ve ELM327 v1.5 adaptörle denendi.

- **Protokol:** ISO 15765-4 (CAN 11 bit, 500 kbps); adaptör ek dönüştürücü olmadan takıldı.
- **Arıza yokken:** `03` → `43 00`, `0101` → `41 01 00 07 64 00` (arıza lambası sönük, kayıtlı kod yok).
- **Canlı veri:** motor çalışırken devir 1587–1792 rpm, soğutma suyu ısınırken 6 °C'den 34 °C'ye, sistem voltajı 14,1–14,4 V okundu.
- **Kontrollü arıza:** Soğutma suyu sıcaklık sensörünün soketi çıkarıldı. `03` → `43 01 01 18`, uygulama bunu **P0118** (soğutma suyu sıcaklık sensörü sinyali yüksek) olarak çözdü. `0101` → `41 01 81 07 64 00` (arıza lambası yanık, 1 kayıtlı kod). Motor kapalıyken soğutma suyu sıcaklığı −40 °C okundu; bu değer açık devreyle uyumludur.
- **Ölçülen süreler (tek oturum, ön ölçüm):** bağlantı kurma 1,88 s; Mode 03 yanıtı ortalama 257 ms (81–568 ms, 7 deneme); canlı veri turu ortalama 1229 ms (843–2184 ms, 10 deneme).

Testler tek motosiklet, tek telefon ve tek arıza senaryosuyla yapıldı; sonuçlar her marka ve modele genellenemez. Ayrıntılar ve log kesitleri proje raporundadır.

Arıza kodu ve canlı veri çözümleyicileri ayrıca 24 elle hazırlanmış adaptör yanıtıyla masaüstü Java ortamında sınandı; bu testler repoda yer almıyor.

## AI sohbet nasıl çalışır

1. Kullanıcı soruyu yazar.
2. Adaptöre bağlıysa uygulama tek seferlik bir canlı veri turu okur (8 PID + `ATRV`, en fazla 8 sn bekler; okunamayan değer "okunamadı" olarak geçer).
3. Bağlantı durumu, seçili kod, son okumadaki tüm kodlar ve canlı veriler sistem talimatına bağlam olarak eklenir. Mock verisi "sahte test verisi" olarak işaretlenir.
4. İstek Gemini API'ye gönderilir. Birinci model yoğunsa, bulunamazsa ya da zaman aşımına uğrarsa yedek modele geçilir (`GeminiClient.MODELS`).
5. Son 20 mesaj sohbet geçmişi olarak tutulur. Cihaz ya da bağlantı değişince sohbet sıfırlanır.

Sistem talimatı güvenliği ön planda tutar: fren, yakıt kaçağı, aşırı ısınma gibi durumlarda motosikleti kullanmamayı ve servise gitmeyi önerir; modele özel değerleri (tork, yağ miktarı vb.) uydurmaz; güvenlik sistemlerini devre dışı bırakmayı anlatmaz.

## Gereksinimler

- Android Studio (AGP 8.7.3, Gradle 8.13), JDK 17
- Android 8.0 (API 26) veya üstü telefon; `compileSdk` / `targetSdk` 34
- ELM327 Bluetooth Classic (SPP) adaptör. BLE (Bluetooth Low Energy) adaptörler desteklenmez.
- AI sohbet için Gemini API anahtarı ve internet bağlantısı

## Kurulum

### 1. Projeyi aç

Android Studio → File → Open → proje klasörünü seç, Gradle sync tamamlansın.

### 2. Gemini API anahtarını ekle

Anahtar koda yazılmaz; derleme sırasında `BuildConfig.GEMINI_API_KEY` alanına aktarılır.

1. [Google AI Studio](https://aistudio.google.com/apikey) üzerinden bir API anahtarı al.
2. Proje kök klasöründe `secrets.properties` dosyası oluştur:

   ```properties
   GEMINI_API_KEY=buraya_kendi_anahtarin
   ```

   Bu dosya `.gitignore`'dadır, **repoya eklenmemelidir**. Alternatif olarak aynı satır `local.properties` dosyasına da yazılabilir; `secrets.properties` yoksa ya da anahtar boşsa oradan okunur.
3. Gradle sync yapıp projeyi yeniden derle.

Anahtar yoksa uygulama yine derlenir ve çalışır; yalnızca AI sohbet "API anahtarı bulunamadı" uyarısı verir.

> Not: `BuildConfig` içindeki anahtar APK'dan çıkarılabilir. Bu yapı ders projesi için yeterlidir; yayına çıkacak bir sürümde istekler bir sunucu üzerinden geçirilmelidir.

### 3. Çalıştır

- **Gerçek bağlantı:** Fiziksel telefon gerekir (emülatörde Bluetooth çalışmaz). Telefonda geliştirici seçeneklerini ve USB hata ayıklamayı aç, USB ile bağla, Run.
- **Adaptörsüz deneme:** Cihaz seçim ekranında **Mock ELM327 ile devam** butonuna basılır. Mock mod ve AI sohbet emülatörde de çalışır.

### 4. Uygulamada

1. İzinleri ver ve feragatnameyi kabul et.
2. ELM327'yi seç. Eşleşmemişse uygulama içinden taranıp eşleştirilebilir (şifre genelde `1234` veya `0000`).
3. Ana panelden arıza kodlarını oku, canlı veriye bak ya da AI sohbeti aç.

## İzinler

| İzin | Neden |
|---|---|
| `BLUETOOTH_CONNECT`, `BLUETOOTH_SCAN` (Android 12+) | Adaptöre bağlanma ve cihaz tarama |
| `BLUETOOTH`, `BLUETOOTH_ADMIN`, `ACCESS_FINE_LOCATION` (Android 11 ve altı) | Bluetooth Classic taraması |
| `INTERNET` | Gemini API |

Konum ve tarama izinleri olmadan da mock mod kullanılabilir.

## Ekranlar

İzinler → Feragatname → Cihaz seçimi → Ana panel → Arıza kodu listesi → Kod detayı → AI sohbet

Ana panelden ayrıca Canlı veri, Test / Log ve AI sohbet (seçili kod olmadan) açılır. **Bağlantıyı kes** butonu panelin en altındadır.

## Mock mod

Araç ya da adaptör olmadan arayüzü ve AI sohbeti denemek içindir.

- Arıza kodu okuması 5 örnek kod döndürür: P0100, P0301, P0420, C0035, U0100.
- Canlı veri sabit örnek değerlerdir (ör. 1000 rpm, 50 °C soğutma suyu, 12.6 V).
- Bu veriler AI'ye "sahte test verisi" olarak işaretlenerek gönderilir ve okuma geçmişinde `(mock)` etiketiyle görünür.

## Test ve log

Ana panel → Test / Log:

- Komut kutusundan elle komut gönderilir (örn. `0100`, `03`). `04` (arıza kodlarını silme) komutu, geri alınamadığı için onay penceresi sonrasında gönderilir.
- **Test sekansını çalıştır**: `ATZ`, `ATE0`, `ATL0`, `ATH0`, `ATSP0`, `ATRV`, `0100`, `ATDP`, `0101`, `03`.
- Her satır `saat >> komut` / `saat << yanıt` biçiminde loglanır. Dosya uygulamanın iç belleğinde `files/logs/motodiag_log_*.txt` altındadır.
- **Logu paylaş** Android paylaşım menüsünü açar (FileProvider; ek dosya izni gerekmez).

## Proje yapısı

Tek modül `:app`, paket `com.motodiag.ai`, Java 11, ViewBinding, Navigation Component, LiveData / ViewModel. Ek ağ kütüphanesi yoktur; Gemini istekleri `HttpURLConnection` ve `org.json` ile yapılır.

```
app/src/main/
├── assets/dtc_en.tsv            # 9.533 genel OBD-II kodu (İngilizce, OBDex, CC0-1.0)
├── java/com/motodiag/ai/
│   ├── MainActivity.java        # Navigation, sözlük yükleme, bağlantı kopma uyarısı
│   ├── Session.java             # Süreç içi oturum: bağlantı servisi, son kodlar, seçili kod
│   ├── obd/
│   │   ├── SppConnectionService # RFCOMM bağlantısı, tek IO thread'i, mock, 5 sn'de bir ATRV heartbeat
│   │   ├── AtCommandQueue       # Komut kuyruğu, başlatma ve test sekansları
│   │   ├── DtcReader            # 03 + ATDPN gönderir, sonucu Session'a ve geçmişe yazar
│   │   ├── DtcParser            # Mode 03 çözümleme (saf Java)
│   │   ├── PidParser            # Mode 01 ve ATRV çözümleme (saf Java)
│   │   ├── ReadHistory          # Son 5 okuma (SharedPreferences)
│   │   └── ObdLogger            # Bellek + dosya logu
│   ├── chat/
│   │   ├── GeminiClient         # Gemini API istemcisi, sistem talimatı, yedek model, hata mesajları
│   │   └── LiveSnapshotReader   # AI için tek seferlik canlı veri turu
│   ├── data/
│   │   ├── DtcDictionary        # Türkçe kodlar + İngilizce asset sözlüğü
│   │   └── MockDtcRepository    # Mock örnek kodlar
│   ├── model/DtcCode.java
│   └── ui/                      # Fragment'lar, AiChatViewModel, ChatAdapter, ChatMessage
└── res/                         # Layout'lar, nav_graph, gece teması
```

## Bilinen sınırlar

- Repoda otomatik birim testi yoktur.
- Canlı veri turu her seferinde 9 komut gönderir (8 PID + `ATRV`); gerçek testte bir tur ortalama 1,2 s sürdü.
- ECU'nun desteklemediği PID'ler ekranda `—` olarak görünür.
- Mode 07 (bekleyen kodlar) ve freeze frame okunmaz. Kod silme (`04`) yalnızca Test / Log ekranından elle gönderilebilir.
- Üreticiye özel kodların açıklaması yoktur; sözlükteki Türkçe açıklamalar 105 kodla sınırlıdır, diğerleri İngilizce gösterilir.
- Bağlantı koparsa uygulama uyarı gösterir; yeniden bağlanma otomatik değil, kullanıcı onayıyladır.
- Karbüratörlü motosikletlerde OBD verisi olmayabilir.
- AI yanıtları yanlış veya eksik olabilir; bilgilendirme amaçlıdır.

## Ekip

- İclal İnal
- Sude Karaca
- Umut Karaca
- Ceyda Küçükyılmaz

Danışman: Dr. Öğr. Üyesi Metin Pekgör

## Kaynaklar

- Arıza kodu sözlüğü: [OBDex](https://github.com/foerbsnavi/OBDex) (veri lisansı CC0-1.0)
