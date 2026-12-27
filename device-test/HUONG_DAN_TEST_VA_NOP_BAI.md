# Hướng dẫn test thiết bị thật và nộp bài

Tài liệu này là **kế hoạch thao tác tay** cho buổi test trên điện thoại thật và quy trình nộp bài lên Teams. Mọi thứ chuẩn bị được đã chuẩn bị sẵn — chỉ cần làm theo thứ tự.

## 0. Tổng quan thời gian dự kiến

| Việc | Thời gian |
|------|-----------|
| Copy file lên điện thoại | 5-10 phút |
| Test khôi phục 5 loại suy giảm (10 ảnh) | 20-30 phút |
| Test mAP 5 cặp clean/degraded | 15-25 phút |
| Đo hiệu năng 3 chế độ | ~30 phút (mỗi chế độ ~10 phút) |
| **Tổng** | **~1,5 giờ** — nên cắm sạc và làm khi rảnh |

## 1. Copy file lên điện thoại

1. Kết nối điện thoại với máy tính bằng cáp USB (hoặc dùng Google Drive/Zalo gửi file)
2. Copy các thứ sau:
   - `app\build\outputs\apk\debug\app-debug.apk` → cài đặt lên điện thoại (cho phép cài từ nguồn lạ nếu máy hỏi)
   - Thư mục `device-test\anh_test_5_loai\` (24 ảnh, 5 loại suy giảm) → copy vào **Pictures** hoặc **DCIM** của điện thoại để app chọn được từ thư viện ảnh
   - Thư mục `device-test\map_test\` (gồm `clean\` và `degraded\`) → copy cả hai vào cùng nơi

**Mẹo tiết kiệm thời gian:** không cần test hết 24 ảnh — chọn **2 ảnh mỗi loại** (10 ảnh tổng) là đủ theo đề ("mỗi loại thử vài ảnh").

## 2. Test khôi phục 5 loại suy giảm — bằng chứng trực quan

Với mỗi ảnh test (10 ảnh đã chọn):

1. Mở app → chọn chế độ **GPU+CPU** (hoặc CPU nếu máy yếu)
2. Bấm **Chọn ảnh** → chọn ảnh suy giảm
3. Bấm **Khôi phục** → chờ hoàn tất (ảnh ≤512px = tối đa 4 tile)
4. **Chụp màn hình** kết quả hiển thị trong app
5. Bấm **Lưu kết quả** để lưu ảnh khôi phục vào `Pictures/CatAIR`

Thu thập được: 10 screenshot kết quả trong app + 10 ảnh khôi phục lưu trong máy. Đây là bằng chứng cho bảng kết quả 5 loại suy giảm trong báo cáo.

## 3. Test mAP — bằng chứng định lượng quan trọng nhất

Bộ `map_test` có 5 cặp: mỗi cặp gồm 1 ảnh sạch (`clean/clean_XX.png`) và 1 ảnh bị suy giảm tương ứng (`degraded/deg_<loại>_XX.png`). Làm với từng cặp:

1. Bấm **Chọn ảnh gốc** → chọn `clean_XX.png` (ảnh sạch làm tham chiếu)
2. Bấm **Chọn ảnh** → chọn `deg_<loại>_XX.png` (ảnh suy giảm tương ứng)
3. Bấm **Đánh giá mAP** trên ảnh nhiễu → **chụp màn hình** (đây là mAP trước khôi phục)
4. Bấm **Khôi phục** → chờ xong
5. Bấm **Đánh giá mAP** trên ảnh đã khôi phục → **chụp màn hình** (mAP sau khôi phục)

Kết quả mong đợi: mAP ảnh nhiễu thấp (thậm chí 0) → mAP sau khôi phục cao hơn rõ rệt. Bảng so sánh 5 cặp này chính là **bằng chứng trung tâm của đề bài** ("đo chỉ số mAP xem có cải thiện không").

## 4. Đo hiệu năng 3 chế độ — bắt buộc theo đề

Đề yêu cầu đo thời gian chạy ở 3 tình huống, warm-up 5 + chạy 50 lần, in kết quả trên app:

1. Chọn 1 ảnh test bất kỳ (nhỏ thôi, ví dụ ảnh noise 481×321)
2. Chọn chế độ **CPU** → bấm **Đo hiệu năng** → chờ ~55 inference (theo dõi tiến độ x/55) → **chụp màn hình kết quả**
3. Chuyển **GPU+CPU** → đo lại → chụp màn hình
4. Chuyển **GPU** → đo lại → chụp màn hình
   - Nếu chế độ GPU bị crash: đây cũng là kết quả hợp lệ để báo cáo ("không chạy được hoàn toàn trên GPU do op Flex") — chụp màn hình lỗi và ghi nhận

Lưu ý: mỗi lần đo ~10 phút tùy máy. Có thể bấm **Hủy** nếu cần — kết quả tính trên các lần đã chạy.

## 5. Sau khi test xong — cập nhật báo cáo

Gửi lại cho tôi (hoặc tự cập nhật) các screenshot thu được để đưa vào README:
- Bảng kết quả 5 loại suy giảm với ảnh trước/sau
- Bảng mAP trước/sau khôi phục cho 5 cặp
- Bảng benchmark 3 chế độ trên thiết bị thật (thay số liệu emulator hiện tại)

## 6. Checklist nộp bài lên Teams

Theo yêu cầu đề: nộp vào **thư mục BTL trên Teams, tạo thư mục con tên = id nhóm**.

| # | Vật nộp | Trạng thái | Ghi chú |
|---|---------|-----------|---------|
| 1 | Zip mã nguồn | **Đã chuẩn bị sẵn** — file `CatAirApp_source.zip` ở thư mục gốc project | Upload trực tiếp |
| 2 | File APK | APK ở `app\build\outputs\apk\debug\app-debug.apk` (763 MB) | **Quá lớn cho Teams — phải upload Google Drive rồi nộp link share** (đề khuyến nghị như vậy) |
| 3 | Vài ảnh test | Copy vài ảnh từ `device-test\anh_test_5_loai\` | 3-5 ảnh đại diện các loại |
| 4 | File hướng dẫn sử dụng | **Đã chuẩn bị sẵn** — `HUONG_DAN_SU_DUNG.txt` ở thư mục gốc project | Đề cho phép nếu app phức tạp |
| 5 | Link GitHub | https://github.com/lekimphu0209/CatAirApp | Ghi trong file text kèm hoặc nội dung bài nộp |

**Việc bạn phải tự làm (không thể tự động):**
- Test trên điện thoại thật theo mục 2-4
- Upload APK lên Google Drive, lấy link share công khai
- Upload zip + ảnh test + link APK + hướng dẫn lên thư mục Teams
- Điền thông tin nhóm vào Google Sheets của lớp (nếu chưa): https://docs.google.com/spreadsheets/d/1PWMAS-U08yq9BYdEJzcwcDVNqbRtYDpAgfatJURPxxE/edit

**Deadline:** trước ngày thi cuối kỳ 7 ngày.
