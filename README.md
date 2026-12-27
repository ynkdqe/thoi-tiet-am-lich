# GWeather
Thời tiết và Âm lịch cho Android và iPhone

## Bản phát triển đa nền tảng

Thiết kế và các bước kiểm thử nằm trong [docs/superpowers](docs/superpowers/plans/2026-12-19-kmp-ios.md).

Dùng JDK 17, Android SDK Platform 35, Build Tools 34.0.0, khai báo ANDROID_HOME hoặc sdk.dir trong local.properties. Dùng Gradle Wrapper 8.9 đã kèm theo. Từ thư mục gốc chạy

```sh
./gradlew :app:assembleDebug
```

APK để cài nằm ở `app/build/outputs/installers/debug/` và có tên theo phiên bản, ví dụ `GWeather_V1.0.apk`. Bản release nằm trong `app/build/outputs/installers/release/`. File có đuôi `-unsigned.apk` cần được ký trước khi cài. Gradle giữ APK gốc trong `app/build/outputs/apk/` cho Android Studio và các script.

## Tải bản cài từ GitHub Releases

Mở [GWeather Releases](https://github.com/ynkdqe/thoi-tiet-am-lich/releases/latest) không cần đăng nhập. Chọn APK cho Android hoặc IPA để ký qua Sideloadly. Bản Lite không có widget.

GWeather 1.0 dùng mã ứng dụng mới `com.gggnet.gweather` trên cả hai nền tảng. Cài mới và cấu hình lại widget, quyền truy cập và tài khoản. Giữ ứng dụng trước cho đến khi đã sao lưu dữ liệu cần thiết.

Trên Android, khi mở ứng dụng hoặc chọn **Kiểm tra cập nhật**, GWeather chỉ kiểm tra Release mới nhất của kho này. Chọn tải để ứng dụng lấy APK, kiểm tra phiên bản, mã gói và chữ ký rồi mở trình cài đặt. Đây là thông báo trong ứng dụng, không phải thông báo đẩy.

Sau khi cả hai workflow APK và IPA của cùng commit trên main thành công, **Publish GWeather Release** kiểm tra các gói và đăng ba file. APK chưa ký và mapping R8 chỉ nằm trong Actions.

Tag theo phiên bản Android, ví dụ `v1.0`. Phải tăng phiên bản trước khi tạo bản cài mới. Nếu cần chạy lại bước đăng cho commit hiện tại, chọn **Actions → Publish GWeather Release → Run workflow → main**. Cần có đủ artifact của hai lần build do push trên cùng commit. Workflow không ghi đè tag đã phát hành.

## IPA cho iPhone

Trong **Actions → Build Sideloadly IPA**, tải artifact **GWeather-IPA**. Bản thường có widget tự lấy vị trí, bản Lite chỉ có ứng dụng. Cả hai cần ký lại bằng Sideloadly. Xem [hướng dẫn cài đặt trên Windows](iosApp/README.md#cài-bằng-sideloadly-trên-windows).

## APK release trên GitHub Actions

Khi push vào `main` hoặc chạy **Build Release APK** thủ công, workflow chạy kiểm thử JVM và đóng gói bằng Gradle Wrapper. Mã bản dựng trên CI bằng `versionCode` trong dự án cộng số lần chạy workflow. Tên phiên bản lấy từ `app/build.gradle.kts`.

- Khi chưa có bộ khóa Release, CI trên main dùng khóa Debug cũ lưu trong GGG_DEBUG_KEYSTORE_BASE64 để ký bản Release không cho gỡ lỗi và kiểm tra chứng chỉ theo GGG_DEBUG_CERT_SHA256. Artifact GWeather-APK-signed giữ khả năng cài đè. Không đổi khóa nếu chưa có kế hoạch chuyển đổi chữ ký.
- Bản release chưa ký vẫn nằm trong artifact **GWeather-APK-unsigned**. File `GWeather_V<phiên bản>-unsigned.apk` chưa cài trực tiếp được. Ký bằng khóa phát hành cũ trước khi phân phối.
- Khi đã có khóa phát hành riêng, cấu hình đủ bốn repository secrets `RELEASE_KEYSTORE_BASE64` (nội dung keystore cũ mã hóa Base64), `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS` và `RELEASE_KEY_PASSWORD`. Workflow kiểm tra keystore, ký bằng apksigner và xác minh chữ ký trước khi tải lên.
- Nếu thiếu một phần cấu hình hoặc ký lỗi, workflow dừng và không tải APK lên. Không đưa keystore hoặc mật khẩu vào Git. File mapping của R8 nằm trong artifact riêng theo số lần chạy.

## Kiểm tra sau thay đổi

```sh
./gradlew :shared:jvmTest :app:testDebugUnitTest :app:assembleDebug :app:lintDebug --continue
```

- `app/` giữ màn hình và widget Android. Build debug dùng cùng mã ứng dụng, nên chỉ thử nâng cấp từ APK cùng khóa ký trên thiết bị thử có dữ liệu giả.
- `shared/` chứa phép tính lịch Việt Nam, xử lý dự báo Open-Meteo, giá vàng, chấm công và ticket NDA, giao diện thời tiết, lịch tháng và các phần tử Compose dùng chung. Bộ kiểm thử dùng dữ liệu ngoại tuyến. Trên Linux có thể chạy `:shared:jvmTest`. Các target Apple được đăng ký trên macOS.
- [Hướng dẫn iOS](iosApp/README.md) mô tả cách sinh dự án Xcode, chạy kiểm thử và cấu hình App Group.
- Workflow `verify.yml` dành cho pull request và chạy thủ công. Không yêu cầu khóa phát hành. Workflow release Android cũ vẫn riêng biệt.

Trước khi thử nâng cấp Android, thêm widget, tạo một sự kiện, nhật ký và khoản thu chi thử, ghi nhận cài đặt và kiểu widget. Sau khi nâng cấp, xem lại dữ liệu trên, chuyển chế độ gọn, kiểm tra lịch tháng và đổi địa điểm khi dự báo đang tải. Kiểm tra quyền định vị, nhắc việc, cảnh báo mưa, cập nhật widget và các tab còn lại. Không dùng dữ liệu cá nhân thật trong báo cáo lỗi.
