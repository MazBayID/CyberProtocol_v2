# Spesifikasi animasi dan game feel

Semua waktu dalam milidetik pada kecepatan 1x. Logikanya ada di `ui/play/ExecutionChoreographer.kt` (murni, teruji: 15 tes) dan dibuktikan visual di `animasi_tutorial1_sekarang_vs_seharusnya.mp4` (video dirender dari keluaran Kotlin itu sendiri).

## Prinsip
1. **Sebab lalu akibat.** Dunia berubah pada momen tekan (*impact*), bukan di akhir animasi.
2. **Satu jam.** Semua terikat ke waktu dan dihitung dari fungsi `stateAt(t)`. Jeda, langkah, kecepatan, dan scrub jadi gratis.
3. **Langkah = sinkron kaki.** Satu ubin = setengah siklus jalan.
4. **Tiap hasil punya reaksi.** Berhasil, gagal, dan informasi sensor selalu terlihat dan terdengar.

## Jadwal per kejadian
| Kejadian | Durasi | Detail | Aset |
|---|---|---|---|
| Antisipasi | 150 | robot "bangun" sebelum perintah pertama | idle |
| Langkah | 360 per ubin | 8 frame jalan = 2 ubin, 4 frame per ubin (90 ms/frame). Langkah beruntun menyambung tanpa jeda | `anim_robot_walk` |
| Interaksi | 800 (door: 850) | 8 frame; **impact di 400** (frame 4). Dunia bereaksi saat impact | `anim_robot_interact` |
| Ambil sel energi | impact + 500 | sel naik 14 dp, mengecil, percikan, cincin 2:1, teks "+20" naik, bar baterai terisi 500 ms | `fx_electric_spark`, `ui_energy_bar_*` |
| Pintu | impact + 450 | 4 frame buka. Robot **menunggu** sampai pintu terbuka penuh sebelum melangkah | `anim_door_open` |
| Pindai | 800 | kepala menyapu; sapuan dari 100; angka hasil muncul di 450 dan bertahan 1.100 | `anim_robot_scan`, `fx_scan_sweep` |
| Lihat (`scan_object`) | 450 | kepala menoleh singkat, label benda muncul | `anim_robot_scan` |
| Gagal | 570 | animasi rusak, guncangan kamera 6 dp meluruh 320, kilat merah 200, baris kode ditandai | `anim_robot_damaged` |
| Sukses | 900 | cincin dan centang, robot melonjak kecil, lalu layar hasil | `fx_interaction_success` |
| Jeda antar-jenis | 40 | napas antar langkah dan interaksi | |
| Tutup | 500 | diam sebelum layar hasil | |
Kecepatan: 0,5x / 1x / 2x membagi semua angka. "Lewati" menerapkan keadaan akhir seketika.

## Respon dunia (harus ada)
| Token runner | Respon |
|---|---|
| `move:x:y` | langkah + debu kecil di tumit; kamera mengikuti pelan (maks 6 dp) |
| `collect_energy`, `recharge` | di impact: sel hilang, efek, bar baterai naik |
| `open_exit`, `open_door`, `open_checkpoint` | di impact: pintu terbuka, kilau lampu |
| `scan:N` | sapuan + angka melayang di atas robot |
| `look:benda` | label benda di ubin yang dilihat |
| `fail:alasan` | rusak, guncang, merah, baris ditandai, pesan jelas dengan penyebab |
| (selesai) | sukses + layar hasil dengan bintang |

## Suara dan haptik (spesifikasi)
Langkah (2 variasi bergantian, nada naik turun mengikuti langkah kiri dan kanan), ambil (denting naik), pintu (geser + klik), pindai (ping), sukses (akor naik), gagal (dengung turun + retak). Haptik ringan pada ambil dan pintu, kuat pada gagal, pola 3 ketukan pada sukses. Semua mengikuti pengaturan Suara dan Getar. Pengaturan "kurangi gerak" menghapus guncangan dan zoom.

## Pengalaman main (target)
**Training 001 "Wake Up".** Tantangan tanpa dikte: peta berdinding, sel di balik dinding, baterai pas. Panduan hanya memberi tujuan dan satu petunjuk bertahap (hint 1 sampai 3). Starter hanya komentar dan satu baris contoh.
**Training 002 "Look Before You Leap".** Skenario ganda (terhalang dan bebas), sensor dihitung dari peta, kode awal TIDAK berisi solusi. Gagal pada satu skenario tampil sebagai strip skenario (lulus/gagal) dengan replay skenario yang gagal.
**Alur sekali main.** Tulis kode, RUN, pemutaran (jeda, langkah, kecepatan 0,5x/1x/2x, lewati), garis kode yang sedang berjalan menyala, hasil dengan bintang (selesai, baris par, langkah par), ulangi atau lanjut.
**Alat bantu pemain.** Bilah simbol di atas keyboard, tombol hint (3 tingkat), reset ke kode awal, penampil variabel kecil (nilai terakhir hasil `scan`), jejak jalur robot yang bisa dinyalakan.

## Integrasi (langkah berikutnya)
1. `PlaybackController` (Compose): `withFrameNanos` memanggil `stateAt(t)`; kontrol jeda, langkah, kecepatan.
2. `IsoRoom` menerima `PlaybackState` (posisi pecahan, `energyCollected`, `doorOpen`, efek, pembacaan pindai) dan menggambar FX.
3. Ganti loop `delay()` di kedua tutorial dengan controller.
4. Tambah layar hasil dan kendali pemutaran. Sambungkan SFX dan haptik.
