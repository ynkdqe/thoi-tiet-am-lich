# thoi-tiet-am-lich
Thời tiết và Âm lịch cho Android và iPhone

## Bản phát triển đa nền tảng

Thiết kế và các bước kiểm thử nằm trong [docs/superpowers](docs/superpowers/plans/2026-12-19-kmp-ios.md).

Dùng JDK 17, Android SDK Platform 35, Build Tools 34.0.0, khai báo ANDROID_HOME hoặc sdk.dir trong local.properties. Dùng Gradle Wrapper 8.9 đã kèm theo. Từ thư mục gốc chạy

```sh
./gradlew :app:assembleDebug
```

APK nằm ở `app/build/outputs/apk/debug/app-debug.apk`. Dùng máy thử hoặc trình giả lập riêng, tránh ghi đè ứng dụng đã cài vì mã ứng dụng Android giữ nguyên. Bản debug không cần khóa phát hành.

## Kiểm tra sau thay đổi

```sh
./gradlew :shared:jvmTest :app:testDebugUnitTest :app:assembleDebug :app:lintDebug --continue
```

- `app/` giữ màn hình và widget Android. Build debug dùng cùng mã ứng dụng, nên chỉ thử nâng cấp từ APK cùng khóa ký trên thiết bị thử có dữ liệu giả.
- `shared/` chứa phép tính lịch Việt Nam, xử lý dự báo Open-Meteo, giá vàng, chấm công và ticket NDA, giao diện thời tiết, lịch tháng và các phần tử Compose dùng chung. Bộ kiểm thử dùng dữ liệu ngoại tuyến. Trên Linux có thể chạy `:shared:jvmTest`. Các target Apple được đăng ký trên macOS.
- [Hướng dẫn iOS](iosApp/README.md) mô tả cách sinh dự án Xcode, chạy kiểm thử và cấu hình App Group.
- Workflow `verify.yml` dành cho pull request và chạy thủ công. Không yêu cầu khóa phát hành. Workflow release Android cũ vẫn riêng biệt.

Trước khi thử nâng cấp Android, thêm widget, tạo một sự kiện, nhật ký và khoản thu chi thử, ghi nhận cài đặt và kiểu widget. Sau khi nâng cấp, xem lại dữ liệu trên, chuyển chế độ gọn, kiểm tra lịch tháng và đổi địa điểm khi dự báo đang tải. Kiểm tra quyền định vị, nhắc việc, cảnh báo mưa, cập nhật widget và các tab còn lại. Không dùng dữ liệu cá nhân thật trong báo cáo lỗi.
