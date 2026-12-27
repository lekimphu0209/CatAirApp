# Cat-AIR — Hướng dẫn sử dụng

**Ứng dụng khôi phục ảnh phục vụ nhận diện đối tượng trên Android**

Phiên bản 1.0 — tháng 12/2026

---

## 1. Giới thiệu

Cat-AIR khôi phục ảnh bị suy giảm chất lượng (nhiễu, mờ, thiếu sáng, mưa, sương) bằng mô hình học sâu **PromptXRestormer** chạy hoàn toàn **trên thiết bị**, không cần mạng.

Giá trị cốt lõi: **cải thiện độ chính xác nhận diện đối tượng**. Ảnh nhiễu khiến YOLO không phát hiện được gì; sau khôi phục, đối tượng được nhận ra với độ tin cậy cao. Ứng dụng tích hợp công cụ đo lường định lượng (YOLO + mAP@50) để kiểm chứng.

### Tính năng chính

- Khôi phục ảnh bằng transformer TFLite fp32, xử lý theo tile 256×256
- Ba chế độ xử lý: CPU, GPU+CPU, GPU
- Đo hiệu năng inference có tiến độ trực quan và nút hủy
- Đánh giá định lượng YOLOv8n + mAP@50 với ảnh gốc tham chiếu
- Lưu kết quả vào thư viện (`Pictures/CatAIR`)
- Nút **Hủy** cho mọi tác vụ dài
- Hoàn toàn offline

## 2. Yêu cầu hệ thống

| Mục | Tối thiểu | Khuyến nghị |
|-----|-----------|-------------|
| Android | 10 (API 29) | Android 12+ |
| RAM trống | 1,5 GB | 3 GB+ |
| Bộ nhớ trống | 1,5 GB | 2 GB |
| Phần cứng | CPU 4 nhân | CPU 8 nhân / GPU hỗ trợ OpenCL |

> **Lưu ý hiệu năng:** mô hình khôi phục là transformer lớn của nghiên cứu, không phải mô hình tối ưu cho mobile. Xem mục 5 cho kỳ vọng thực tế.

## 3. Cài đặt

Cài APK trực tiếp trên điện thoại, hoặc qua ADB:

```powershell
adb install -r app-debug.apk
```

Build từ mã nguồn (cần JDK 17, Android SDK 36):

```powershell
cd CatAirApp
.\gradlew.bat assembleDebug
# APK: app\build\outputs\apk\debug\app-debug.apk
```

## 4. Hướng dẫn sử dụng chi tiết

### 4.1. Khôi phục một ảnh

1. **Chọn chế độ xử lý** (hàng chip trên cùng):
   - `CPU` — an toàn, hoạt động trên mọi thiết bị
   - `GPU+CPU` — thử GPU trước, tự fallback về CPU cho op không hỗ trợ *(khuyến nghị thử đầu tiên)*
   - `GPU` — chỉ GPU; nhanh nhất nếu phần cứng hỗ trợ, nhưng có thể lỗi trên máy không tương thích
2. Bấm **Chọn ảnh** → chọn ảnh nhiễu từ thư viện
3. Bấm **Khôi phục** — trạng thái hiển thị tiến độ từng tile và thời gian đã chạy
4. Chờ đến khi trạng thái báo `Hoàn tất trong Xs` — ảnh kết quả hiển thị ở cuối trang
5. Bấm **Lưu kết quả** để lưu vào thư viện

> Ảnh được xử lý theo tile 256×256. Ảnh càng lớn càng nhiều tile, thời gian tỷ lệ thuận với diện tích ảnh. Ví dụ ảnh 1080×2400 gồm 50 tile.

### 4.2. Hủy tác vụ đang chạy

Khi đang khôi phục hoặc đo hiệu năng, bên cạnh thanh tiến trình có nút **Hủy**. Do inference chạy native không thể ngắt giữa chừng, hủy có hiệu lực **ngay sau tile/lần chạy hiện tại kết thúc** — thường trong vòng một inference.

![Nút Hủy khi tác vụ đang chạy](test-results/screenshot_nut_huy.png)

### 4.3. Đo hiệu năng thiết bị

Bấm **Đo hiệu năng** (cần đã chọn ảnh). Ứng dụng chạy 5 lượt khởi động (warm-up) + 50 lượt đo theo đúng yêu cầu đề bài trên một tile, hiển thị tiến độ từng lần, rồi báo thống kê:

```
CPU (XNNPACK) | tile 256x256 | 5 khởi động + 50 lần chạy
TB 158027.2 ms | min 113446.0 | max 180659.4
```

*(Số liệu thật đo trên emulator x86 6 GB)*

![Kết quả đo hiệu năng thực tế](test-results/screenshot_benchmark_ket_qua.png)

Ý nghĩa: thời gian **trung bình/min/max** mỗi inference (ms). Chia cho 1000 ra giây — đây chính là thời gian xử lý **mỗi tile** khi khôi phục. Nhân với số tile của ảnh để ước lượng tổng thời gian.

### 4.4. Đánh giá chất lượng bằng YOLO + mAP

Đây là tính năng kiểm chứng giá trị khôi phục:

1. *(Tùy chọn nhưng khuyến nghị)* Bấm **Chọn ảnh gốc** — chọn ảnh sạch tương ứng trước khi bị nhiễu
2. Bấm **Đánh giá mAP** — ứng dụng chạy YOLOv8n trên ảnh nhiễu và ảnh đã khôi phục, vẽ bounding box lên cả hai
3. Kết quả hiển thị:
   - Không có ảnh gốc: số đối tượng và độ tin cậy trung bình của từng ảnh
   - Có ảnh gốc: **mAP@50** của ảnh nhiễu và ảnh khôi phục so với detection trên ảnh gốc (pseudo ground truth), kèm điểm AP theo từng lớp

Kết quả điển hình trên bộ test mèo/nhiễu: ảnh nhiễu mAP@50 ≈ 0 (mất hoàn toàn đối tượng), ảnh khôi phục mAP@50 cao trở lại — minh chứng khôi phục phục vụ nhận diện.

## 5. Hiệu năng — kỳ vọng thực tế

### 5.1. Bản chất mô hình

Cat-AIR dùng **PromptXRestormer** — transformer khôi phục ảnh chất lượng cao từ nghiên cứu, với mức tính toán rất lớn mỗi tile 256×256. Đây **không phải** mô hình thiết kế cho mobile real-time. Số đo tham chiếu trên CPU desktop (i7-9850H, 6 luồng, đầy đủ AVX2):

| Phép đo | Giá trị |
|---------|---------|
| 1 inference fp32 (1 tile 256×256) | **≈ 9,6 giây** |
| Ảnh 512×512 (4 tile) | ≈ 40 giây |
| Ảnh 1080×2400 (50 tile) | ≈ 8 phút |

Trên điện thoại ARM thật, thời gian có thể tương đương hoặc chậm hơn tùy chip. **Hãy dùng tính năng Đo hiệu năng trong app để biết chính xác trên thiết bị của bạn** — đây là mục đích của tính năng này.

### 5.2. Vì sao các hướng tối ưu model đều không giúp được

Trong quá trình phân tích, các phương án đã được đo lường định lượng và loại bỏ:

- **fp16** — giảm nửa bộ nhớ nhưng **không nhanh hơn** trên CPU x86 (không có fp16 arithmetic native; thực đo 10,7s vs 9,6s của fp32). Trên thiết bị ARM hiện đại fp16 có thể giúp qua GPU/NPU delegate, nhưng không phải CPU
- **int8 dynamic-range quantization** — **chậm hơn fp32** (15,8s vs 9,6s) do kernel int8 không tối ưu cho kiến trúc transformer này, đồng thời giảm chất lượng (PSNR 44,8 vs 46,0 dB)
- Kết luận: với kiến trúc hiện tại, **không có shortcut** — tốc độ bị giới hạn bởi khối lượng tính toán của chính mô hình

### 5.3. Vấn đề bộ nhớ — quan trọng nhất với thiết bị yếu

Khi inference, bộ nhớ chiếm dụng **gấp 3–5 lần kích thước file model** do nhiều runtime cùng giữ bản sao trọng số (file mmap + XNNPACK repack + TensorFlow Flex cho op Erf). Với model fp32 201 MB, footprint thực tế ~1–1,5 GB trong lúc chạy.

**Hệ quả thực tế:** thiết bị/emulator ít RAM sẽ bị swap thrashing — inference chậm gấp 10–50 lần bình thường (vài phút mỗi tile thay vì vài giây). Dấu hiệu nhận biết: inference tile đầu tiên mất hàng phút, máy nóng, đầy RAM.

**Khuyến nghị:**
- Thiết bị thật: cần **RAM trống ≥ 1,5 GB** khi chạy (đóng app khác trước)
- Emulator x86: cấu hình **RAM ≥ 6 GB** (hệ thống Android chiếm ~2,5 GB nền)
- Nếu máy yếu: resize ảnh nhỏ trước khi khôi phục để giảm số tile

### 5.4. Khi nào dùng chế độ nào

| Tình huống | Chế độ khuyến nghị |
|-----------|-------------------|
| Thiết bị ARM đời mới có GPU mạnh | GPU+CPU (thử GPU pure nếu ổn định) |
| Emulator x86 / thiết bị cũ | CPU |
| Không chắc chắn | Chạy Đo hiệu năng ở cả 2 chế độ, so sánh rồi chọn |

## 6. Xử lý sự cố

| Triệu chứng | Nguyên nhân | Cách xử lý |
|------------|-------------|-----------|
| Khôi phục mất hàng phút mỗi tile | Thiếu RAM, swap thrashing | Đóng app khác; dùng máy/emulator nhiều RAM hơn; resize ảnh nhỏ hơn |
| "Tải model thất bại" | Thiếu file model trong assets | Đảm bảo catair_fp32_256.tflite có trong app/src/main/assets/ rồi build lại |
| Chế độ GPU bị crash/lỗi | GPU delegate không tương thích thiết bị | Chuyển về CPU hoặc GPU+CPU |
| Benchmark chạy rất lâu | Đúng thiết kế: 55 inference (5 warm-up + 50 đo) theo yêu cầu đề bài | Theo dõi tiến độ x/55 trên màn hình; có thể bấm Hủy bất cứ lúc nào — kết quả tính trên các lần đã chạy |
| Bấm Hủy không dừng ngay | Inference native không ngắt được giữa chừng | Hủy có hiệu lực sau khi tile hiện tại xong — hành vi thiết kế |
| Ảnh đầu ra bị chia ô rõ rệt | Model xử lý độc lập từng tile | Giới hạn kiến trúc tile-based hiện tại |
| YOLO vẫn không phát hiện gì sau khôi phục | Nhiễu nặng vượt khả năng khôi phục | Kiểm tra bằng mAP với ảnh gốc — giới hạn của mô hình |

## 7. Câu hỏi thường gặp

**Vì sao khôi phục chậm hơn các app xử lý ảnh khác?**
App chạy transformer nghiên cứu hàng chục triệu tham số trực tiếp trên thiết bị — khác hẳn app dùng filter truyền thống hoặc xử lý cloud. Đổi lại: chất lượng cao, offline hoàn toàn, không gửi ảnh đi đâu.

**Có nén ảnh đầu ra không?**
Không — output lưu PNG lossless vào Pictures/CatAIR.

**App có gửi dữ liệu ra ngoài không?**
Không. Mọi xử lý on-device, app không khai báo quyền Internet.

**Vì sao APK nặng?**
APK debug chứa model 201 MB + native lib cho đủ 4 kiến trúc CPU (arm64/armv7/x86/x86_64). Khi phát hành nên dùng APK split theo ABI hoặc App Bundle — kích thước mỗi thiết bị giảm còn ~1/3.

## 8. Ghi chú kỹ thuật (cho developer)

- Pipeline: ảnh → chia tile 256×256 → normalize [0,1] → TFLite fp32 → ghép tile
- Model chứa op Erf không có trong TFLite builtin → bắt buộc Select TF Ops (tensorflow-lite-select-tf-ops), runtime Flex xử lý 59/4806 node — nguyên nhân chính của memory duplication và một phần chi phí inference
- Hướng tối ưu tương lai (cần train/export lại model, ngoài phạm vi app): thay GELU bằng xấp xỉ tanh hoặc ReLU để loại bỏ Flex ops — giảm mạnh memory footprint và cho phép GPU delegate nhận toàn bộ đồ thị
- XNNPACK threads = số nhân CPU khả dụng (Runtime.availableProcessors)
- Benchmark: scale ảnh về 1 tile, 1 warmup + 5 runs, đo elapsedRealtimeNanos quanh interpreter.run

---

*Tài liệu đi kèm phiên bản debug. Số liệu hiệu năng trích từ đo lường thực tế trong quá trình phát triển (mục 5).*
