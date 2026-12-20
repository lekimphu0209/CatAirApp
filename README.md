# CatAirApp

Android app khôi phục ảnh bằng model Cat-AIR / PromptXRestormer (TFLite fp32, tile 256x256).
Bài tập lớn môn Phát triển ứng dụng di động — mô hình all-in-one image restoration.

## Cài đặt

1. Mở thư mục này bằng **Android Studio** (Hedgehog+).
2. Copy 2 file model vào `app/src/main/assets/`:
   - `catair_fp32_256.tflite` — model khôi phục ảnh (convert từ ONNX, xem `Cat-AIR/export/colab_convert_tflite.ipynb`)
   - `yolov8n_fp32.tflite` — model detection YOLOv8n cho đánh giá mAP
3. Sync Gradle → Run trên máy thật (GPU delegate cần thiết bị thật, emulator hạn chế).

## Tính năng

- **Khôi phục ảnh**: Pick ảnh từ gallery → Restore. Ảnh tự động cắt tile 256x256,
  khôi phục từng mảnh rồi ghép lại đúng kích thước gốc (theo yêu cầu đề bài).
- **Chọn backend**: **CPU** / **GPU+CPU fallback** / **GPU only** — tương ứng 3 tình huống
  chạy hoàn toàn CPU, một phần GPU, hoặc GPU theo yêu cầu đề.
- **Benchmark**: warm-up 5 lần + chạy 50 lần lấy trung bình, hiển thị mean/min/max ms ngay trên app.
- **Lưu kết quả**: nút Save output → ảnh restored vào `Pictures/CatAIR`.
- **Đánh giá YOLO mAP**: chọn ảnh clean reference (ảnh gốc trước suy thoái) làm pseudo ground truth,
  chạy YOLOv8n detection trên ảnh degraded và ảnh restored, tính mAP@50 của từng ảnh,
  vẽ bounding box trực quan — xem ngay việc khôi phục cải thiện detection thế nào.

## File chính

- `ImageRestorer.kt` — wrapper TFLite model khôi phục (load model, tiling 256x256, benchmark).
- `YoloDetector.kt` — wrapper YOLOv8n TFLite (detect 640x640, NMS, vẽ box, 80 lớp COCO).
- `MapEvaluator.kt` — tính mAP@50 theo giao thức 101-point interpolation của COCO.
- `MainActivity.kt` — UI Compose (pick ảnh, restore, benchmark, evaluate, save).
- `HUONG_DAN_SU_DUNG.txt` — hướng dẫn sử dụng chi tiết bằng tiếng Việt.

## Pipeline chuyển đổi model

1. `Cat-AIR/export/export_onnx.py` — load checkpoint `promptxrestormer`, verify forward pass,
   export ONNX opset 17 input cố định 1x3x256x256 (đã verify khớp PyTorch, max-diff ~2e-5).
2. `Cat-AIR/export/convert_tflite.py` hoặc notebook `colab_convert_tflite.ipynb` — convert
   ONNX → SavedModel → TFLite fp32 (builtin ops, tương thích GPU delegate), verify lại bằng
   test vectors (PSNR/max-diff so với PyTorch).
3. Copy `.tflite` vào assets → build APK.

## Test

- Ảnh test 5 loại suy thoái có sẵn trong `Cat-AIR/test_images/`:
  blur, haze, lowlight, noise, rain (mỗi loại 4-5 ảnh).
- Quy trình test: chụp/copy ảnh degraded vào điện thoại → Restore → Evaluate mAP
  với clean reference tương ứng.
