# Pano Paylaş (PC <-> Telefon)

PC ile telefon arasında metin panosu senkronu ve dosya paylaşımı.

## Klasörler (sabit)

- PC: `C:\Pano`
- Telefon: `/sdcard/Pano` (ana dizin)

Dosya aktarımları bu iki klasör arasındadır. Telefonda indirmelerin
`/sdcard/Pano`'ya yazılabilmesi için uygulamada "tüm dosya erişimi"
açılmalıdır (uygulamadaki ilgili buton ayar ekranını açar; bu telefonda
verildi). İzin yoksa indirmeler yedek olarak `Download/Pano`'ya gider.

## PC tarafı

- Çalıştır: `pc\ClipSyncPc.exe` (tepside çalışır)
- Derleme: `powershell -ExecutionPolicy Bypass -File pc\build-pc.ps1`
- Dinleme portu: `8765` (sabit)
- Anahtar (token): `ulas-pano` — değiştirmek istersen exe yanına
  `token.txt` koyup ilk satıra anahtarı yaz.
- PC panosundaki metin değişimi otomatik senkronlanır; telefondan gelen
  metin PC panosuna kopyalanıp tepsi bildirimi çıkar.
- Tepsi menüsü: Durum göster / Paylaşım klasörünü aç / Açılışta başlat / Çıkış
- Günlük: `pc\clip-sync.log`

## Telefon tarafı

- APK: `android\build\clip-sync.apk`
- Derleme: `powershell -ExecutionPolicy Bypass -File android\build.ps1`
- Ekran sade: yalnız **Senkronu başlat / Senkronu durdur** ve
  durum satırı. PC ayarı kayıtlı kullanılır: `192.168.0.14:8765`,
  anahtar `ulas-pano` (ekranda alan gösterilmez).
- Senkron açıkken iki tarafta kopyalanan metin otomatik karşı
  tarafa gider; ayrıca butonla gönderme gerekmez.
- Paylaş menüsünden "Pano Paylaş" seçilirse metin PC panosuna,
  dosya `C:\Pano` klasörüne gönderilir.

## Notlar

- Pano senkronu metin içindir; dosya ayrı yoldan gönderilir.
- Dosya boyut limiti yoktur: aktarımlar akış (streaming) ile yapılır.
- Senkron açıkken `C:\Pano` ile telefon `Pano` klasörü otomatik
  eşlenir (eklenen/değişen dosyalar; silme yayılmaz).
- İlerleme: telefonda uygulama ekranında çubuk, uygulama kapalıyken
  bildirimde yüzde; PC'de sağ altta aktarım penceresi.
- Android, arka plandaki uygulamaların pano okumasını kısıtlar.
  Bu yüzden telefonda kopyalanan metnin PC'ye gitmesi; uygulama
  açıldığında (otomatik), paylaş menüsünden veya "Telefon panosunu
  PC'ye gönder" butonuyla olur. PC'den telefona alma arka planda çalışır.
- Ağ: PC `192.168.0.14` ve telefon `192.168.0.29` bu ağda statik IP.
  PC uygulaması yalnız ev ağı (LAN) üzerinden konuşur, internete açılmaz.

## Test edildi (05.12.2026)

- PC panosu -> telefon panosu (buton ve arka plan servisi)
- Telefon panosu/metni -> PC panosu (paylaş yolu)
- `C:\Pano` -> telefon `/sdcard/Pano` dosya indirme
