# Thử ứng dụng iPhone

Ứng dụng SwiftUI gọi Compose từ framework tĩnh Shared cho thời tiết và lịch âm. Tab Tỉ giá & vàng và tab GWeather dùng SwiftUI. Android và iOS dùng chung phép tính lịch, xử lý giá vàng, chất lượng không khí, giá xăng dầu, chấm công và ticket. Bản Xcode thông thường chia sẻ bản tóm tắt qua App Group. Hai bản Sideloadly bên dưới không cần App Group. Người dùng có thể xem lịch âm ngay khi mở, tra cứu thành phố bằng tên hoặc yêu cầu định vị một lần. Tải lại dùng tọa độ đã lưu. Không yêu cầu quyền GPS nền.

## Cài bằng Sideloadly trên Windows

1. Mở [GWeather Releases](https://github.com/ynkdqe/thoi-tiet-am-lich/releases/latest) và tải IPA hoặc lấy artifact **GWeather-IPA** từ lần chạy có build iOS. Từ 1.2.0 có thể chọn **Kiểm tra cập nhật** trong tab GWeather để mở trang tải khi có phiên bản mới. Có thể dùng **Run workflow** để chạy thủ công. Workflow dùng runner macOS, JDK 17, Xcode và XcodeGen. Không nhập tài khoản Apple vào GitHub.
2. Cài [Sideloadly](https://sideloadly.io/), kết nối iPhone chạy iOS 16 trở lên với máy tính, mở khóa và tin cậy máy tính. Chọn thiết bị trong Sideloadly. Kéo `GWeather_V<phiên bản>.ipa` vào, nhập tài khoản Apple trong Sideloadly rồi chọn **Start**. Giữ extension nếu cần widget. Dùng `GWeather_V<phiên bản>-Lite.ipa` khi gặp lỗi ký extension hoặc khi chỉ cần ứng dụng. Hai bản dùng cùng mã ứng dụng, nên cài một bản tại một thời điểm.
3. Trên iPhone, làm theo yêu cầu tin cậy nhà phát triển và bật Chế độ nhà phát triển nếu iOS yêu cầu. Cả hai IPA cần được ký lại để cài trên thiết bị. Thời hạn sử dụng phụ thuộc hồ sơ ký.
4. Với bản có widget, mở **Trang chủ** trong GWeather, chọn định vị, cấp quyền vị trí khi sử dụng rồi thêm widget trên màn hình chính. Cho phép cả widget dùng vị trí khi iOS hỏi. Xem [quyền vị trí của WidgetKit](https://developer.apple.com/documentation/widgetkit/accessing-location-information-in-widgets).

Widget lấy vị trí gần đúng từ iPhone và tự gọi Open-Meteo. Không đặt sẵn thành phố. Khi chưa có quyền, widget vẫn xem được lịch, vàng, tỉ giá và xăng dầu. Nếu tạm thời chưa lấy được vị trí mới, widget có thể hiện bản lưu gần nhất. Widget không ghi tọa độ vào bản tóm tắt. WidgetKit quyết định lịch cập nhật thực tế.

GWeather có sáu thẻ mặc định, GWeather 2 có tám trang. Widget dùng Vùng 1 và vị trí riêng. Bản Lite không có widget.

Bản có widget dùng chữ ký ad hoc làm mẫu. Khi ký lại, cả hai target cần giữ nhóm Keychain `<AppIdentifierPrefix>.com.gggnet.gweather.summary` với cùng tiền tố thật thay cho `0000000000` và giữ nhóm mặc định riêng của mỗi target ở vị trí đầu. App chỉ chia sẻ thứ tự thẻ, khoảng chuyển, giờ công và tối đa ba ticket cùng tổng số, không chia sẻ khóa API. Sau khi cài, mở GWeather và đồng bộ. Nếu công cụ ký loại quyền chia sẻ, thẻ vẫn hiện nhưng báo chưa đồng bộ. Xem dữ liệu ở mục Công việc trong ứng dụng hoặc dùng bản Xcode có App Group. Kiểm tra cả việc xóa tài khoản và đổi thứ tự thẻ trên máy thật.

Để tự đóng gói trên Mac, chạy `bash scripts/build-ipa.sh` từ thư mục gốc. Xem hai file trong `build/ipa/`. Chạy lại XcodeGen với `iosApp/project.yml` trước khi dùng Xcode cho bản App Group thông thường.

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

- Mặc định dùng `com.gggnet.gweather`, hậu tố `.Widget` và `group.com.gggnet.gweather` làm định danh phát triển tạm. Khi ký thật, dùng WEATHER_BUNDLE_ID thuộc Team đã đăng ký và cấu hình cùng App Group cho hai target. Chọn Team của bạn cho các target cần ký.
- Trên thiết bị, chọn một địa điểm rồi thêm widget cỡ vừa. Kiểm tra ngày dương, âm và tên địa điểm. Chạm widget khi ứng dụng đang ở lịch để xác nhận mở lại trang thời tiết.
- Widget không gọi mạng. Thời tiết làm mới qua ứng dụng, gắn nhãn cũ sau 2 giờ. Timeline lưu 7 ngày, sau đó hướng dẫn mở lại ứng dụng. Nếu App Group chưa được cấp quyền, widget không nhận được dữ liệu.
- Khi mất mạng, kiểm tra mở lại với địa điểm đã lưu. Chuyển sang địa điểm khác khi đang tải và thử từ chối GPS. Không được lẫn kết quả địa điểm cũ với tên mới. Kiểm tra thêm hai chế độ giao diện, chuyển tháng và ngày qua nửa đêm.

## Tỉ giá, giá vàng và GWeather

GWeather và GWeather 2 hiển thị US AQI, PM2.5 theo địa điểm thời tiết và bảng giá xăng dầu từ [hai nguồn công khai](../docs/widget-nhip-ngay.md). Chọn **GWeather → Giá xăng dầu** để đổi từ Vùng 1 sang Vùng 2. Hai thẻ mới nằm cuối thứ tự đã lưu khi nâng cấp. Dữ liệu không khí được đánh dấu cũ sau một giờ, xăng dầu sau bốn giờ. Thời điểm tải lại phụ thuộc vào iOS. Tọa độ chỉ được đọc trong ứng dụng và không được ghi vào App Group.

Trong **GWeather → Địa chỉ API NDA**, Production mặc định dùng `https://api.gggnda.tech/`. Cấu hình cũ tự dùng tên miền mới. Có thể nhập tên miền hoặc URL HTTPS gốc kèm tiền tố đường dẫn. Ứng dụng tự nối đường dẫn chấm công và ticket. Khi thay địa chỉ, nhập lại khóa và chọn **Lưu và đồng bộ**. Địa chỉ lưu cùng tài khoản trong Keychain.

- Tab **Tỉ giá & vàng** hiển thị giá mua tiền mặt, mua chuyển khoản và giá bán của Vietcombank. Đổi chiều để quy đổi từ VND theo giá bán. Giá vàng trong nước tính bằng đồng/lượng và giá thế giới bằng USD/oz. Kéo xuống để tải lại. Khoảng cách giữa các lần gọi Vietcombank là 5 phút, Vang.today là 30 giây.
- Trong tab **GWeather**, chọn Production hoặc Dev rồi nhập tên hoặc UUID tenant, username NDA và khóa API. Giữ nguyên dấu cách giữa các từ trong tên tenant. Thay đổi hồ sơ yêu cầu nhập lại khóa. Thử bằng tài khoản kiểm thử được cấp quyền. Mỗi khóa có thể đọc toàn bộ danh sách được cấp quyền trên máy chủ.
- Keychain lưu cấu hình của ứng dụng. Bản tóm tắt `ggg-summary.json` phiên bản 1 trong App Group chỉ chứa các trường hiển thị, trạng thái nguồn và ngày dự trữ. Widget có thể hiển thị thông tin cá nhân trên màn hình chính. Nút **Xóa cấu hình** xóa khóa và bản tóm tắt công việc. Khi đổi hồ sơ hoặc nhận 401/403, cả hai thẻ công việc phải bỏ dữ liệu cũ.
- Widget **GWeather** cỡ vừa giữ phần thời tiết và lịch ở trên. Vuốt bản xem trước trong app để chọn thẻ. Trên iOS 17 trở lên có thể chạm vào thẻ dưới để chuyển trực tiếp. Trên iOS 16 chạm để mở app. Trong tab **GWeather**, chọn **Sắp xếp** để kéo các thẻ, bật/tắt từng thẻ và chọn khoảng chuyển bản xem trước 5, 10, 15, 30 giây hoặc tắt. Khi bật, widget đề nghị chuyển mỗi 5 phút. WidgetKit quyết định thời điểm thực tế. Giá vàng đứng đầu theo mặc định. Widget hiện tối đa 3 ticket lần lượt, mở **Xem ticket** trong app để đọc tối đa 20 tiêu đề đầy đủ. Thiết bị được quản lý có thể nhận khóa Production ban đầu qua Managed App Configuration với trường `GGGProductionKey` khi chưa có tài khoản. Chạm nửa trên để mở trang chủ. Widget **Giá vàng** hỗ trợ cỡ vừa và lớn, chạm để vào bảng giá vàng.
- Ứng dụng đề nghị hệ thống cho làm mới nền sau 30 phút. iOS quyết định lịch thực tế. Cần kiểm tra trên thiết bị đã bật Làm mới ứng dụng trong nền, với App Group và ký hợp lệ. Dữ liệu công việc và thời tiết đánh dấu cũ sau hai giờ, bảng giá sau một giờ. Ngày công đổi theo giờ Việt Nam, lịch ở đầu widget đổi theo múi giờ thiết bị.

## Kiểm tra giao diện trên iPhone

Thử chế độ sáng và tối, phông chữ lớn, tên nghỉ lễ dài và ticket không có mã. Kiểm tra tab GWeather sau khi đổi môi trường giữa lúc đang đồng bộ. So sánh widget qua nửa đêm tại Việt Nam và khi thiết bị ở múi giờ khác. Kiểm tra không có dữ liệu giờ công, nghỉ phép theo giờ, đi muộn, thiếu lượt và tổng ticket bằng 0. Tắt mạng, mở lại và kiểm tra dấu “cũ”. Không đưa dữ liệu cá nhân vào ảnh hoặc nhật ký kiểm thử.

Bản Simulator không cài được trên iPhone thật. Việc ký IPA và phát hành TestFlight là bước riêng.

### Widget GWeather 2

Chọn **GWeather 2** cỡ nhỏ. Lịch, thời tiết, chất lượng không khí, vàng, tỉ giá, xăng dầu, chấm công và số ticket là tám trang cố định. Widget dùng chung thời gian tự chuyển với GWeather nhưng vị trí trang độc lập. Trên iOS 17 trở lên, chạm widget để chuyển tiếp. Trên iOS 16, chạm mở tab GWeather rồi chọn **Chuyển trang GWeather 2**. Thời gian cập nhật thực tế do WidgetKit quyết định.
