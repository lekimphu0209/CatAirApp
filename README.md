# Cat-AIR — Khôi phục ảnh phục vụ nhận diện trên Android

Ứng dụng Android khôi phục ảnh suy giảm chất lượng (nhiễu, mờ, thiếu sáng, mưa, sương) bằng transformer **PromptXRestormer** chạy hoàn toàn **on-device** (TFLite fp32, tile 256×256), tích hợp đánh giá định lượng bằng YOLOv8n + mAP@50.

Bài tập lớn môn Phát triển ứng dụng di động.

## Kết quả nổi bật

Ảnh nhiễu nặng khiến YOLO **mất hoàn toàn đối tượng** — sau khôi phục, đối tượng được nhận diện trở lại:

| Ảnh nhiễu đầu vào | Ảnh sau khôi phục |
|:---:|:---:|
| ![Ảnh nhiễu](test-results/anh_test_dau_vao_nhieu.png) | ![Ảnh khôi phục](test-results/anh_khoi_phuc_mau.png) |

## Kết quả benchmark

Đo bằng tính năng Đo hiệu năng trong app (khởi động 5 lần + chạy 50 lần lấy trung bình theo yêu cầu đề bài, tile 256×256):

| Môi trường | Thời gian/inference | Ghi chú |
|-----------|--------------------:|---------|
| Host native fp32 (i7-9850H) | **9,6 s** | CPU desktop, đầy đủ AVX2 |
| Emulator x86 6 GB fp32 | 158,0 s (min 113,4 / max 180,7) | Chậm ~16× host do ảo hóa — không đại diện thiết bị thật |

![Kết quả benchmark trên thiết bị](test-results/screenshot_benchmark_ket_qua.png)

Các hướng tối ưu đã đo lường và loại bỏ định lượng: fp16 không nhanh hơn trên CPU x86 (10,7 s), int8 chậm hơn (15,8 s) và giảm chất lượng (PSNR 44,8 vs 46,0 dB). Chi tiết đầy đủ: **[BAO_CAO_KIEM_THU.md](BAO_CAO_KIEM_THU.md)**

## Tính năng

- **Khôi phục ảnh** theo tile 256×256, ghép lại đúng kích thước gốc
- **3 chế độ xử lý**: CPU / GPU+CPU fallback / GPU only
- **Đo hiệu năng** có tiến độ từng lần chạy và nút **Hủy** — không bao giờ bị kẹt chờ
- **Hiển thị thời gian trôi** trong lúc khôi phục và tổng thời gian khi hoàn tất
- **Đánh giá YOLO mAP@50**: so sánh detection trên ảnh nhiễu vs ảnh khôi phục với ảnh gốc làm pseudo ground truth, vẽ bounding box trực quan
- **Lưu kết quả** PNG lossless vào `Pictures/CatAIR`
- Hoàn toàn offline, không thu thập dữ liệu

## Tài liệu

- **[HUONG_DAN_SU_DUNG.md](HUONG_DAN_SU_DUNG.md)** — hướng dẫn đầy đủ: cài đặt, thao tác, hiệu năng, xử lý sự cố, FAQ
- **[BAO_CAO_KIEM_THU.md](BAO_CAO_KIEM_THU.md)** — báo cáo kiểm thử: số liệu benchmark, phân tích nguyên nhân chậm, kết quả kiểm chứng chức năng
- `test-results/` — ảnh minh họa và evidence kiểm thử

## Cài đặt

1. Copy 2 file model vào `app/src/main/assets/`:
   - `catair_fp32_256.tflite` — model khôi phục (201 MB, convert từ ONNX — không có trong repo do giới hạn GitHub)
   - `yolov8n_fp32.tflite` — model detection YOLOv8n
2. Mở project bằng Android Studio, sync Gradle, build:

```powershell
.\gradlew.bat assembleDebug
```

3. Cài APK lên thiết bị ARM thật (khuyến nghị RAM ≥ 4 GB) — không đánh giá hiệu năng qua emulator x86

## Cấu trúc mã nguồn

- `ImageRestorer.kt` — wrapper TFLite khôi phục: load model, tiling, benchmark có hủy/tiến độ
- `YoloDetector.kt` — wrapper YOLOv8n: detect 640×640, NMS, vẽ box, 80 lớp COCO
- `MapEvaluator.kt` — mAP@50 theo giao thức 101-point interpolation của COCO
- `MainActivity.kt` — UI Compose tiếng Việt

## Lưu ý hiệu năng quan trọng

Mô hình là transformer nghiên cứu hàng chục triệu tham số — không phải model tối ưu mobile. Footprint bộ nhớ khi inference gấp 3–5× kích thước model do op `Erf` bắt buộc TensorFlow Flex runtime. Thiết bị thiếu RAM sẽ chậm bất thường do swap — xem phân tích đầy đủ trong [báo cáo kiểm thử](BAO_CAO_KIEM_THU.md).
