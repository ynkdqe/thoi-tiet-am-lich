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

Trên iOS từ 1.2.0, app kiểm tra lúc mở hoặc khi chọn **GWeather → Thông tin ứng dụng → Kiểm tra cập nhật**. App so sánh phiên bản IPA và mở trang tải khi có bản mới. Dùng Sideloadly để ký và cài trên máy tính.

## Thời gian di chuyển từ 1.3.0

1. Tạo khóa riêng trên [TomTom](https://developer.tomtom.com/) với quyền [Routing](https://docs.tomtom.com/routing-api/documentation/tomtom-maps/v1/calculate-route) và [Geocoding](https://docs.tomtom.com/search-api/documentation/geocoding-service/geocode) nếu nhập địa chỉ.
2. Mở **GWeather → Cấu hình TomTom** trong phần cài đặt Android hoặc tab GWeather trên iPhone. Nhập khóa và hai địa điểm nhà, công ty. Dùng địa chỉ chi tiết ở Việt Nam hoặc cặp vĩ độ, kinh độ dạng thập phân cách nhau bằng dấu phẩy. Ứng dụng lấy kết quả tìm kiếm đầu tiên. Nếu sai vị trí, hãy dùng tọa độ.
3. Chọn ô tô hoặc xe máy, đặt hai giờ khởi hành khác nhau theo định dạng HH:mm và lưu. Thẻ tự chọn chiều có giờ khởi hành gần nhất, kể cả ca đêm. Thời gian hiển thị là ước tính nếu đi ngay. Có thể cập nhật thủ công hoặc mở Google Maps từ cấu hình.

Mỗi lần tính gửi hai điểm đến TomTom, dùng một yêu cầu tìm đường và tối đa hai yêu cầu tra địa chỉ. Ứng dụng không theo dõi GPS nền. Khóa và hai điểm được bảo vệ bằng Android Keystore hoặc iOS Keychain. Widget chỉ nhận tóm tắt. Android lên lịch cập nhật mỗi 30 phút. Trên iOS, hãy mở ứng dụng để cập nhật nếu hệ thống trì hoãn tác vụ nền. Bản Sideloadly cần quyền chia sẻ Keychain giữa app và widget.

## Phiên bản và chọn nền tảng

Mỗi nền tảng có phiên bản MAJOR.MINOR.PATCH và số build riêng. Tăng phiên bản trong `app/build.gradle.kts` cho Android và `iosApp/project.yml` cho iOS. Tăng cả số build tương ứng.

| Loại thay đổi | Ví dụ |
| --- | --- |
| Cập nhật lớn | 1.0.0 → 2.0.0 |
| Thêm chức năng nhỏ | 2.0.0 → 2.1.0 |
| Sửa lỗi | 2.1.0 → 2.1.1 |

**Publish GWeather Release** chạy khi push vào main. Mặc định CI so sánh phiên bản với Release gần nhất và chỉ build nền tảng được tăng. Thêm khóa vào tiêu đề commit cuối trên main để kiểm tra đúng phạm vi. Ví dụ `[ci:android] Sửa hiển thị lịch`, `[ci:ios] Sửa bàn phím` hoặc `[ci:both] Thêm tiện ích`. Khi merge qua PR, đặt khóa trên commit merge hoặc squash. Khóa không tự tăng số phiên bản. Nếu phạm vi không khớp, CI báo lỗi.

Có thể chọn **Actions → Publish GWeather Release → Run workflow → main → platform** với auto, android, ios hoặc both. Hai workflow build riêng vẫn dùng được để tạo artifact thử mà không đăng Release. Workflow kiểm thử thủ công cũng có lựa chọn nền tảng.

Release luôn giữ ba file. Khi chỉ build một nền tảng, CI lấy lại file của nền tảng kia từ Release trước và xác minh trước khi đăng. Tag là `v1.2.0` nếu có Android hoặc `ios-v1.2.1` nếu chỉ phát hành iOS. Không ghi đè tag cũ.

## IPA cho iPhone

Trong **Actions → Build Sideloadly IPA**, tải artifact **GWeather-IPA**. Bản thường có widget tự lấy vị trí, bản Lite chỉ có ứng dụng. Cả hai cần ký lại bằng Sideloadly. Xem [hướng dẫn cài đặt trên Windows](iosApp/README.md#cài-bằng-sideloadly-trên-windows).

## APK release trên GitHub Actions

Khi chọn build Android trên `main` hoặc chạy **Build Release APK** thủ công, workflow chạy kiểm thử JVM và đóng gói bằng Gradle Wrapper. Mã bản dựng trên CI bằng `versionCode` trong dự án cộng số lần chạy workflow. Tên phiên bản lấy từ `app/build.gradle.kts`.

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
