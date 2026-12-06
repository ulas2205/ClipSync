# İmzalama

- Anahtar dosyası: `android/clip-sync.jks` (repoya girmez, `.gitignore`'da).
- Parola: `CLIPSYNC_KEYSTORE_PASSWORD` ortam değişkeninden okunur
  (süreç ortamı yoksa kullanıcı ortamı). Parolayı repoya, betiğe veya
  sohbete yazmayın; parola yöneticisinde saklayın.
- Anahtar yoksa derleme betiği bu parolayla yeni anahtar üretir
  (alias `clip-sync`, RSA 2048, geçerlilik 10000 gün).
- Anahtarı kaybederseniz imzalı güncellemeler kabul edilmez; telefondaki
  kurulu sürümü kaldırıp yeniden kurmak gerekir. Bu yüzden anahtar
  dosyasını şifreli yedeğe alın.
- Play'e çıkışta bu anahtar yükleme (upload) anahtarı olarak kullanılır;
  nihai imzayı Google yönetir. F-Droid ise kaynaklardan kendisi imzalar.
