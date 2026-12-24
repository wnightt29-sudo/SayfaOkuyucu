# Sayfa Okuyucu v2.0 (Android E-Kitap Okuyucu)

Güncel Android cihazlar (**Android 8.0 – Android 15 / API 26–35**) için yenilenmiş **Kotlin + Jetpack Compose** e-kitap okuyucu projesi.

## v2.0 Yenilikleri ve Düzeltmeler
- **Özel Kitap Logosu:** Varsayılan Android simgesi yerine özel açık kitap ve yer imi ikon seti eklendi.
- **Yazı Boyutu Hatası Giderildi:** Dosya kitap başına yalnızca bir kez okunup bellekte tutuluyor; kaydırıcıyla veya parmakla boyut değiştirirken artık yeniden yükleme/çökme yaşanmıyor.
- **İki Parmakla (Pinch-to-Zoom) Boyutlandırma:** EPUB/DOCX/TXT için yazı boyutunu, PDF için sayfa yakınlaştırmasını parmak hareketiyle değiştirebilirsiniz.
- **Akıllı Geri Tuşu (`BackHandler`):** Okuma sırasında üstteki geri tuşu veya telefonun geri hareketi uygulamadan çıkmadan önce açık panelleri kapatır, ardından kütüphaneye döner.
- **Akıllı Parlaklık Yönetimi:** Özel okuma parlaklığı yalnızca kitap okurken aktiftir; uygulamadan çıkıldığında veya kütüphaneye dönüldüğünde otomatik olarak telefonun kendi parlaklık ayarına döner.
- **Alıntılar:** "Vurgular ve Notlar" bölümü **Alıntılar** olarak yenilendi. Okuma sırasında bir cümleye basılı tutup **Kopyala** dediğinizde otomatik **Alıntılara Ekle** penceresi açılır; alıntı listesinden **Metne git** diyerek doğrudan ilgili sayfaya zıplayabilirsiniz.
- **İyileştirilmiş Sesli Okuma (TTS):** Cihazdaki en yüksek kaliteli Türkçe sesi seçer, metni cümle cümle okuyup aralarına doğal duraklama ekler.
