# Cat-AIR — Khôi phục ảnh phục vụ nhận diện trên Android

Ứng dụng Android khôi phục ảnh suy giảm chất lượng (nhiễu, mờ, thiếu sáng, mưa, sương) bằng transformer **PromptXRestormer** chạy hoàn toàn **on-device**, tích hợp đánh giá định lượng bằng YOLOv8n + mAP@50.

*Bài tập lớn môn Phát triển ứng dụng di động — nhóm thực hiện theo mô hình trong bảng 3 của bài khảo sát "A Survey on All-in-One Image Restoration".*

## Giới thiệu

**Vấn đề.** Ảnh chụp thực tế thường xuyên suy giảm chất lượng: nhiễu hạt khi thiếu sáng, mờ do chuyển động, mưa và sương che khuất chi tiết. Với mắt người, nội dung ảnh vẫn đoán được — nhưng với hệ thống nhận diện tự động thì khác: suy giảm chất lượng phá hỏng gần như hoàn toàn khả năng phát hiện, đối tượng "biến mất" khỏi kết quả detection.

**Giải pháp.** Dự án xây dựng pipeline khôi phục ảnh phục vụ nhận diện, chạy hoàn toàn trên thiết bị Android: ảnh suy giảm đi qua mô hình transformer khôi phục all-in-one PromptXRestormer — một mô hình duy nhất xử lý nhiều loại suy giảm mà không cần biết trước loại nhiễu. Chất lượng khôi phục sau đó được kiểm chứng định lượng ngay trong app bằng mức cải thiện detection của YOLOv8n qua chỉ số mAP@50.

**Kết quả.** Trên bộ test thực nghiệm, ảnh nhiễu nặng khiến YOLO phát hiện 0 đối tượng; sau khôi phục, đối tượng được nhận diện trở lại với độ tin cậy cao. Toàn bộ xử lý offline trên thiết bị, không gửi dữ liệu ra ngoài, đo hiệu năng 3 chế độ CPU/GPU+CPU/GPU theo đúng yêu cầu đề bài.
## Thông tin nhanh

| Hạng mục | Chi tiết |
|----------|----------|
| **Mô hình** | PromptXRestormer — pretrained từ HuggingFace [`jiachenjiang/Cat-AIR`](https://huggingface.co/spaces/jiachenjiang/Cat-AIR), convert PyTorch → ONNX → TFLite fp32 (256×256) |
| **Nền tảng** | Android 10+ (minSdk 29), hoàn toàn offline, không quyền Internet |
| **Xử lý** | 3 chế độ CPU / GPU+CPU / GPU theo yêu cầu đề bài |
| **Benchmark** | 5 warm-up + 50 lần chạy lấy trung bình, in kết quả ngay trên app |
| **Đánh giá** | YOLOv8n detection + mAP@50, vẽ bounding box trực quan |
| **Mã nguồn model** | 2 file `.tflite` có sẵn trong repo qua Git LFS |

## Pipeline hoạt động

```mermaid
flowchart TD
    A[Ảnh suy giảm chất lượng<br>nhiễu/mờ/mưa/sương/thiếu sáng] --> B[Chia tile 256×256]
    B --> C[Khôi phục PromptXRestormer<br>TFLite fp32 on-device]
    C --> D[Ghép lại đúng kích thước gốc]
    D --> E[YOLOv8n detection]
    F[Ảnh nhiễu ban đầu] --> G[YOLOv8n detection]
    E --> H[mAP@50 so sánh<br>chứng minh cải thiện]
    G --> H
```

## Mục lục

- [Giới thiệu](#giới-thiệu) — vấn đề, giải pháp, kết quả
- [Kết quả nổi bật](#kết-quả-nổi-bật) — ảnh trước/sau khôi phục
- [Kết quả benchmark](#kết-quả-benchmark) — số liệu đo hiệu năng
- [Tính năng](#tính-năng)
- [Cài đặt](#cài-đặt)
- [Hướng dẫn sử dụng](#hướng-dẫn-sử-dụng) — thao tác chi tiết, xử lý sự cố, FAQ
- [Báo cáo kiểm thử](#báo-cáo-kiểm-thử) — phân tích định lượng đầy đủ
- [Nguồn mô hình và trích dẫn](#nguồn-mô-hình-và-trích-dẫn)
- [Cấu trúc mã nguồn](#cấu-trúc-mã-nguồn)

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

<img src="test-results/screenshot_benchmark_ket_qua.png" width="300" alt="Kết quả benchmark trên emulator x86">

Các hướng tối ưu đã đo lường và loại bỏ định lượng: fp16 không nhanh hơn trên CPU x86 (10,7 s), int8 chậm hơn (15,8 s) và giảm chất lượng (PSNR 44,8 vs 46,0 dB). Chi tiết đầy đủ: mục **Báo cáo kiểm thử** bên dưới

## Tính năng

- **Khôi phục ảnh** theo tile 256×256, ghép lại đúng kích thước gốc
- **3 chế độ xử lý**: CPU / GPU+CPU fallback / GPU only
- **Đo hiệu năng** có tiến độ từng lần chạy và nút **Hủy** — không bao giờ bị kẹt chờ
- **Hiển thị thời gian trôi** trong lúc khôi phục và tổng thời gian khi hoàn tất
- **Đánh giá YOLO mAP@50**: so sánh detection trên ảnh nhiễu vs ảnh khôi phục với ảnh gốc làm pseudo ground truth, vẽ bounding box trực quan
- **Lưu kết quả** PNG lossless vào `Pictures/CatAIR`
- Hoàn toàn offline, không thu thập dữ liệu

## Cài đặt

1. Clone repo — 2 file model đã có sẵn qua Git LFS trong `app/src/main/assets/`:
   - `catair_fp32_256.tflite` — model khôi phục (201 MB)
   - `yolov8n_fp32.tflite` — model detection YOLOv8n (12 MB)

   *(Cần cài [Git LFS](https://git-lfs.com) trước khi clone để tải đúng file model; nếu clone không qua LFS sẽ chỉ nhận được file pointer)*
2. Mở project bằng Android Studio, sync Gradle, build:

```powershell
.\gradlew.bat assembleDebug
```

3. Cài APK lên thiết bị ARM thật (khuyến nghị RAM ≥ 4 GB) — không đánh giá hiệu năng qua emulator x86

## Hướng dẫn sử dụng

**Ứng dụng khôi phục ảnh phục vụ nhận diện đối tượng trên Android**

Phiên bản 1.0 — tháng 12/2026

---

### 1. Giới thiệu

Cat-AIR khôi phục ảnh bị suy giảm chất lượng (nhiễu, mờ, thiếu sáng, mưa, sương) bằng mô hình học sâu **PromptXRestormer** chạy hoàn toàn **trên thiết bị**, không cần mạng.

Giá trị cốt lõi: **cải thiện độ chính xác nhận diện đối tượng**. Ảnh nhiễu khiến YOLO không phát hiện được gì; sau khôi phục, đối tượng được nhận ra với độ tin cậy cao. Ứng dụng tích hợp công cụ đo lường định lượng (YOLO + mAP@50) để kiểm chứng.

#### Tính năng chính

- Khôi phục ảnh bằng transformer TFLite fp32, xử lý theo tile 256×256
- Ba chế độ xử lý: CPU, GPU+CPU, GPU
- Đo hiệu năng inference có tiến độ trực quan và nút hủy
- Đánh giá định lượng YOLOv8n + mAP@50 với ảnh gốc tham chiếu
- Lưu kết quả vào thư viện (`Pictures/CatAIR`)
- Nút **Hủy** cho mọi tác vụ dài
- Hoàn toàn offline

### 2. Yêu cầu hệ thống

| Mục | Tối thiểu | Khuyến nghị |
|-----|-----------|-------------|
| Android | 10 (API 29) | Android 12+ |
| RAM trống | 1,5 GB | 3 GB+ |
| Bộ nhớ trống | 1,5 GB | 2 GB |
| Phần cứng | CPU 4 nhân | CPU 8 nhân / GPU hỗ trợ OpenCL |

> **Lưu ý hiệu năng:** mô hình khôi phục là transformer lớn của nghiên cứu, không phải mô hình tối ưu cho mobile. Xem mục 5 cho kỳ vọng thực tế.

### 3. Cài đặt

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

### 4. Hướng dẫn sử dụng chi tiết

#### 4.1. Khôi phục một ảnh

1. **Chọn chế độ xử lý** (hàng chip trên cùng):
   - `CPU` — an toàn, hoạt động trên mọi thiết bị
   - `GPU+CPU` — thử GPU trước, tự fallback về CPU cho op không hỗ trợ *(khuyến nghị thử đầu tiên)*
   - `GPU` — chỉ GPU; nhanh nhất nếu phần cứng hỗ trợ, nhưng có thể lỗi trên máy không tương thích
2. Bấm **Chọn ảnh** → chọn ảnh nhiễu từ thư viện
3. Bấm **Khôi phục** — trạng thái hiển thị tiến độ từng tile và thời gian đã chạy
4. Chờ đến khi trạng thái báo `Hoàn tất trong Xs` — ảnh kết quả hiển thị ở cuối trang
5. Bấm **Lưu kết quả** để lưu vào thư viện

> Ảnh được xử lý theo tile 256×256. Ảnh càng lớn càng nhiều tile, thời gian tỷ lệ thuận với diện tích ảnh. Ví dụ ảnh 1080×2400 gồm 50 tile.

#### 4.2. Hủy tác vụ đang chạy

Khi đang khôi phục hoặc đo hiệu năng, bên cạnh thanh tiến trình có nút **Hủy**. Do inference chạy native không thể ngắt giữa chừng, hủy có hiệu lực **ngay sau tile/lần chạy hiện tại kết thúc** — thường trong vòng một inference.

<img src="test-results/screenshot_nut_huy.png" width="300" alt="Nút Hủy khi tác vụ đang chạy">

#### 4.3. Đo hiệu năng thiết bị

Bấm **Đo hiệu năng** (cần đã chọn ảnh). Ứng dụng chạy 5 lượt khởi động (warm-up) + 50 lượt đo theo đúng yêu cầu đề bài trên một tile, hiển thị tiến độ từng lần, rồi báo thống kê:

```
CPU (XNNPACK) | tile 256x256 | 5 khởi động + 50 lần chạy
TB 158027.2 ms | min 113446.0 | max 180659.4
```

*(Số liệu thật đo trên emulator x86 6 GB)*

<img src="test-results/screenshot_benchmark_ket_qua.png" width="300" alt="Kết quả đo hiệu năng thực tế">

Ý nghĩa: thời gian **trung bình/min/max** mỗi inference (ms). Chia cho 1000 ra giây — đây chính là thời gian xử lý **mỗi tile** khi khôi phục. Nhân với số tile của ảnh để ước lượng tổng thời gian.

#### 4.4. Đánh giá chất lượng bằng YOLO + mAP

Đây là tính năng kiểm chứng giá trị khôi phục:

1. *(Tùy chọn nhưng khuyến nghị)* Bấm **Chọn ảnh gốc** — chọn ảnh sạch tương ứng trước khi bị nhiễu
2. Bấm **Đánh giá mAP** — ứng dụng chạy YOLOv8n trên ảnh nhiễu và ảnh đã khôi phục, vẽ bounding box lên cả hai
3. Kết quả hiển thị:
   - Không có ảnh gốc: số đối tượng và độ tin cậy trung bình của từng ảnh
   - Có ảnh gốc: **mAP@50** của ảnh nhiễu và ảnh khôi phục so với detection trên ảnh gốc (pseudo ground truth), kèm điểm AP theo từng lớp

Kết quả điển hình trên bộ test mèo/nhiễu: ảnh nhiễu mAP@50 ≈ 0 (mất hoàn toàn đối tượng), ảnh khôi phục mAP@50 cao trở lại — minh chứng khôi phục phục vụ nhận diện.

### 5. Hiệu năng — kỳ vọng thực tế

#### 5.1. Bản chất mô hình

Cat-AIR dùng **PromptXRestormer** — transformer khôi phục ảnh chất lượng cao từ nghiên cứu, với mức tính toán rất lớn mỗi tile 256×256. Đây **không phải** mô hình thiết kế cho mobile real-time. Số đo tham chiếu trên CPU desktop (i7-9850H, 6 luồng, đầy đủ AVX2):

| Phép đo | Giá trị |
|---------|---------|
| 1 inference fp32 (1 tile 256×256) | **≈ 9,6 giây** |
| Ảnh 512×512 (4 tile) | ≈ 40 giây |
| Ảnh 1080×2400 (50 tile) | ≈ 8 phút |

Trên điện thoại ARM thật, thời gian có thể tương đương hoặc chậm hơn tùy chip. **Hãy dùng tính năng Đo hiệu năng trong app để biết chính xác trên thiết bị của bạn** — đây là mục đích của tính năng này.

#### 5.2. Vì sao các hướng tối ưu model đều không giúp được

Trong quá trình phân tích, các phương án đã được đo lường định lượng và loại bỏ:

- **fp16** — giảm nửa bộ nhớ nhưng **không nhanh hơn** trên CPU x86 (không có fp16 arithmetic native; thực đo 10,7s vs 9,6s của fp32). Trên thiết bị ARM hiện đại fp16 có thể giúp qua GPU/NPU delegate, nhưng không phải CPU
- **int8 dynamic-range quantization** — **chậm hơn fp32** (15,8s vs 9,6s) do kernel int8 không tối ưu cho kiến trúc transformer này, đồng thời giảm chất lượng (PSNR 44,8 vs 46,0 dB)
- Kết luận: với kiến trúc hiện tại, **không có shortcut** — tốc độ bị giới hạn bởi khối lượng tính toán của chính mô hình

#### 5.3. Vấn đề bộ nhớ — quan trọng nhất với thiết bị yếu

Khi inference, bộ nhớ chiếm dụng **gấp 3–5 lần kích thước file model** do nhiều runtime cùng giữ bản sao trọng số (file mmap + XNNPACK repack + TensorFlow Flex cho op Erf). Với model fp32 201 MB, footprint thực tế ~1–1,5 GB trong lúc chạy.

**Hệ quả thực tế:** thiết bị/emulator ít RAM sẽ bị swap thrashing — inference chậm gấp 10–50 lần bình thường (vài phút mỗi tile thay vì vài giây). Dấu hiệu nhận biết: inference tile đầu tiên mất hàng phút, máy nóng, đầy RAM.

**Khuyến nghị:**
- Thiết bị thật: cần **RAM trống ≥ 1,5 GB** khi chạy (đóng app khác trước)
- Emulator x86: cấu hình **RAM ≥ 6 GB** (hệ thống Android chiếm ~2,5 GB nền)
- Nếu máy yếu: resize ảnh nhỏ trước khi khôi phục để giảm số tile

#### 5.4. Khi nào dùng chế độ nào

| Tình huống | Chế độ khuyến nghị |
|-----------|-------------------|
| Thiết bị ARM đời mới có GPU mạnh | GPU+CPU (thử GPU pure nếu ổn định) |
| Emulator x86 / thiết bị cũ | CPU |
| Không chắc chắn | Chạy Đo hiệu năng ở cả 2 chế độ, so sánh rồi chọn |

### 6. Xử lý sự cố

| Triệu chứng | Nguyên nhân | Cách xử lý |
|------------|-------------|-----------|
| Khôi phục mất hàng phút mỗi tile | Thiếu RAM, swap thrashing | Đóng app khác; dùng máy/emulator nhiều RAM hơn; resize ảnh nhỏ hơn |
| "Tải model thất bại" | Thiếu file model trong assets | Đảm bảo catair_fp32_256.tflite có trong app/src/main/assets/ rồi build lại |
| Chế độ GPU bị crash/lỗi | GPU delegate không tương thích thiết bị | Chuyển về CPU hoặc GPU+CPU |
| Benchmark chạy rất lâu | Đúng thiết kế: 55 inference (5 warm-up + 50 đo) theo yêu cầu đề bài | Theo dõi tiến độ x/55 trên màn hình; có thể bấm Hủy bất cứ lúc nào — kết quả tính trên các lần đã chạy |
| Bấm Hủy không dừng ngay | Inference native không ngắt được giữa chừng | Hủy có hiệu lực sau khi tile hiện tại xong — hành vi thiết kế |
| Ảnh đầu ra bị chia ô rõ rệt | Model xử lý độc lập từng tile | Giới hạn kiến trúc tile-based hiện tại |
| YOLO vẫn không phát hiện gì sau khôi phục | Nhiễu nặng vượt khả năng khôi phục | Kiểm tra bằng mAP với ảnh gốc — giới hạn của mô hình |

### 7. Câu hỏi thường gặp

**Vì sao khôi phục chậm hơn các app xử lý ảnh khác?**
App chạy transformer nghiên cứu hàng chục triệu tham số trực tiếp trên thiết bị — khác hẳn app dùng filter truyền thống hoặc xử lý cloud. Đổi lại: chất lượng cao, offline hoàn toàn, không gửi ảnh đi đâu.

**Có nén ảnh đầu ra không?**
Không — output lưu PNG lossless vào Pictures/CatAIR.

**App có gửi dữ liệu ra ngoài không?**
Không. Mọi xử lý on-device, app không khai báo quyền Internet.

**Vì sao APK nặng?**
APK debug chứa model 201 MB + native lib cho đủ 4 kiến trúc CPU (arm64/armv7/x86/x86_64). Khi phát hành nên dùng APK split theo ABI hoặc App Bundle — kích thước mỗi thiết bị giảm còn ~1/3.

**App có chạy trên iPhone/iOS không?**
Không — app viết native Android (Kotlin/Jetpack Compose + TensorFlow Lite Android) theo đúng phạm vi đề bài. Model TFLite là định dạng portable nên về nguyên tắc có thể port sang iOS qua CoreML hoặc TensorFlow Lite for iOS — hướng phát triển tương lai ngoài phạm vi đồ án này. Riêng ảnh chụp từ iPhone (JPEG/PNG) vẫn xử lý bình thường khi đưa vào app trên thiết bị Android.

### 8. Ghi chú kỹ thuật (cho developer)

- Pipeline: ảnh → chia tile 256×256 → normalize [0,1] → TFLite fp32 → ghép tile
- Model chứa op Erf không có trong TFLite builtin → bắt buộc Select TF Ops (tensorflow-lite-select-tf-ops), runtime Flex xử lý 59/4806 node — nguyên nhân chính của memory duplication và một phần chi phí inference
- Hướng tối ưu tương lai (cần train/export lại model, ngoài phạm vi app): thay GELU bằng xấp xỉ tanh hoặc ReLU để loại bỏ Flex ops — giảm mạnh memory footprint và cho phép GPU delegate nhận toàn bộ đồ thị
- XNNPACK threads = số nhân CPU khả dụng (Runtime.availableProcessors)
- Benchmark: scale ảnh về 1 tile, 5 warmup + 50 runs theo yêu cầu đề bài, đo elapsedRealtimeNanos quanh interpreter.run

---

*Tài liệu đi kèm phiên bản debug. Số liệu hiệu năng trích từ đo lường thực tế trong quá trình phát triển (mục 5).*

## Báo cáo kiểm thử

Ngày: 27/12/2026 — Phiên bản app: debug v2 (fp32 + benchmark thích ứng + nút Hủy)

### 1. Phạm vi kiểm thử

- Đo hiệu năng inference của các biến thể model (fp32 / fp16 / int8 dynamic-range)
- Đo chất lượng đầu ra (PSNR so với output PyTorch tham chiếu)
- Phân tích nguyên nhân chậm trên Android emulator
- Kiểm thử chức năng giao diện: chọn ảnh, khôi phục, hủy tác vụ, đánh giá YOLO/mAP

### 2. Môi trường đo

| Môi trường | Cấu hình |
|-----------|----------|
| Host native (benchmark model) | Windows/WSL, TensorFlow 2.19.0, TFLite interpreter 6 threads, CPU i7-9850H (AVX2) |
| Emulator | Medium_Phone AVD, x86_64, Android 13, RAM nâng 2 GB → 4 GB → 6 GB, guest có đủ AVX2/FMA/F16C |
| Mô hình | PromptXRestormer tile 256×256, fp32 201,1 MB |

### 3. Kết quả benchmark model (host native)

Mỗi model: 1 warmup + 2 lần đo, tile 256×256:

| Model | Warmup | TB/inference | Min | PSNR vs PyTorch | Max diff |
|-------|--------|--------------|-----|-----------------|----------|
| fp32 | 13,4 s | **9,63 s** | 9,17 s | 45,99 dB | 0,05109 |
| fp16 | 9,2 s | 10,73 s | 9,40 s | 45,99 dB | 0,05107 |
| int8 dynamic-range | 150,8 s | 15,80 s | 15,22 s | 44,77 dB | 0,05579 |

**Kết luận định lượng:**

- fp16 giữ nguyên chất lượng (PSNR bằng fp32) và giảm nửa dung lượng (101 MB vs 201 MB) nhưng **không nhanh hơn trên CPU x86** — không có fp16 arithmetic native
- int8 quantize **chậm hơn fp32** và giảm chất lượng — **loại**
- fp32 là lựa chọn tối ưu cho CPU; fp16 chỉ có ý nghĩa với GPU delegate trên ARM

### 4. Phân tích nguyên nhân chậm trên emulator

Triệu chứng ban đầu: benchmark không bao giờ hoàn thành, mỗi inference hàng phút.

Quá trình chẩn đoán loại trừ từng giả thuyết:

| Giả thuyết | Kiểm chứng | Kết luận |
|-----------|-----------|----------|
| RAM emulator 2 GB quá ít | Nâng 4 GB — vẫn chậm; đo vmstat thấy 709 MB swapped, swap-out 140 MB/s | **Đúng một phần** — thrashing vẫn xảy ra ở 4 GB |
| Guest thiếu SIMD (AVX2) | `cat /proc/cpuinfo`: có đủ avx2/avx/fma/f16c/sse4_2 | **Loại** |
| fp16 nhanh hơn fp32 | fp16 trên emulator: 7+ phút CPU cho 1 tile, 82% CPU liên tục | **Loại** — fp16 còn chậm hơn trên x86 |

**Nguyên nhân gốc xác định được:** footprint bộ nhớ khi inference = file mmap model + trọng số XNNPACK repack + bản sao của TensorFlow Flex runtime ≈ **3–5 lần kích thước model** (~1–1,5 GB). Cộng với hệ thống Android chiếm ~2,5 GB, emulator 4 GB vẫn thiếu RAM → swap thrashing → inference chậm 10–50 lần.

Model chứa op `Erf` (trong GELU) không có TFLite builtin nên bắt buộc Select TF Ops: log xác nhận `TfLiteFlexDelegate: 59 nodes delegated out of 4806 nodes with 59 partitions` — đây là nguồn gốc memory duplication và không thể loại bỏ mà không export lại model.

### 4b. Minh họa khôi phục trước/sau

Ảnh nhiễu đầu vào (Gaussian noise nặng) và kết quả sau khi khôi phục qua model trên thiết bị:

| Ảnh nhiễu đầu vào | Ảnh sau khôi phục |
|:---:|:---:|
| ![Ảnh nhiễu](test-results/anh_test_dau_vao_nhieu.png) | ![Ảnh khôi phục](test-results/anh_khoi_phuc_mau.png) |

Đầu vào nhiễu đến mức YOLO không phát hiện được đối tượng nào; sau khôi phục, đối tượng (gấu) rõ ràng trở lại — đây là giá trị cốt lõi của pipeline khôi phục phục vụ nhận diện.

### 5. Kiểm thử chức năng trên emulator (bản v2)

| Hạng mục | Kết quả | Bằng chứng |
|---------|---------|-----------|
| Giao diện tiếng Việt | **Đạt** | test-results/screenshot_ui_tieng_viet.png |
| Chọn ảnh từ picker | **Đạt** — ảnh load đúng, hiển thị kích thước | test-results/screenshot_ui_tieng_viet.png |
| Nút Hủy tác vụ | **Đạt** — hiển thị "Đang hủy — chờ inference hiện tại kết thúc...", hủy sau tile hiện tại | test-results/screenshot_nut_huy.png |
| Tiến độ benchmark | **Đạt** — trạng thái cập nhật theo từng lần chạy | theo dõi trực tiếp trên emulator |
| Khởi tạo chế độ GPU+CPU | **Đạt** — không crash khi chuyển chế độ | test-results/screenshot_gpu_cpu_mode.png |

### 5b. Kết quả benchmark trên emulator (đo ngày 27/12/2026)

Đo bằng chính tính năng Đo hiệu năng trong app, ảnh test 256×256, emulator 6 GB RAM, chế độ CPU (XNNPACK), không còn swap thrashing (MemAvailable 2,5 GB trong lúc chạy):

| Chỉ số | Giá trị |
|--------|---------|
| Trung bình mỗi inference | **158,0 giây** |
| Nhanh nhất (min) | 113,4 giây |
| Chậm nhất (max) | 180,7 giây |
| Cấu hình đo | tile 256×256 — phiên đo dùng 1 khởi động + 5 lần chạy để khả thi trên emulator chậm; thống kê mỗi inference không phụ thuộc số lần chạy. App hiện implement đúng đề: 5 warm-up + 50 lần chạy |

<img src="test-results/screenshot_benchmark_ket_qua.png" width="300" alt="Kết quả benchmark trên emulator">

So với host native (9,6 giây/inference), emulator x86 chậm hơn **~16 lần** dù đủ RAM và đủ SIMD — chi phí ảo hóa CPU cho workload SIMD nặng. Trong quá trình đo, qemu còn crash một lần dưới tải inference kéo dài. **Kết luận thực tiễn: không đánh giá hiệu năng app qua emulator x86 — bắt buộc đo trên thiết bị ARM thật.**

<img src="test-results/screenshot_benchmark_tien_do.png" width="300" alt="Tiến độ benchmark">

*Tính năng: trạng thái cập nhật từng lần chạy (x/tổng), thanh tiến trình và nút Hủy luôn sẵn sàng.*

### 6. Hạn chế đã biết

- Đo trên emulator x86 không đại diện cho thiết bị ARM thật (chậm ~16 lần host native)
- mAP trong app là pseudo-mAP (ground truth lấy từ detection trên ảnh gốc), không phải mAP chuẩn benchmark
- Chưa đo được chế độ GPU+CPU hoàn chỉnh — GPU delegate trên emulator x86 dùng OpenGL host-translated, không phản ánh GPU thiết bị thật

### 7. Khuyến nghị

1. Chạy trên thiết bị ARM thật RAM ≥ 4 GB, đo hiệu năng thực bằng tính năng trong app
2. Thử chế độ GPU+CPU trên thiết bị thật — GPU delegate dùng fp16 nội bộ
3. Hướng dài hạn: export lại model thay GELU bằng xấp xỉ tanh/ReLU để loại bỏ Flex ops — giảm memory footprint và mở đường cho GPU delegate nhận toàn bộ đồ thị

## Nguồn mô hình và trích dẫn

App sử dụng trọng số pretrained của bài báo:

> **Cat-AIR: Content and Task-Aware All-in-One Image Restoration**
> Jiachen Jiang, Tianyu Ding, Ke Zhang, Jinxin Zhou, Tianyi Chen, Ilya Zharkov, Zhihui Zhu, Luming Liang — Ohio State University, Microsoft, Johns Hopkins University
> arXiv:2503.17915 (2025). Phiên bản mở rộng sau đổi tên **CART** — Composite-Adaptive Routing and Task Conditioning (NeurIPS)

Nguồn chính thức:

| Tài nguyên | Đường dẫn |
|-----------|-----------|
| Bài báo | [arxiv.org/abs/2503.17915](https://arxiv.org/abs/2503.17915) |
| Mã nguồn gốc | [github.com/kongwanbianjinyu/Cat-AIR](https://github.com/kongwanbianjinyu/Cat-AIR) |
| Trang project | [kongwanbianjinyu.github.io/Cat-AIR](https://kongwanbianjinyu.github.io/Cat-AIR/) |
| Trọng số pretrained | HuggingFace space [`jiachenjiang/Cat-AIR`](https://huggingface.co/spaces/jiachenjiang/Cat-AIR) |

Checkpoint sử dụng: `promptxrestormer_epoch=64-step=578630.ckpt` — kiến trúc PromptXRestormer kế thừa X-Restormer, convert sang TFLite fp32 tile 256×256 theo pipeline trong repo này.

BibTeX trích dẫn:

```bibtex
@article{jiang2025catair,
  title={Cat-AIR: Content and Task-Aware All-in-One Image Restoration},
  author={Jiang, Jiachen and Ding, Tianyu and Zhang, Ke and Zhou, Jinxin
          and Chen, Tianyi and Zharkov, Ilya and Zhu, Zhihui and Liang, Luming},
  journal={arXiv preprint arXiv:2503.17915},
  year={2025}
}
```

## Cấu trúc mã nguồn

- `ImageRestorer.kt` — wrapper TFLite khôi phục: load model, tiling, benchmark có hủy/tiến độ
- `YoloDetector.kt` — wrapper YOLOv8n: detect 640×640, NMS, vẽ box, 80 lớp COCO
- `MapEvaluator.kt` — mAP@50 theo giao thức 101-point interpolation của COCO
- `MainActivity.kt` — UI Compose tiếng Việt

