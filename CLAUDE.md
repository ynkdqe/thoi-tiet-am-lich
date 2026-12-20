# Claude Code · Thời tiết và Âm lịch

@AGENTS.md

Nếu công cụ không tự nạp chỉ thị trên, đọc [AGENTS.md](AGENTS.md) ở gốc repo trước khi sửa mã. Cập nhật quy tắc dùng chung tại đó để mọi agent nhận cùng hướng dẫn.

## Tiếp tục công việc

Đọc [nhật ký KMP và iOS](docs/superpowers/plans/2026-12-19-kmp-ios.md), nhất là phần nghiệm thu. Đối chiếu với lịch sử Git và GitHub Actions mới nhất trước khi chọn việc tiếp theo.

Ở mốc tích hợp `d352800`, Android đã build debug. Phần iPhone đã có mã nguồn SwiftUI, Compose, GPS và WidgetKit. Các kiểm thử Swift chạy trên Linux chỉ bao phủ logic độc lập với Apple SDK.

Khi được giao tiếp tục iOS, ưu tiên xác minh những mục còn mở theo [hướng dẫn trên Mac](iosApp/README.md).

1. Kiểm tra framework Shared và khả năng khởi động ứng dụng trên Simulator, sau đó thử chuyển từ thời tiết sang lịch khi chưa cấp quyền vị trí.
2. Trên iPhone thật, xác nhận app và extension cùng App Group, đổi địa điểm, kiểm tra widget sau nửa đêm và chạm widget để về trang thời tiết.
3. Ghi lại commit, thiết bị, kết quả và lỗi còn lại để agent tiếp theo có thể tái hiện.
