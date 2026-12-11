# ERM Mobile

Teknosin ERM portalını Android uygulaması içinde açan ilk sürüm.

- Android application ID: `com.teknosin.ermmobile`
- Minimum Android: 7.0 (API 24)
- ERM giriş adresi: https://erm.teknosin.com.tr/smartClick/Logon.faces

## Build

GitHub Actions, Android debug APK'sını üretir. Workflow çıktısı `ERM-Mobile-debug` adlı artifact olarak yayımlanır.

## İlk sürüm kapsamı

- ERM portalını Android WebView içinde açar.
- JavaScript, DOM storage ve oturum çerezlerini destekler.
- Yükleme göstergesi, geri gezinme ve bağlantı hatasında yeniden deneme içerir.
- Kullanıcı adı/şifre uygulama tarafından ayrıca saklanmaz; ERM'nin kendi oturum mekanizması kullanılır.

Bu sürüm temel entegrasyon iskeletidir. Gerçek cihazda giriş, oturum devamlılığı, dosya indirme/yükleme, açılır pencereler ve tüm ERM işlemleri test edilmeden üretim için hazır kabul edilmemelidir.
