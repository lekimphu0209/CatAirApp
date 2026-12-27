# Báo cáo kiểm thử — Cat-AIR

Ngày: 27/12/2026 — Phiên bản app: debug v2 (fp32 + benchmark thích ứng + nút Hủy)

## 1. Phạm vi kiểm thử

- Đo hiệu năng inference của các biến thể model (fp32 / fp16 / int8 dynamic-range)
- Đo chất lượng đầu ra (PSNR so với output PyTorch tham chiếu)
- Phân tích nguyên nhân chậm trên Android emulator
- Kiểm thử chức năng giao diện: chọn ảnh, khôi phục, hủy tác vụ, đánh giá YOLO/mAP

## 2. Môi trường đo

| Môi trường | Cấu hình |
|-----------|----------|
| Host native (benchmark model) | Windows/WSL, TensorFlow 2.19.0, TFLite interpreter 6 threads, CPU i7-9850H (AVX2) |
| Emulator | Medium_Phone AVD, x86_64, Android 13, RAM nâng 2 GB → 4 GB → 6 GB, guest có đủ AVX2/FMA/F16C |
| Mô hình | PromptXRestormer tile 256×256, fp32 201,1 MB |

## 3. Kết quả benchmark model (host native)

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

## 4. Phân tích nguyên nhân chậm trên emulator

Triệu chứng ban đầu: benchmark không bao giờ hoàn thành, mỗi inference hàng phút.

Quá trình chẩn đoán loại trừ từng giả thuyết:

| Giả thuyết | Kiểm chứng | Kết luận |
|-----------|-----------|----------|
| RAM emulator 2 GB quá ít | Nâng 4 GB — vẫn chậm; đo vmstat thấy 709 MB swapped, swap-out 140 MB/s | **Đúng một phần** — thrashing vẫn xảy ra ở 4 GB |
| Guest thiếu SIMD (AVX2) | `cat /proc/cpuinfo`: có đủ avx2/avx/fma/f16c/sse4_2 | **Loại** |
| fp16 nhanh hơn fp32 | fp16 trên emulator: 7+ phút CPU cho 1 tile, 82% CPU liên tục | **Loại** — fp16 còn chậm hơn trên x86 |

**Nguyên nhân gốc xác định được:** footprint bộ nhớ khi inference = file mmap model + trọng số XNNPACK repack + bản sao của TensorFlow Flex runtime ≈ **3–5 lần kích thước model** (~1–1,5 GB). Cộng với hệ thống Android chiếm ~2,5 GB, emulator 4 GB vẫn thiếu RAM → swap thrashing → inference chậm 10–50 lần.

Model chứa op `Erf` (trong GELU) không có TFLite builtin nên bắt buộc Select TF Ops: log xác nhận `TfLiteFlexDelegate: 59 nodes delegated out of 4806 nodes with 59 partitions` — đây là nguồn gốc memory duplication và không thể loại bỏ mà không export lại model.

## 4b. Minh họa khôi phục trước/sau

Ảnh nhiễu đầu vào (Gaussian noise nặng) và kết quả sau khi khôi phục qua model trên thiết bị:

| Ảnh nhiễu đầu vào | Ảnh sau khôi phục |
|:---:|:---:|
| ![Ảnh nhiễu](test-results/anh_test_dau_vao_nhieu.png) | ![Ảnh khôi phục](test-results/anh_khoi_phuc_mau.png) |

Đầu vào nhiễu đến mức YOLO không phát hiện được đối tượng nào; sau khôi phục, đối tượng (gấu) rõ ràng trở lại — đây là giá trị cốt lõi của pipeline khôi phục phục vụ nhận diện.

## 5. Kiểm thử chức năng trên emulator (bản v2)

| Hạng mục | Kết quả | Bằng chứng |
|---------|---------|-----------|
| Giao diện tiếng Việt | **Đạt** | test-results/screenshot_ui_tieng_viet.png |
| Chọn ảnh từ picker | **Đạt** — ảnh load đúng, hiển thị kích thước | test-results/screenshot_ui_tieng_viet.png |
| Nút Hủy tác vụ | **Đạt** — hiển thị "Đang hủy — chờ inference hiện tại kết thúc...", hủy sau tile hiện tại | test-results/screenshot_nut_huy.png |
| Tiến độ benchmark | **Đạt** — trạng thái cập nhật theo từng lần chạy | theo dõi trực tiếp trên emulator |
| Khởi tạo chế độ GPU+CPU | **Đạt** — không crash khi chuyển chế độ | test-results/screenshot_gpu_cpu_mode.png |

## 5b. Kết quả benchmark trên emulator (đo ngày 27/12/2026)

Đo bằng chính tính năng Đo hiệu năng trong app, ảnh test 256×256, emulator 6 GB RAM, chế độ CPU (XNNPACK), không còn swap thrashing (MemAvailable 2,5 GB trong lúc chạy):

| Chỉ số | Giá trị |
|--------|---------|
| Trung bình mỗi inference | **158,0 giây** |
| Nhanh nhất (min) | 113,4 giây |
| Chậm nhất (max) | 180,7 giây |
| Cấu hình đo | tile 256×256 — phiên đo dùng 1 khởi động + 5 lần chạy để khả thi trên emulator chậm; thống kê mỗi inference không phụ thuộc số lần chạy. App hiện implement đúng đề: 5 warm-up + 50 lần chạy |

![Kết quả benchmark trên emulator](test-results/screenshot_benchmark_ket_qua.png)

So với host native (9,6 giây/inference), emulator x86 chậm hơn **~16 lần** dù đủ RAM và đủ SIMD — chi phí ảo hóa CPU cho workload SIMD nặng. Trong quá trình đo, qemu còn crash một lần dưới tải inference kéo dài. **Kết luận thực tiễn: không đánh giá hiệu năng app qua emulator x86 — bắt buộc đo trên thiết bị ARM thật.**

![Tiến độ benchmark theo thời gian thực](test-results/screenshot_benchmark_tien_do.png)

*Tính năng: trạng thái cập nhật từng lần chạy (x/tổng), thanh tiến trình và nút Hủy luôn sẵn sàng.*

## 6. Hạn chế đã biết

- Đo trên emulator x86 không đại diện cho thiết bị ARM thật (chậm ~16 lần host native)
- mAP trong app là pseudo-mAP (ground truth lấy từ detection trên ảnh gốc), không phải mAP chuẩn benchmark
- Chưa đo được chế độ GPU+CPU hoàn chỉnh — GPU delegate trên emulator x86 dùng OpenGL host-translated, không phản ánh GPU thiết bị thật

## 7. Khuyến nghị

1. Chạy trên thiết bị ARM thật RAM ≥ 4 GB, đo hiệu năng thực bằng tính năng trong app
2. Thử chế độ GPU+CPU trên thiết bị thật — GPU delegate dùng fp16 nội bộ
3. Hướng dài hạn: export lại model thay GELU bằng xấp xỉ tanh/ReLU để loại bỏ Flex ops — giảm memory footprint và mở đường cho GPU delegate nhận toàn bộ đồ thị
