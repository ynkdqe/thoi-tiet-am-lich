# Nhịp ngày 4×2

Trong Trang chủ → Widget → Tổng hợp, chọn **Nhịp ngày 4x2** rồi ghim. Chạm nửa trên để làm mới. Ở chế độ vị trí tự động, ứng dụng có thể hỏi quyền định vị. Tác vụ nền dùng địa điểm đã lưu. Thẻ dưới đổi sau 6 giây hoặc khi chạm. Android có thể trì hoãn công việc định kỳ 30 phút để tiết kiệm pin.

Widget và bản xem trước đọc cùng dữ liệu với ứng dụng. Thời tiết lấy từ Open-Meteo. Bốn thẻ lần lượt hiển thị giá bán USD và EUR của Vietcombank, giá mua và bán vàng SJC (triệu đồng/lượng) và vàng thế giới (USD/oz) từ Vang.today, chấm công và ticket. Giá đã lưu quá một giờ và thời tiết đã lưu quá hai giờ có nhãn “cũ”. Vietcombank giới hạn một lần tải mỗi 5 phút.

## Nối API nội bộ

Các tệp Kotlin nằm trong [dailywidget](../app/src/main/java/com/mrwind/vn/dailywidget). Chấm công và ticket dùng dữ liệu mẫu. Ngày dương và lịch âm tính trên thiết bị.

1. Trong [DailyServices.kt](../app/src/main/java/com/mrwind/vn/dailywidget/data/DailyServices.kt), thay `ATTENDANCE_BASE_URL` và `TICKETS_BASE_URL` bằng URL HTTPS kết thúc bằng `/`. Sửa `@GET` theo đường dẫn thật. Hàm `attendance` gửi `Authorization: Bearer …`, hàm `tickets` gửi `X-API-Key`. Đổi tên và cách tạo header theo tài liệu API. Lấy thông tin xác thực từ phiên người dùng khi gọi.
2. Ánh xạ JSON sang [AttendanceData và WorkTicketData](../app/src/main/java/com/mrwind/vn/dailywidget/data/DailyModels.kt). Nếu API trả danh sách, chọn ticket ưu tiên cao nhất, sau đó chọn ticket mới nhất trong cùng mức ưu tiên. Trả mã kèm dấu # và số ticket mở. Giờ vào và ra có thể để null.
3. Trong `dailyRepositories` ở cuối [DailyRepositories.kt](../app/src/main/java/com/mrwind/vn/dailywidget/data/DailyRepositories.kt), thay từng nguồn khi có sẵn hàm lấy thông tin xác thực của dự án.

```kotlin
attendance = InternalApis.attendance { session.accessToken() },
tickets = InternalApis.tickets { session.ticketApiKey() }
```

`session` minh họa đối tượng quản lý phiên của ứng dụng. Khi tích hợp đăng nhập, xóa bộ nhớ đệm `daily_widget_v1` khi đăng xuất hoặc đổi tài khoản. Nút đồng bộ trên widget gọi [DailyWorker](../app/src/main/java/com/mrwind/vn/dailywidget/DailyWorker.kt).
