# Hướng dẫn phát triển Thời tiết và Âm lịch

Áp dụng cho toàn bộ repo. Trao đổi với người dùng bằng tiếng Việt trừ khi họ yêu cầu ngôn ngữ khác. Giữ tiếng Việt có dấu trong giao diện.

## Bắt đầu phiên làm việc

1. Chạy `git status -sb`, `git branch -vv` và `git log -5 --oneline`. Kiểm tra thay đổi chưa commit và giữ nguyên công việc ngoài phạm vi yêu cầu.
2. Đọc [README](README.md), [thiết kế KMP](docs/superpowers/specs/2026-12-19-kmp-ios-design.md) và [nhật ký triển khai](docs/superpowers/plans/2026-12-19-kmp-ios.md). Đối chiếu với mã nguồn và kết quả CI của đúng commit. Các mốc trong tài liệu mô tả tình trạng tại thời điểm viết.
3. Làm trên nhánh người dùng chỉ định. Khi tiếp tục phần KMP, kiểm tra `plan/kmp-ios` và đồng bộ với `main` trước khi sửa. Nếu hai nhánh đã phân kỳ, xem các commit riêng của từng nhánh trước khi tích hợp. Tránh ghi đè lịch sử hoặc xóa nhánh. Chỉ push, merge hoặc phát hành khi được yêu cầu.

## Phạm vi và nơi sửa mã

Giữ các chức năng Android hiện có. Bản iPhone đầu tiên tập trung vào thời tiết, lịch âm và widget. Chuyển từng tính năng sang Kotlin Multiplatform và Compose Multiplatform khi có kiểm thử bảo vệ hành vi cũ.

| Vị trí | Trách nhiệm |
| --- | --- |
| `shared/src/commonMain/kotlin/com/gggnet/gweather/shared/` | `lunar/` tính lịch, `weather/` đọc Open-Meteo, `ui/` quản lý trạng thái và giao diện chung. Giữ mã chung độc lập với Android, Java và UIKit. |
| `app/src/main/java/com/gggnet/gweather/` | Android, quyền, GPS, AppPrefs, WorkManager, widget và màn hình cũ. Tách thành phần theo tính năng khi sửa `MainActivity.kt`. |
| `shared/src/iosMain/kotlin/com/gggnet/gweather/shared/MainViewController.kt` | Cầu nối Kotlin và Swift. Khi sửa giao diện của host, cập nhật cả `iosApp/iosApp/WeatherLunarApp.swift`. |
| `iosApp/project.yml` | Cấu hình XcodeGen. Sửa tại đây rồi sinh lại dự án. Không commit dự án Xcode hoặc plist được sinh tự động. |
| `iosApp/Shared/` và `iosApp/WeatherLunarWidget/` | Định dạng dữ liệu App Group và timeline WidgetKit. |

## Quy tắc cần bảo toàn

- Lấy ngày dương hiện tại theo múi giờ thiết bị, tính lịch âm Việt Nam theo UTC+7, hiển thị dự báo theo múi giờ địa điểm. Dùng chung thuật toán lịch. Kiểm tra Tết, giao thừa, ngày 29/2 và hai ngày 20/02/2023, 22/03/2023 tương ứng mùng 1 tháng 2 thường và nhuận.
- Kiểm thử bằng dữ liệu giả khi mất mạng, API thiếu trường, GPS bị từ chối hoặc người dùng đổi địa điểm trong lúc tải. Kết quả cũ không được ghi đè địa điểm mới. Giữ giá trị mưa chưa biết là `null` trong phần chung và quy ước tương thích của cảnh báo Android.
- Bảo toàn `com.gggnet.gweather`, khóa lưu trữ, receiver và cấu hình widget Android khi nâng cấp. Khi đổi định dạng dữ liệu, có phương án đọc dữ liệu cũ và kiểm thử nâng cấp.
- Widget iOS chỉ nhận bản tóm tắt có phiên bản, không chứa tọa độ. Khi thay đổi JSON, kiểm tra cả `HomeStore.kt`, bộ giải mã Swift và timeline qua nửa đêm. Dữ liệu cũ sau 2 giờ, lịch dự trữ 7 ngày.
- Không đưa PAT, khóa ký, thông tin định vị hoặc dữ liệu cá nhân thật vào mã, log, commit hay báo cáo. Kiểm tra nguồn cập nhật trong `UpdateHelper.kt` và quyền phân phối trước khi phát hành.

## Phiên bản mỗi lần build

- Trước khi tạo bản cài mới, tăng phiên bản riêng cho từng nền tảng theo MAJOR.MINOR.PATCH. Cập nhật lớn tăng MAJOR và đặt hai số sau về 0 (1.0.0 → 2.0.0). Thêm chức năng nhỏ tăng MINOR và đặt PATCH về 0 (2.0.0 → 2.1.0). Sửa lỗi tăng PATCH (2.1.0 → 2.1.1). Nếu có nhiều loại thay đổi, dùng mức cao nhất. Phiên bản cũ 1.1 được hiểu là 1.1.0. Không tăng phiên bản khi chỉ test, lint, đồng bộ dự án hoặc dùng lại bản cài.
- Chỉ tăng phiên bản và số build của nền tảng cần phát hành. Khi push main, CI so sánh với Release gần nhất. Có thể chốt phạm vi trong tiêu đề commit cuối cùng trên main bằng [ci:android], [ci:ios] hoặc [ci:both]. Dùng cả hai khi thay đổi mã chung ảnh hưởng cả hai. Nếu chọn sai với phiên bản đã tăng, CI dừng trước khi build.
- Android dùng `versionName` và tăng `versionCode` trong [app/build.gradle.kts](app/build.gradle.kts). Khi build release bằng GitHub Actions, [build_apk.yml](.github/workflows/build_apk.yml) cộng số lần chạy vào `versionCode` của dự án qua `ciBuildNumber`. Kiểm tra mã thực tế trong APK trước khi bàn giao.
- iOS tăng `MARKETING_VERSION` và `CURRENT_PROJECT_VERSION` trong [iosApp/project.yml](iosApp/project.yml) cho cả ứng dụng và widget rồi sinh lại dự án bằng XcodeGen.
- Đặt tên file cài đặt bàn giao theo mẫu `<TênApp>_V<phiên bản>.<đuôi>`, ví dụ `GWeather_V2.1.1.apk` hoặc `GWeather_V2.1.1.ipa`. Lấy đúng phiên bản hiển thị của bản cài đặt, giữ nguyên các chữ số như `2.1.10`. Tách thư mục debug và release để tránh nhầm bản.
- Khi bàn giao, báo phiên bản hiển thị và số build thực tế của từng bản cài đặt. Chỉ đổi tên hoặc sao chép bản đã build thì giữ nguyên phiên bản.

## Kiểm tra và bàn giao

Chạy từ gốc repo. Dùng JDK 17, Android SDK 35, Build Tools 34.0.0 và Gradle Wrapper. Viết kiểm thử hồi quy cho thay đổi hành vi trong `shared/src/commonTest/`, `app/src/test/`, `iosApp/Tests/` hoặc `iosApp/UITests/`.

- Mã chung và Android dùng lệnh sau, có thể chạy từng tác vụ khi đang sửa.

```sh
./gradlew :shared:jvmTest :app:testDebugUnitTest :app:assembleDebug :app:lintDebug --continue
```

- Với iOS, đọc [hướng dẫn iOS](iosApp/README.md) rồi chạy `./scripts/check-ios.sh` trên macOS có Xcode, iPhone Simulator và XcodeGen. Linux chỉ kiểm tra được một phần. Phân biệt kết quả JVM, Simulator, iPhone thật và bản IPA đã ký.
- [verify.yml](.github/workflows/verify.yml) chạy khi mở hoặc cập nhật PR và khi kích hoạt thủ công. [publish_release.yml](.github/workflows/publish_release.yml) gọi các workflow build đã chọn khi push vào `main` hoặc kích hoạt thủ công. Không suy ra iOS đã chạy từ kết quả build APK.
- Với thay đổi chỉ gồm tài liệu, kiểm tra đường dẫn và nội dung. Trước commit, xem `git diff --cached` và chạy `git diff --cached --check`. Báo rõ nhánh, commit, kiểm thử đã chạy và việc còn chờ. Cập nhật nhật ký khi hoàn thành một mốc hoặc thay đổi cách build.
