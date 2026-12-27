# Thời tiết và Âm lịch trên Android và iOS

Thiết kế đã duyệt · 19/12/2026 · nhánh `plan/kmp-ios` · mốc Android `e13a4e9`

## Quyết định và mục tiêu

Người dùng chọn kiến trúc A và phạm vi B. Giữ toàn bộ tính năng Android, chia sẻ logic và giao diện bằng Kotlin Multiplatform (KMP) và Compose Multiplatform. Bản iPhone đầu tiên tập trung vào thời tiết, lịch âm và widget. Sau khi ba phần này hoạt động ổn định mới lần lượt chuyển các tiện ích khác.

Mục tiêu là sửa một lần cho cả hai nền tảng khi công thức lịch hoặc dữ liệu dự báo thay đổi. Bản Android vẫn phải dùng được ở từng mốc. Các chi tiết triển khai và giới hạn bản đầu dưới đây là đề xuất để duyệt.

### Các phương án đã xem xét

| Phương án | Lợi ích và chi phí |
|---|---|
| A · KMP và Compose Multiplatform, đã chọn | Tái sử dụng Kotlin, chia sẻ các thành phần Compose sau khi tách phụ thuộc Android. Cần kiểm tra cả hai nền tảng sau mỗi lần chuyển. |
| B · KMP và hai giao diện riêng | SwiftUI giúp tối ưu từng màn hình iPhone, nhưng phải duy trì song song hai bộ giao diện. |
| C · Flutter | Có giao diện chung, phải chuyển phần lớn Kotlin sang Dart và vẫn cần widget native. |

## Trải nghiệm bản iPhone đầu tiên

Đề xuất iOS 16 trở lên, tiếng Việt, dùng được ở chế độ sáng và tối. Khi mở ứng dụng người dùng thấy ngày hiện tại và có thể xem lịch ngay cả khi chưa cấp quyền vị trí.

- **Thời tiết**. Tìm thành phố theo tên hoặc chọn vị trí hiện tại. Chỉ hỏi quyền khi người dùng chọn định vị, chỉ dùng khi đang mở ứng dụng. Nếu từ chối, mất tín hiệu hoặc không có kết quả, vẫn tìm thủ công được. Nhớ địa điểm cuối cùng. Đề xuất lấy GPS một lần mỗi khi bấm chọn vị trí hiện tại. Mở lại hoặc tải lại chỉ dùng địa điểm đã lưu. Khi mất quyền, giữ lựa chọn cũ đến khi người dùng chọn nơi khác. Hiển thị nhiệt độ °C, tình trạng, độ ẩm, gió km/h, xác suất mưa, 24 giờ tới và 7 ngày gồm hôm nay nếu nguồn cung cấp đủ. Có nút tải lại, thời điểm cập nhật và ghi nguồn Open-Meteo.
- **Lịch**. Lưới tháng có ngày âm và dương, đổi tháng, chọn ngày xem Can Chi ngày/tháng/năm, đánh dấu tháng nhuận, trở lại hôm nay. Tính trên máy, hoạt động ngoại tuyến. Đổi ngày khi qua nửa đêm và khi mở lại ứng dụng.
- **Widget**. Một widget kết hợp cỡ vừa trên màn hình chính. Hiện địa điểm, nhiệt độ, mô tả, giờ cập nhật, ngày dương và ngày âm. Chạm để mở trang chủ. Lần đầu chưa có dữ liệu thì hướng dẫn mở ứng dụng. Không hứa cập nhật đúng từng phút.

Nhắc việc, thu chi, nhật ký, các tính năng giải trí, đồng bộ lịch hệ thống, thông báo nền và các kiểu widget khác vẫn có trên Android theo bản gốc. Lập kế hoạch iOS riêng cho từng nhóm sau bản đầu. Chưa đổi thương hiệu, thêm tài khoản, máy chủ, đồng bộ đám mây hay tự động phát hành.

## Phân chia mã nguồn

Hiện chỉ có `:app`. 83 trong 99 tệp Kotlin nhập trực tiếp API Android. Giữ tên và vị trí module cũ để giảm tác động đến Gradle và quy trình build APK.

| Thành phần dự kiến | Trách nhiệm |
|---|---|
| `app/` | Điểm vào Android, điều hướng, quyền, GPS, TrueTime, AppPrefs, WorkManager, widget và các tính năng đang có. |
| `shared/src/commonMain/` | Tính lịch, mô hình và đọc dữ liệu thời tiết, trạng thái màn hình, các thành phần Compose dùng chung. Tách theo thư mục lunar, weather và ui. |
| `shared/src/androidMain/` và `shared/src/iosMain/` | Ktor engine theo nền tảng, cầu nối Android và hàm tạo UIViewController cho iOS. |
| `shared/src/commonTest/` | Kiểm thử lịch và dữ liệu dự báo cố định, không cần mạng hay GPS. |
| `iosApp/iosApp.xcodeproj`, `iosApp/iosApp/` | Ứng dụng SwiftUI bọc ComposeUIViewController, CoreLocation, lưu cấu hình và dữ liệu widget. |
| `iosApp/WeatherLunarWidget/` | SwiftUI và WidgetKit, đọc dữ liệu từ App Group. Không nhúng Compose vào extension. |

Android phụ thuộc `:shared`. Xcode build framework tĩnh Shared bằng Gradle cho iosArm64 và iosSimulatorArm64, thêm iosX64 nếu runner là Intel. Chia sẻ thẻ dự báo và ô ngày trên cả hai nền tảng trước khi tách tiếp các màn hình lớn. Giữ điều hướng, giao diện tùy chỉnh, dấu sự kiện, các nguồn lịch và chế độ gọn của Android. Tách dần khỏi `MainActivity.kt` theo tính năng, tránh sửa toàn bộ 24.082 dòng trong một lần.

### Quy tắc dữ liệu

1. **Ngày tháng**. Tách phép đổi ngày và Can Chi từ `LunarCalendar.kt`. Dùng kotlinx-datetime và truyền ngày dương vào hàm thuần. Giữ quy tắc của `AppTz.kt` và `todayLunar()` cho ngày hiện tại theo múi giờ máy, phép đổi âm lịch Việt Nam dùng UTC+7. Giờ dự báo theo địa điểm, mặc định Asia/Ho_Chi_Minh khi mã múi giờ lỗi. Bọc các hàm cũ để các nơi gọi trên Android tiếp tục hoạt động.
2. **Thời tiết**. Tách HTTP và đọc JSON khỏi `WeatherService.kt` bằng Ktor và kotlinx.serialization. Giữ Open-Meteo, timezone=auto, đơn vị và tên trường cũ. iOS dùng mô hình tự động. Android giữ lựa chọn mô hình, dự phòng về tự động khi lỗi, dải 2–14 ngày và cách bổ sung xác suất mưa. GPS và tra cứu địa chỉ ngược của Android vẫn nằm ở nền tảng. Tìm tên trên iOS qua Open-Meteo Geocoding.
3. **Mất mạng**. iOS lưu bản dự báo hợp lệ cuối và thời điểm tải theo địa điểm, hiển thị ngay khi mở rồi tải mới. Sau 2 giờ đánh dấu dữ liệu cũ, khi lỗi hiện giờ cập nhật và nút thử lại. Không có bộ nhớ đệm thì báo chưa có dữ liệu. Mô hình chung giữ giá trị chưa biết dưới dạng null. iOS hiển thị dấu gạch ngang. Bộ chuyển đổi Android giữ quy tắc cũ khi thiếu xác suất mưa theo giờ (mặc định 0 ở các chỗ đang áp dụng trong `WeatherService.kt` và `WeatherAlertHelper.kt`). Kiểm thử riêng để không thay đổi cảnh báo hoặc dữ liệu lưu. Loại phản hồi muộn của địa điểm trước. Android tiếp tục đọc và ghi theo khóa hiện tại, không chuyển kho dữ liệu cá nhân.
4. **Widget iOS**. Ứng dụng ghi nguyên tử JSON có số phiên bản vào App Group chung sau khi đổi địa điểm hoặc làm mới. Chỉ lưu tên hiển thị, nhiệt độ, mô tả, thời điểm tải và lịch 7 ngày tới theo ngày địa phương. Không lưu tọa độ vào widget. Yêu cầu WidgetCenter tải lại timeline, tạo các mốc đổi ngày và đánh dấu dự báo cũ. Khi hết lịch, sai phiên bản hoặc tệp lỗi, hướng dẫn mở ứng dụng thay vì hiển thị nhầm ngày. WidgetKit quyết định thời điểm làm mới. Bản đầu lấy dự báo mới khi mở ứng dụng, chưa tự gọi mạng trong extension.
5. **Tương thích**. Giữ applicationId `com.gggnet.gweather`, minSdk 24, tên receiver, widget ID và khóa lưu Android. Giữ bộ dữ liệu thử riêng. Không đưa khóa ký, dữ liệu thật, tọa độ hay nhật ký người dùng vào Git hoặc log CI.

## Lộ trình và điều kiện hoàn thành

Mỗi mốc có commit riêng trên nhánh làm việc, kiểm thử lại Android và ghi kết quả thực tế. Khi có lỗi mới, dừng chuyển phần tiếp theo, khôi phục đường gọi cũ hoặc hoàn tác commit gây lỗi trên nhánh làm việc. Giữ nguyên `main`, không push hoặc merge tự động.

| Mốc | Công việc | Bằng chứng cần có |
|---|---|---|
| 1. Chuẩn hóa | Thêm .gitignore, sửa quyền chạy gradlew, ghi cách build bằng JDK 17, SDK 35 và wrapper 8.9 hiện có. Ghi nhận lỗi có sẵn trước khi sửa. | APK debug từ `./gradlew :app:assembleDebug`, kết quả lint, danh sách màn hình và widget đối chiếu. |
| 2. Chốt hành vi gốc | Viết test cho lịch âm và mẫu JSON trước khi di chuyển. Tách điểm gọi thời gian và HTTP để kiểm thử ngoại tuyến. | Test chạy được trên Android/JVM, kết quả lưu làm chuẩn. |
| 3. Kiểm tra liên kết sớm | Chọn và cố định bộ Kotlin, Compose, AGP, Gradle, Xcode tương thích sau thử nghiệm. Tạo :shared, chuyển phép đổi lịch, nối vào cả hai app. | APK vẫn chạy. Trên macOS, iPhone Simulator mở được màn hình Compose hiển thị ngày âm từ cùng hàm. |
| 4. Hoàn thành hai màn hình | Chuyển dữ liệu dự báo, dùng chung thành phần UI, nối GPS và lưu địa điểm. | Hai nền tảng cùng kết quả với cùng dữ liệu, iOS đáp ứng các hành vi thời tiết và lịch nêu trên. |
| 5. Widget | Thêm extension, App Group và timeline. Kiểm tra widget Android sau nâng cấp. | Thêm widget lên màn hình chính, đổi địa điểm, qua ngày và mở app thành công. |
| 6. Xác nhận bản thử | Tự động hóa kiểm tra riêng trên Linux và macOS, tách khỏi workflow ký APK hiện tại. | Có báo cáo kiểm thử, APK debug, app Simulator và hướng dẫn tái lập. Xác nhận riêng trên iPhone thật trước khi phân phối. |

### Điều kiện chạy bản iOS

Môi trường hiện tại là Linux. Trước mốc 3, kiểm tra có máy Mac với Xcode và bộ mô phỏng dùng được. Nếu chỉ có Linux và vẫn hoãn push, chuẩn bị Git bundle của nhánh làm việc để chuyển sang Mac khi được phép. Nếu đã được phép push, có thể dùng GitHub Actions macOS với workflow kiểm tra từ mốc 3. Khi cả hai phương án chưa sẵn sàng, ghi rõ phần iOS chưa được xác minh, tiếp tục các kiểm thử Android độc lập và giữ mốc 3 ở trạng thái chờ. Không dùng kết quả JVM để kết luận iOS đã chạy.

### Kiểm thử và phát hành

- Lịch phải khớp các ngày 10/02/2024 và 29/01/2025 là mùng 1 Tết, 22/03/2023 là mùng 1 tháng 2 nhuận. So sánh với bản gốc quanh giao thừa, ngày 29/02, lúc máy ở nước ngoài và địa điểm dự báo ở múi giờ khác. Nếu khác, xác minh bằng lịch tham chiếu trước khi sửa thuật toán.
- Kiểm tra HTTP lỗi, dữ liệu thiếu hoặc ngắn, đổi địa điểm liên tục, di chuyển sau khi đã chọn GPS, mở lại khi mất quyền GPS, ngoại tuyến sau khi tắt mở lại, qua nửa đêm và lỗi đọc App Group. Dùng dữ liệu cố định cho CI, kiểm tra API thật riêng.
- Android chạy `:app:testDebugUnitTest`, `:app:lintDebug` và `:app:assembleDebug`. Trên thiết bị thử nâng cấp từ bản debug gốc cùng khóa với dữ liệu giả. Đối chiếu tùy chỉnh, widget, lịch, nhắc việc, nhật ký và thu chi. Không chấp nhận mất dữ liệu hoặc mất tính năng.
- macOS chạy test chung trên iOS Simulator và xcodebuild test với scheme dùng chung. Kiểm tra thêm build cho thiết bị iOS khi chưa ký. Linux không xác nhận được bản iOS. Workflow mới chạy thủ công hoặc khi có PR sau khi được phép push.
- Bản Simulator không phải IPA cài trên iPhone. Ký cho thiết bị và TestFlight cần Apple Developer Team, Bundle ID riêng cho app và extension, App Group và provisioning tương ứng. Chỉ phân phối sau khi có quyền dùng mã nguồn, tài sản, điều kiện sử dụng API và thông tin quyền riêng tư phù hợp. Trước phát hành Android, tắt hoặc đổi nguồn cập nhật trong `UpdateHelper.kt` đang trỏ về repo gốc.

Người triển khai chọn phiên bản thư viện cụ thể sau mốc kiểm tra tương thích, thiết bị mô phỏng có sẵn, cách tổ chức tệp nhỏ và công cụ đo kiểm. Tên phát hành, định danh chính thức và tài khoản ký được chốt riêng trước khi cấp quyền phân phối.
