# Sayfa Okuyucu (Android E-Kitap Okuyucu)

Güncel Android cihazlar (**Android 8.0 – Android 15 / API 26–35**) için sade ve modern **Kotlin + Jetpack Compose** e-kitap okuyucu projesi.

## Özellikler
- **Desteklenen Formatlar:** EPUB, PDF, Word (DOCX), TXT
- **Kitap Gibi Sayfa Sayfa Okuma:** `HorizontalPager` ile sağa/sola sayfa çevirme
- **Tema Modları:** Gündüz, Sepya ve Gece (koyu) modu
- **Yazı Tipi ve Görünüm:** Kitap (Serif), Modern (Sans), Daktilo (Mono), yazı boyutu ve satır aralığı ayarı
- **Kaldığı Yeri Hatırlama:** Her kitabın son okunan sayfası, yüzdesi ve yer imleri cihaz hafızasında otomatik saklanır
- **Kolay Kütüphane:** "Kitap Ekle" butonuyla cihazdan dosya seçme ve dosya yöneticisinden doğrudan açma desteği

## APK Nasıl Oluşturulur?

### Yöntem 1: Android Studio (Bilgisayarda)
1. Bu klasörü Android Studio ile açın.
2. Gradle senkronizasyonunun tamamlanmasını bekleyin.
3. Üst menüden **Build > Build Bundle(s) / APK(s) > Build APK(s)** seçin.
4. Oluşan `app/build/outputs/apk/debug/app-debug.apk` dosyasını telefonunuza aktarıp kurun.

### Yöntem 2: GitHub Actions (Bilgisayara Kurulum Olmadan)
1. Bu projeyi yeni bir GitHub deposuna (repository) yükleyin.
2. **Actions** sekmesinden otomatik çalışan **Build Android APK** iş akışının bitmesini bekleyin.
3. **Artifacts** bölümünden `SayfaOkuyucu-Debug-APK` dosyasını indirip telefonunuza kurun.
