# Audit Tutorial (Training 001 dan 002)

Diperiksa dari kode (commit `86f8d16`, setelah patch HUD) dan data level. Bukti visual: `animasi_tutorial1_sekarang_vs_seharusnya.mp4`.
Tingkat: **K** kritis, **T** tinggi, **S** sedang.

## A. Pembelajaran dan alur
| # | Temuan | Tingkat |
|---|---|---|
| 1 | **Training 002: kode awal sudah merupakan solusi lengkap** (`scan`, `if distance > 30`, gerak, `action`). Menekan RUN langsung lulus. Pemain tidak berpikir apa pun. Sensornya juga angka tetap (18 atau 42), bukan jarak dari peta | K |
| 2 | Training 001: panduan menyuruh persis apa yang diketik ("jalankan `robot.move("right")` dua kali"). Pemain menyalin, bukan menemukan | T |
| 3 | Kedua level tanpa risiko: tidak ada bahaya, baterai tidak pernah habis, tidak ada hasil gagal. Tidak ada alasan berpikir hati-hati | T |
| 4 | Tidak ada reset ke kode awal, hint bertahap, mode langkah, atau lihat ulang | T |
| 5 | Tidak ada layar hasil: tidak ada bintang, metrik (baris, langkah), atau ajakan memperbaiki | T |

## B. Pemutaran hasil (replay)
| # | Temuan | Tingkat |
|---|---|---|
| 6 | **Keadaan dunia diterapkan setelah SEMUA token selesai** (`snapshot = result.state` di akhir loop). Sel energi tetap tampil sesudah diambil, pintu baru terbuka setelah robot selesai, level selesai tanpa jeda. Sebab dan akibat terputus | K |
| 7 | **Animasi terpotong.** Interaksi: 8 frame x 10 fps = 800 ms, tetapi `delay(650)`, jadi frame terakhir tak pernah tampil. Pindai: 800 ms dipotong `delay(430)` | T |
| 8 | Langkah 390 ms, siklus jalan 8 frame x 12 fps = 667 ms. Satu ubin = 0,58 siklus (bukan setengah), jadi kaki tergelincir sekitar 17% | S |
| 9 | Tanpa antisipasi dan penutup: dari diam langsung jalan, dan `onLevelCompleted()` dipanggil seketika | S |
| 10 | Token yang tak dikenal diabaikan: `look:`, `fail:`, `door_open`, `recharge` tidak punya reaksi visual. Level v2 (bahaya, saklar, pengisi daya) tidak akan terlihat | T |
| 11 | Editor tidak punya `readOnly`, jadi kode bisa diubah saat replay berjalan | S |
| 12 | Interaksi berurutan memakai kunci sheet yang sama, jadi animasi kedua tidak diputar ulang | S |

## C. Umpan balik (game feel)
| # | Temuan | Tingkat |
|---|---|---|
| 13 | Suara hanya klik UI dan satu haptik saat RUN. Tidak ada efek suara langkah, ambil, pintu, sukses, gagal, dan tidak ada musik | T |
| 14 | Aset efek tersedia tapi tidak dipakai: percikan listrik, cincin sukses, sapuan pindai, spawn | T |
| 15 | Bar energi v2 tidak dipakai. Baterai tidak beranimasi, dan hasil pindai tidak muncul di dunia | S |
| 16 | Kegagalan (error Python atau bahaya) hanya satu baris teks 10 sp (`maxLines = 1`) tanpa reaksi robot, guncangan, atau penanda baris | T |

## D. Kendali pemain
| # | Temuan | Tingkat |
|---|---|---|
| 17 | Tidak ada jeda, langkah demi langkah, kecepatan 0,5x/2x, atau lewati | T |
| 18 | Teks 8-10 sp pada panduan dan baris keluaran | S |

## Yang sudah baik
Replay setelah eksekusi (kode dijalankan dulu, lalu diputar), dua bahasa, pivot dan arah robot, dan aset 3D yang konsisten.
