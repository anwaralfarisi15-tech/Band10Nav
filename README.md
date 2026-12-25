# Band10 Nav

Aplikasi Android pendamping untuk menampilkan instruksi navigasi **Google Maps** dan **Waze** secara ringkas (dengan ikon panah arah + jarak) di **Huawei Band 10**.

## Fitur
- **Otomatis membaca navigasi Google Maps & Waze** (mendukung bahasa Indonesia & Inggris).
- **Format khusus layar kecil Huawei Band 10** dengan panah arah (`⬅️`, `➡️`, `↖️`, `↗️`, `⬆️`, `🔄`, `🏁`) + jarak + nama jalan.
- **Mode Hemat Getar:** Band 10 hanya bergetar saat arah belokan berubah atau masuk titik jarak penting (`500m`, `200m`, `100m`, `50m`), tidak spam tiap detik.
- **Tombol Tes Langsung:** Bisa langsung tes kirim notifikasi contoh ke Huawei Band 10 tanpa harus jalan dulu.

---

## Cara Build APK Otomatis (Tanpa Android Studio)

1. Buat repository baru di GitHub (misalnya `Band10Nav`).
2. Upload/push seluruh isi folder ini ke repository tersebut.
3. Buka tab **Actions** di GitHub → tunggu workflow **Build Band10 Nav APK** selesai (sekitar 2–3 menit).
4. Klik hasil build yang selesai → download artifact **`Band10Nav-APK`**.
5. Ekstrak file ZIP-nya, lalu install **`app-debug.apk`** di HP Android kamu.

---

## Cara Setup di HP & Huawei Health

1. Buka aplikasi **Band10 Nav** di HP.
2. Tekan **Aktifkan Akses Notifikasi** → cari dan aktifkan **Band10 Nav**.
3. Tekan **Izinkan Kirim Notifikasi** (untuk Android 13 ke atas).
4. Buka aplikasi **Huawei Health** → **Perangkat** → **Huawei Band 10** → **Notifikasi**.
5. Aktifkan notifikasi untuk **Band10 Nav** *(dan sebaiknya matikan notifikasi Google Maps di Huawei Health agar tidak dobel)*.
6. Kembali ke **Band10 Nav**, tekan **Tes Kirim ke Huawei Band 10** untuk memastikan notifikasi arah muncul di jam.
7. Buka **Google Maps**, mulai navigasi seperti biasa — arah belok akan otomatis muncul di Huawei Band 10 kamu!

> **Tips Android 13/14+ (Restricted Settings):**  
> Jika saat mengaktifkan Akses Notifikasi muncul pesan *"Setelan dibatasi / Restricted setting"*, buka **Pengaturan HP → Aplikasi → Band10 Nav → ikon titik tiga (⋮) di pojok kanan atas → Izinkan setelan yang dibatasi**, lalu ulangi langkah 2.
