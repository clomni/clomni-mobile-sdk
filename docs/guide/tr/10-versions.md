# Sürümler

## 1.0.9

| Paket | Sürüm |
|---|---|
| Android `ai.clomni:messenger` | 1.0.9 |
| iOS `ClomniMessenger` | 1.0.9 |
| React Native `@clomni/react-native` | 1.0.9 |
| Flutter `clomni_flutter` | 1.0.9 |
| Unity | `unity-1.0.9` etiketi |

Tüm platformlarda aynıdır:
- `updateUser` kullanıcının e-postasını ve telefonunu da alır: `email`, `phone`. Bunlar Clomni'de kullanıcının
  kişi kaydına yazılır. Boş metin hiçbir şeyi silmez. E-postasıyla tanınan kullanıcının (`userId` olmadan) e-postası
  değişmez.
- Aynı kullanıcı için `loginUser` yeniden çağrıldığında oturum aynı kalır, ancak Clomni'nin henüz bilmediği ad,
  e-posta veya telefon hemen sunucuya gider. 1.0.8 ve daha eski sürümlerde bunlar yalnızca cihazda kalıyor ve kullanıcı
  çıkış yapıp yeniden giriş yapana kadar panele ulaşmıyordu. Güncellemeden sonraki ilk girişte SDK bunları bir kez
  gönderir, böylece mevcut kullanıcıların kişi kayıtları da tamamlanır.

Kodda değiştirilmesi gereken bir şey yok. Güncellemek için sürümü 1.0.9 yapın: Android `ai.clomni:messenger:1.0.9`,
iOS 1.0.9, React Native `@clomni/react-native@1.0.9`, Flutter `clomni_flutter: ^1.0.9`, Unity `#unity-1.0.9`. Profil
doldurulduğunda veya değiştiğinde `updateUser(name, email)` çağırın, uygulama açıldığında ise `loginUser`'a adı ve
e-postayı verin: [Kullanıcı bilgilerini değiştirmek](02-identity.md).

## 1.0.8

| Paket | Sürüm |
|---|---|
| Android `ai.clomni:messenger` | 1.0.8 |
| iOS `ClomniMessenger` | 1.0.8 |
| React Native `@clomni/react-native` | 1.0.8 |
| Flutter `clomni_flutter` | 1.0.8 |
| Unity | `unity-1.0.8` etiketi |

Tüm platformlarda aynı:
- Haberlerde ve SSS cevaplarında başlık, madde işaretli ve numaralı liste ve resim olabilir; hepsi paneldeki
  editörle yazılır. Resim metnin genişliğindedir, dokununca tam ekran açılır, ekran okuyucu açıklamasını okur.
- GIF'ler hareket eder: sohbette, tam ekran görüntüleyicide ve haber ile SSS metnindeki resimlerde.
- Kanal ayarlarındaki «Sesli mesajlar» anahtarıyla uygulama kullanıcıları için sesli mesaj kapatılabilir. O zaman
  uygulamada mikrofon olmaz; ekibiniz yine sesli mesaj gönderebilir.
- Kullanıcı bulunduğu yeri gönderebilir: ek menüsünden konum seçeneği, göndermeden önce haritada görüp onaylar.
  Konuşmada harita görünür, dokununca telefonun harita uygulaması açılır. Varsayılan olarak kapalıdır, v2 paneldeki
  **Sending a location** anahtarıyla açılır. Uygulama konum iznini bildirmelidir:
  [Android](03-android.md#gereksinimler), [iOS](04-ios.md#infoplist).
- Flow ve AI temsilcisi konumu kendisi isteyebilir: mesajın altında konum gönderme düğmesi olur.

**Bir iOS uygulamasını güncellerken `Info.plist`'e `NSLocationWhenInUseUsageDescription` metnini ekleyin**, konum
göndermeyi açmasanız bile: [iOS → Info.plist](04-ios.md#infoplist).

Kodda başka değişiklik gerekmez, yeni özellikler panelden gelir. Güncellemek için sürümü 1.0.8 yapın: Android
`ai.clomni:messenger:1.0.8`, iOS 1.0.8, React Native `@clomni/react-native@1.0.8`, Flutter `clomni_flutter: ^1.0.8`,
Unity `#unity-1.0.8` (ardından EDM4U ile resolve). 1.0.7 veya daha eski sürümdeki bir uygulama haberleri ve cevapları
yine gösterir: her resmin yerinde bir bağlantı, her başlığın yerinde kalın metin olur. Sesli mesajlar kapalıysa böyle
bir uygulamada mikrofon görünür, ama sunucu sesli mesajı reddeder.

## 1.0.7

| Paket | Sürüm |
|---|---|
| Android `ai.clomni:messenger` | 1.0.7 |
| iOS `ClomniMessenger` | 1.0.7 |
| React Native `@clomni/react-native` | 1.0.7 |
| Flutter `clomni_flutter` | 1.0.7 |
| Unity | `unity-1.0.7` etiketi |

Tüm platformlarda aynı:
- Kullanıcı sohbet açıkken kendi mesajını silebilir: mesaja basılı tutup «Sil». Kapanmış sohbette mesaj silinmez.
  Silinen mesaj iki tarafta da "Bu mesaj silindi" olarak görünür. Operatör de panelde mesajı silebilir ve mesaja
  alıntıyla yanıt verebilir.
- Alt menü: Ana sayfa, Sohbetler (okunmamış sayısıyla), Haberler, Sorular. Panelde Görünüm › Ana sayfa bölümünden açılır.
- Sorular (SSS): paneldeki SSS bölümünde yazılan sorular ve cevaplar, aramayla. Ana sayfada ilk 3 soru kart olarak
  gösterilebilir.
- Ana sayfa panelde seçilen sayıda (1-3, varsayılan 2) haber gösterir, gerisi Haberler bölümündedir.
- iOS 18'de mesajın üzerinden başlayan kaydırma sohbeti kaydırmıyordu, artık kaydırıyor; sesli mesajın üzerinden de
  (Android'de de). iOS'ta "Gönder"e iki kez hızlı basınca mesaj iki kez gitmiyor.

Kodda değişiklik gerekmez, yeni özellikler panelden açılır. Güncellemek için sürümü 1.0.7 yapın: Android
`ai.clomni:messenger:1.0.7`, iOS 1.0.7, React Native `@clomni/react-native@1.0.7`, Flutter `clomni_flutter: ^1.0.7`,
Unity `#unity-1.0.7` (ardından EDM4U ile resolve).

## 1.0.6

| Paket | Sürüm |
|---|---|
| Android `ai.clomni:messenger` | 1.0.6 |
| React Native `@clomni/react-native` | 1.0.6 |
| Flutter `clomni_flutter` | 1.0.6 |
| Unity | `unity-1.0.6` etiketi |
| iOS `ClomniMessenger` | 1.0.4, değişmedi |

Yalnızca Android değişti. Uygulama çalışmıyorken gelen push onu ekransız başlatır. SDK bunu uygulamanın açık olduğu
sanıp bağlantı kuruyordu, sunucu da kullanıcıyı çevrimiçi görüyordu: panel yanıtın push ile gideceğini yazmıyordu ve
ilkinden sonraki yanıtlar için push gitmiyordu. Bağlantı artık uygulamanın ekranlarından biri açılınca kuruluyor.
SDK'yı geç başlatan uygulamalarda (React Native, Flutter, Unity) uygulamadan çıkınca bağlantı kapanıyor, push'lar arka
planda geliyor. Kodunuzda hiçbir şey değişmez.

Güncellemek için: Android `ai.clomni:messenger:1.0.6`, React Native `@clomni/react-native@1.0.6`, Flutter
`clomni_flutter: ^1.0.6`, Unity `#unity-1.0.6` (ardından EDM4U ile resolve). iOS 1.0.4'te kalır.

## 1.0.5

| Paket | Sürüm |
|---|---|
| Android `ai.clomni:messenger` | 1.0.5 |
| React Native `@clomni/react-native` | 1.0.5 |
| Flutter `clomni_flutter` | 1.0.5 |
| Unity | `unity-1.0.5` etiketi |
| iOS `ClomniMessenger` | 1.0.4, değişmedi |

Yalnızca Android değişti. SDK'nın kamerası artık kendi FileProvider sınıfını kullanıyor. Önceden uygulama ya da başka
bir kütüphane (örneğin bir Unity oyunundaki unity-webview) da androidx FileProvider kullandığında Android build'i
manifest birleştirmede durabiliyordu: `provider#androidx.core.content.FileProvider@authorities … collides with another
value`. 1.0.5 onlarla birlikte derlenir. Bu hata yüzünden `tools:replace` eklediyseniz kaldırın. Başka hiçbir şey
değişmez.

Güncellemek için: Android `ai.clomni:messenger:1.0.5`, React Native `@clomni/react-native@1.0.5`, Flutter
`clomni_flutter: ^1.0.5`, Unity `#unity-1.0.5` (ardından EDM4U ile resolve). iOS 1.0.4'te kalır.

## 1.0.4

Tüm paketler 1.0.4: Android, iOS, React Native, Flutter ve Unity (`unity-1.0.4` etiketi).

- Düğme adımında "Customer can't type" kapalıysa, yazı kutusu düğmelerin altında kalır. Müşteri bir düğme seçebilir
  veya cevabı yazabilir.
- "Turn off typing" adımından sonra müşteri bu sohbete yazamaz. Kilit, akış bittikten sonra da kalır: sohbet
  kapalıysa müşteriye yalnızca "Start a new conversation" kalır. Soru adımında, temsilciye devredildiğinde veya temsilci
  yazdığında yazı kutusu geri gelir.
- Bu ayarları kullanmayan akışlar eskisi gibi çalışır. Eski SDK sürümleri bu ayarları görmez ve eskisi gibi davranır.

Güncellemek için sürümü 1.0.4 yapın: Android `ai.clomni:messenger:1.0.4`, React Native `@clomni/react-native@1.0.4`,
Flutter `clomni_flutter: ^1.0.4`, Unity `#unity-1.0.4`, iOS `from: "1.0.4"` veya `:tag => '1.0.4'`.

## 1.0.3

Tüm paketler 1.0.3: Android, iOS, React Native, Flutter ve Unity (`unity-1.0.3` etiketi).

- Mikrofon düğmesi dokunulduğu anda yanıt verir: daire, sayaç ve titreşim hemen gelir.
- Bir saniyelik basış da kaydedilir, "basılı tutun" ipucu artık çıkmaz.

Güncellemek için sürümü 1.0.3 yapın: Android `ai.clomni:messenger:1.0.3`, React Native `@clomni/react-native@1.0.3`,
Flutter `clomni_flutter: ^1.0.3`, Unity `#unity-1.0.3`, iOS `from: "1.0.3"` veya `:tag => '1.0.3'`.

## 1.0.2

| Paket | Sürüm |
|---|---|
| Android `ai.clomni:messenger` | 1.0.2 |
| React Native `@clomni/react-native` | 1.0.2 |
| Flutter `clomni_flutter` | 1.0.2 |
| Unity | `unity-1.0.2` etiketi |
| iOS `ClomniMessenger` | 1.0.2 |

### Ne değişti

- Sesli mesaj: mikrofon düğmesini basılı tutun. Sola kaydırmak iptal eder, yukarı kaydırmak kilitler. Göndermeden önce
  dinleyebilirsiniz, hız 1×, 1.5× ve 2×.
- Kamerayla fotoğraf ve video.
- İnternet yokken yazılan mesajlar sırada bekler ve bağlantı gelince gider.
- `clomni.ai` gibi `https://` içermeyen adresler de bağlantı olur.
- Yüzen düğme `initialize` geç çağrıldığında da görünür (React Native, Flutter, Unity).
- Android: `MainActivity` `singleTask` olan uygulamada Messenger kaybolmaz.
- Uygulama yeniden açıldığında kullanıcının adı kaybolmaz.
- "Konuşmaya katıldı" satırı doğru yerde görünür.
- "Siz" yazısının yanında şirketin logosu var.
- Akış, devamı olmayan bir seçenekte biter ve yazma alanı açılır.
- iPhone'da yazma alanı klavyeye yapışık kalır.
- `debug` düzeyinde SDK'nın adımları loga yazılır.
- Messenger'ın dili internet varken ve yokken aynıdır.
- Emoji düğmesi kaldırıldı; yazma alanının sağında mikrofon düğmesi var.

### İzinler

- Android: sesli mesaj için uygulamanın manifestinde `RECORD_AUDIO` bildirilmelidir, yoksa mikrofon düğmesi görünmez.
  Kamera için izin gerekmez. Bkz. [Android → Gereksinimler](03-android.md#gereksinimler).
- iOS: `NSCameraUsageDescription` ve `NSMicrophoneUsageDescription`. Bkz. [iOS → Info.plist](04-ios.md#infoplist).

### Nasıl güncellenir

- **Android:** `implementation("ai.clomni:messenger:1.0.2")`.
- **React Native:** `npm install @clomni/react-native@1.0.2`, ardından uygulamayı yeniden build edin (iOS'ta `pod
  install`).
- **Flutter:** `clomni_flutter: ^1.0.2`, ardından `flutter pub get`.
- **Unity:** paket adresi `https://github.com/clomni/clomni-mobile-sdk.git?path=unity#unity-1.0.2`, ardından **Force
  Resolve**.
- **iOS:** Swift Package Manager'da `from: "1.0.2"`, CocoaPods'ta `:tag => '1.0.2'`. Bu kez iOS kodu da değişti.

## 1.0.1

| Paket | Sürüm |
|---|---|
| Android `ai.clomni:messenger` | 1.0.1 |
| React Native `@clomni/react-native` | 1.0.1 |
| Flutter `clomni_flutter` | 1.0.1 |
| Unity | `unity-1.0.1` etiketi |
| iOS `ClomniMessenger` | 1.0.0, değişmedi |

### Ne değişti

Android SDK bağlanırken uygulamanın paket adını gönderir. Clomni bunu gelen kutusunun "Android package name" değeriyle
karşılaştırır ve eşleşmezse anahtarı reddeder. iOS'ta Bundle ID ile aynı kontrol baştan beri vardı. React Native,
Flutter ve Unity 1.0.1 Android'de bu yeni SDK'yı kullanır. iOS tarafı değişmedi.

### Kimi etkiler

Android uygulaması olanları. Gelen kutusundaki Android paket adı uygulamanın `applicationId` değeriyle aynıysa hiçbir
şey değişmez. Farklıysa, 1.0.1'den sonra Android uygulaması bağlanamaz. Gelen kutusunda Android paket adı yoksa kontrol
de yoktur.

`applicationIdSuffix` da paket adına dahildir. `.debug` son ekli bir debug build'in paket adı
`com.example.app.debug` olur ve `com.example.app` yazılı gelen kutusunda kabul edilmez. Test için son eksiz bir build
kullanın ya da debug uygulaması için ayrı bir gelen kutusu oluşturun.

### Güncellemeden önce

Gelen kutusunun Android paket adı `app/build.gradle(.kts)` içindeki `applicationId` ile aynı olmalıdır. Paket adı
gelen kutusu oluşturulurken sihirbazda girilir; panelde sonradan değiştirilecek bir yer yoktur. Yanlışsa uygulamanın
doğru paket adını Clomni AI'ye yazın, Clomni ekibi düzeltir.

### Nasıl güncellenir

- **Android:** `implementation("ai.clomni:messenger:1.0.1")`, ardından Gradle sync.
- **React Native:** `npm install @clomni/react-native@1.0.1`, ardından uygulamayı yeniden build edin.
- **Flutter:** `pubspec.yaml` içinde `clomni_flutter: ^1.0.1`, ardından `flutter pub get`.
- **Unity:** Package Manager'da paketin adresini
  `https://github.com/clomni/clomni-mobile-sdk.git?path=unity#unity-1.0.1` yapın (veya `Packages/manifest.json`
  içinde `#unity-1.0.1`), ardından **Assets → External Dependency Manager → Android Resolver → Force Resolve**.
- **iOS:** bir şey yapmanız gerekmez.

### Eşleşmediğinde

Messenger açılmaz; sunucu anahtarı 401 `invalid_api_key` ile reddeder. Logcat'te, `Clomni` etiketiyle (SDK bu
mesajı Azerbaycanca yazar):

```text
api_key səhvdir və ya bu platforma üçün deyil. Tətbiqin paket adı: com.example.app.debug; paneldəki Android paket adı ilə eyni olmalıdır (applicationIdSuffix da sayılır)
```

Logdaki paket adını paneldekiyle karşılaştırın.

## 1.0.0

İlk sürüm: Android, iOS, React Native, Flutter ve Unity.
