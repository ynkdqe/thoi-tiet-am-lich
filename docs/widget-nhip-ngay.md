# GGG 4×2

Trong Trang chủ → Widget → Tổng hợp, chọn **GGG** rồi ghim. Chạm nửa trên để làm mới. Ở chế độ vị trí tự động, ứng dụng có thể hỏi quyền định vị. Tác vụ nền dùng địa điểm đã lưu. Trong **Cài đặt → GGG**, kéo tay nắm để đổi thứ tự, bật hoặc tắt từng thẻ và chọn 5, 10, 15, 30 giây hoặc tắt tự chuyển. Luôn giữ ít nhất một thẻ. Các thay đổi được lưu ngay cho mọi widget GGG trên thiết bị. Chạm thẻ dưới để chuyển nhanh. Android có thể trì hoãn công việc định kỳ 30 phút để tiết kiệm pin.

Widget và bản xem trước đọc cùng dữ liệu với ứng dụng. Thời tiết lấy từ Open-Meteo. Mặc định thẻ đầu là giá mua và bán vàng SJC (triệu đồng/lượng) và vàng thế giới (USD/oz) từ Vang.today, tiếp theo là giá bán USD và EUR của Vietcombank, chấm công và ticket. Giá đã lưu quá một giờ và thời tiết đã lưu quá hai giờ có nhãn “cũ”. Vietcombank giới hạn một lần tải mỗi 5 phút.

## Kết nối NDA

1. Vào **Cài đặt → GGG**. Chọn Production (`https://api.anhnd.me`) hoặc Dev (`https://api-dev.anhnd.me`).
2. Nhập tên hoặc UUID tenant, username NDA và API key dài 32–512 ký tự do quản trị viên cấp cho môi trường này. Chọn **Lưu và đồng bộ**. Dùng **Đồng bộ lại** để kiểm tra kết nối đã lưu.
3. Khi đổi môi trường hoặc tài khoản, nhập lại khóa. Lưu cấu hình mới hoặc chọn **Xóa cấu hình** sẽ xóa dữ liệu GGG trước đó. Hai thẻ nội bộ sẽ hướng dẫn cấu hình khi chưa kết nối.

Khóa dùng chung có thể đọc mọi tài khoản được máy chủ cho phép. Chỉ cấp khóa cho người được phép xem toàn bộ danh sách. Giờ công và tên ticket hiện trên màn hình chính. Ứng dụng mã hóa cấu hình và dữ liệu hiển thị bằng khóa Android Keystore trong vùng không sao lưu. Sau khi cài lại ứng dụng cần cấu hình lại.

[DailyServices.kt](../app/src/main/java/com/mrwind/vn/dailywidget/data/DailyServices.kt) gọi HTTPS GET với header `X-Api-Key` và hai tham số `tenant`, `username`. Cả hai API đọc bản ghi đã đồng bộ trên NDA.

- `/api/widgets/attendance` nhận `date` theo giờ Việt Nam. Giờ vào/ra được đổi từ UTC theo múi giờ trả về. Khi có ít nhất một lượt chấm công, dấu gạch biểu thị giờ còn thiếu. Ngày nghỉ hiển thị tên do NDA cung cấp. Nghỉ phép hiển thị cả ngày, buổi sáng, buổi chiều hoặc khung giờ địa phương. Nếu vẫn có lượt chấm công, tên ngày nghỉ hoặc loại phép chuyển lên dòng tiêu đề để giữ giờ vào/ra. Nhãn “Đi muộn” màu cam dựa trên cờ của NDA. Khi chưa có lượt chấm công và trạng thái, thẻ hiện “Chưa có dữ liệu chấm công”.
- `/api/widgets/tickets/pending` nhận `skipCount=0`, `maxResultCount=20`. Widget hiển thị tổng `totalCount`, mã và hai dòng tiêu đề, lần lượt tối đa 3 ticket theo thứ tự hạn xử lý của máy chủ. Trong **Cài đặt → GGG → Xem ticket**, đọc đầy đủ tiêu đề tối đa 20 việc đầu sau khi đồng bộ.

Khi mất mạng hoặc máy chủ gặp lỗi, widget giữ dữ liệu gần nhất kèm nhãn “cũ”, ẩn giờ công khác ngày và thử lại với thời gian chờ tăng dần. Xem lý do lỗi trong **Cài đặt → GGG**. Lỗi 401 hoặc 403 làm ẩn dữ liệu của cả hai thẻ. Kiểm tra quyền tài khoản với quản trị viên. Với lỗi 404, kiểm tra môi trường và liên kết nhân viên.

## Điền sẵn khóa Production cho bản debug cục bộ

Kết nối một thiết bị Android tin cậy đã cho phép USB debugging. Sau khi build `:app:assembleDebug`, chạy từ gốc dự án bằng PowerShell 7 trên Windows.

```powershell
pwsh -File .\scripts\set-ggg-default.ps1 -Install
```

Bỏ `-Install` nếu đã cài đúng APK. Dùng `-Serial` để chọn thiết bị và `-ChangeKey` để thay khóa mặc định lưu bằng DPAPI của tài khoản Windows trong `%LOCALAPPDATA%\GGG\nda-production.dpapi`. Script kiểm tra SHA-256 của APK, truyền khóa qua stdin tới thư mục riêng của app và mở GGG để nhập vào Android Keystore. Cấu hình tài khoản đã lưu được ưu tiên. Xóa cấu hình trong app trước khi cấp lại cho tài khoản khác. Chỉ phân phối bản release và cấp khóa riêng cho từng người dùng.

## GGG 2 · 2×2

Chọn **Trang chủ → Widget → Tổng hợp → GGG 2** hoặc thêm từ màn hình chính. Chạm bất kỳ vị trí nào để chuyển trang. Sáu trang theo thứ tự cố định gồm lịch dương và âm, thời tiết, giá vàng SJC và thế giới, giá bán USD và EUR, chấm công và số ticket cần xử lý. Trang cuối chỉ hiện tổng số, kể cả khi vượt số ticket đã tải. Dấu gạch ngang cho biết chưa có dữ liệu.

GGG 2 dùng chung kết nối, lịch cập nhật và thời gian tự chuyển trong **Cài đặt → GGG**. Thứ tự và tùy chọn ẩn của GGG 4×2 không áp dụng cho GGG 2. Khi đã kết nối NDA, giờ công và số ticket có thể hiện trên màn hình chính.

## Kiểm tra chạm chuyển trang trên Android

1. Ghim GGG và GGG 2 trên màn hình chính. Thử trên launcher vì bản xem trước trong ứng dụng không đi qua cơ chế cập nhật widget của Android.
2. Tắt tự chuyển. Chạm phần thẻ dưới của GGG và toàn bộ GGG 2. Mỗi lần chạm phải tiến đúng một trang, kể cả giữa các ticket. Chỉ trang cuối quay lại trang đầu.
3. Chọn 5 giây, chờ widget tự chuyển sang trang thứ hai rồi chạm ngay. Kiểm tra widget chuyển sang trang thứ ba và dấu chỉ trang trùng với nội dung.
4. Đổi thứ tự, ẩn bớt thẻ GGG và thử lại. GGG 2 vẫn có sáu trang cố định.
