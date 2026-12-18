# Game Touch Lock

APK Android untuk Samsung Galaxy A16. Versi awal memakai AccessibilityService dan lapisan transparan setinggi 32dp di tepi atas ketika paket PUBG terdeteksi.

## Batasan penting
- Ini **bukan** API resmi untuk menonaktifkan Status Bar/Notification Shade.
- Overlay hanya mencoba menahan sentuhan pada strip atas; perilaku gesture System UI berbeda menurut perangkat/One UI dan harus diuji langsung.
- Gestur Home dari bawah tidak sengaja ditutup.
- Versi awal memantau PUBG Global (com.tencent.ig) dan PUBG Mobile Indonesia (com.pubg.imobile).
- Pengguna harus mengaktifkan layanan melalui Settings > Accessibility.
- Tidak menggunakan root, ADB, Shizuku, atau Termux di perangkat.
- APK belum dianggap berhasil sebelum diuji pada Galaxy A16. Jika One UI menempatkan System UI di atas overlay, metode ini tidak dapat mengunci panel secara penuh.
