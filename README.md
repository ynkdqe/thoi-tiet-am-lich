# thoi-tiet-am-lich
Widget Thời tiết và Âm lịch Android

## Bản phát triển đa nền tảng

Thiết kế và các bước kiểm thử nằm trong [docs/superpowers](docs/superpowers/plans/2026-12-19-kmp-ios.md).

Dùng JDK 17, Android SDK Platform 35, Build Tools 34.0.0, khai báo ANDROID_HOME hoặc sdk.dir trong local.properties. Dùng Gradle Wrapper 8.9 đã kèm theo. Từ thư mục gốc chạy

```sh
./gradlew :app:assembleDebug
```

APK nằm ở `app/build/outputs/apk/debug/app-debug.apk`. Dùng máy thử hoặc trình giả lập riêng, tránh ghi đè ứng dụng đã cài vì mã ứng dụng Android giữ nguyên. Bản debug không cần khóa phát hành.
