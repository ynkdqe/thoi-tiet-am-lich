# Thử ứng dụng iPhone

Ứng dụng SwiftUI gọi Compose từ framework tĩnh Shared. WidgetKit chạy trong extension riêng chỉ đọc bản tóm tắt bằng App Group. Người dùng có thể xem lịch âm ngay khi mở, tra cứu thành phố bằng tên hoặc yêu cầu định vị một lần. Tải lại dùng tọa độ đã lưu. Không yêu cầu quyền GPS nền.

## Chạy trên Mac

Cài JDK 17, Xcode 16.4 cùng iPhone Simulator tương ứng, Android SDK 35 và XcodeGen. Đặt JAVA_HOME và ANDROID_HOME cho môi trường chạy Gradle. Từ gốc dự án chạy

```sh
brew install xcodegen
./scripts/check-ios.sh
```

Script sinh dự án, chạy kiểm thử Kotlin/Native, XCTest và XCUITest trên Simulator, đóng gói ứng dụng mô phỏng ở `build/ios/WeatherLunar-simulator.zip` và kiểm tra build thiết bị khi chưa ký. Cần một iPhone Simulator đã cài trong Xcode. Để mở thủ công, dùng

```sh
(cd iosApp && xcodegen generate)
open iosApp/iosApp.xcodeproj
```

Chọn scheme WeatherLunar. Xcode gọi Gradle để tạo Shared trước bước biên dịch Swift. Sửa cấu hình ở `project.yml` rồi sinh lại dự án. Các tệp sinh tự động nằm ngoài Git.

## Thiết bị và widget

- Mặc định dùng `vn.mrwind.WeatherLunar`, hậu tố `.Widget` và `group.vn.mrwind.WeatherLunar` làm định danh phát triển tạm. Khi ký thật, dùng WEATHER_BUNDLE_ID thuộc Team đã đăng ký và cấu hình cùng App Group cho hai target. Chọn Team của bạn cho các target cần ký.
- Trên thiết bị, chọn một địa điểm rồi thêm widget cỡ vừa. Kiểm tra ngày dương, âm và tên địa điểm. Chạm widget khi ứng dụng đang ở lịch để xác nhận mở lại trang thời tiết.
- Widget không gọi mạng. Thời tiết làm mới qua ứng dụng, gắn nhãn cũ sau 2 giờ. Timeline lưu 7 ngày, sau đó hướng dẫn mở lại ứng dụng. Nếu App Group chưa được cấp quyền, widget không nhận được dữ liệu.
- Khi mất mạng, kiểm tra mở lại với địa điểm đã lưu. Chuyển sang địa điểm khác khi đang tải và thử từ chối GPS. Không được lẫn kết quả địa điểm cũ với tên mới. Kiểm tra thêm hai chế độ giao diện, chuyển tháng và ngày qua nửa đêm.

Bản Simulator không cài được trên iPhone thật. Việc ký IPA và phát hành TestFlight là bước riêng.
