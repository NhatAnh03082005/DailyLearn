# OCR nâng cao · F-TL01 và F-TL05

Màn **Giải bài từ ảnh** dùng ML Kit làm chế độ mặc định. Chế độ nhanh nhận dạng trên thiết bị. Sau khi chọn ảnh, chuyển sang **OCR nâng cao**, chọn loại nội dung và bấm **Gửi ảnh để nhận dạng**. Cả hai chế độ dùng cùng ảnh gốc tạm và trả văn bản để người học rà trước khi gửi đề cho AI.

## Cấu hình

```powershell
python -m pip install -r backend/advanced-ocr-requirements.txt
$env:DAILYLEARN_ENABLE_ADVANCED_OCR = "1"
python -m backend.serve_documents
```

Dùng cấu hình Firebase Auth, Firestore và Storage từ [hướng dẫn tài liệu](study-assistant-integration.md). API phát triển nghe tại `127.0.0.1:8083`. Với Android Emulator, dùng `adb reverse tcp:8083 tcp:8083` nếu APK dùng loopback trên thiết bị. Nếu dùng `10.0.2.2`, APK gọi trực tiếp cổng 8083 trên máy chạy emulator. Với cấu hình HTTPS của nhóm, cung cấp `/v1/ocr/advanced` trên cùng host hiện cấp `/v1/solve`. Cấu hình Release thuộc đợt tích hợp cùng Huy.

Python 3.12 và CPU Windows đã cài và chạy PaddleOCR 3.8.0, PaddlePaddle 3.3.1 và Pillow 13.0.0. Lần đầu cần tải weights. Có thể đặt `DAILYLEARN_OCR_DEADLINE_SECONDS` khi khởi động, mặc định 120 giây. Khi chạy ngoại tuyến, chuẩn bị cache weights trước. Fast OCR trên Android vẫn dùng được với ảnh cục bộ sau khi có màn nhập ảnh.

## API và lựa chọn mô hình

`POST /v1/ocr/advanced?pipeline=text&language=vi` nhận ảnh JPEG/PNG, tối đa 8 MiB và 16 triệu pixel, kèm Firebase ID token. Máy chủ dùng một worker CPU tách riêng và giữ một pipeline được dùng gần nhất. Ảnh xử lý trong RAM, kết quả trả qua response có `Cache-Control: no-store`.

| Pipeline | Dùng khi | Thành phần |
| --- | --- | --- |
| `text`, `language=en` | Ảnh văn bản thông thường | PP-OCRv5 detector và recognizer Latin |
| `text`, `language=vi` | Ảnh văn bản tiếng Việt | PP-OCRv5 detector và recognizer PP-OCRv5 tinh chỉnh có đầy đủ bảng chữ cái tiếng Việt |
| `formula` | Ảnh cắt gọn còn một công thức | PP-FormulaNet-S |
| `layout` | Ảnh có bảng hoặc bài gồm văn bản và công thức | PP-StructureV3 với nhận dạng bảng và công thức |

Nhánh `layout` dùng nhận dạng Latin chính thức. Tiếng Việt có dấu ghép trong ảnh hỗn hợp vẫn cần kiểm kỹ. Nhánh `text` tiếng Việt dùng [weights Apache-2.0 được ghim revision](https://huggingface.co/dekthedev/PP-OCRv5-mobile-rec-vi-synth-RK3588/tree/6bf8e49a3e20eefc3b1f719b49038d22cba57706), tải ONNX và danh mục ký tự. [PP-FormulaNet-S](https://huggingface.co/PaddlePaddle/PP-FormulaNet-S) và [Latin PP-OCRv5](https://huggingface.co/PaddlePaddle/latin_PP-OCRv5_mobile_rec) công bố Apache-2.0. Xem [PaddleOCR](https://github.com/PaddlePaddle/PaddleOCR) và [PP-StructureV3](https://www.paddleocr.ai/latest/en/version3.x/pipeline_usage/PP-StructureV3.html).

SSE gửi `processing`, heartbeat dạng comment theo lúc chờ, sau đó `result` hoặc `error` rồi đóng. Kết quả gồm `pipeline`, `text`, `blocks[]` với `kind`, `content`, `box?`, `confidence?`, `processingMillis` và `cpuMillis`. Lỗi yêu cầu hoặc phiên được trả trước khi bắt đầu SSE. Sau khi bắt đầu, client đọc mã lỗi trong event cuối. Hủy đóng kết nối và worker có thể dừng inference. Nếu server bận, hãy giữ ảnh và thử lại.

## Bằng chứng OCR thật qua HTTP

`python -m backend.smoke_advanced_ocr --font <đường-dẫn-font-TrueType>` kiểm quyền, lỗi ảnh hỏng, chuỗi sự kiện và kết quả. Lần chạy trên máy phát triển với weights đã tải:

| Ca | Kết quả | HTTP | CPU worker |
| --- | --- | ---: | ---: |
| Tiếng Việt in | 50/50 ký tự khớp sau chuẩn hóa | 1.125 ms | 906 ms |
| Tiếng Anh in | 45/45 ký tự khớp sau chuẩn hóa | 5.004 ms | 3.062 ms |
| Trang scan giả lập nghiêng/nén | 74/74 ký tự khớp | 2.299 ms | 2.719 ms |
| Công thức in | Khớp biểu thức sau chuẩn hóa LaTeX đơn giản | 13.519 ms | 11.688 ms |
| Bài có bảng và văn bản | Nhận ra hai phần chữ và một khối bảng | 52.393 ms | 63.656 ms |

Mô hình Latin gốc chỉ khớp 42/50 ký tự tiếng Việt trong lần đối chiếu ban đầu. Đo worker sau ca layout thấy khoảng 1.445 MiB RAM. Riêng trọng số chính Mobile Detector là 4.692.937 byte, Latin Recognizer là 7.965.915 byte và FormulaNet-S là 231.675.001 byte. Layout cần thêm nhiều model. Các số thời gian bao gồm khởi tạo model khi đổi pipeline.

Bốn mẫu viết tay từ test split của [MathWriting-human](https://huggingface.co/datasets/deepcopy/MathWriting-human) được gửi qua cùng API, có một mẫu khớp toàn bộ LaTeX khi bỏ khoảng trắng. Các mẫu `7fa5c261545ac47c`, `90320c048bb19cfb`, `728855ac96fa6bee`, `e111b0d7d6b879b6` lần lượt mất 9.764, 876, 1.017 và 778 ms HTTP. Model đọc sai chỉ số và một số ký hiệu ở ba mẫu. Bộ mẫu không được lưu trong repo. Không dùng OCR công thức viết tay để tự xác nhận đề đúng.

F-TL05 có hai chế độ OCR cho luồng giải bài từ ảnh. Trong F-TL01, màn xem lại scan cho chọn OCR nhanh hoặc gửi từng trang để nhận dạng chữ/bố cục. Có thể hủy, chọn lại trang và sửa văn bản trước khi lưu PDF. Văn bản người dùng đã rà được đồng bộ theo phiên bản bằng metadata `ocrPages` hiện có. Backend ưu tiên PDF text layer, dùng văn bản đã rà của đúng trang khi PDF chỉ có ảnh. Luồng lời giải, gợi ý, công thức hiển thị và chuyển nháp được theo dõi riêng trong [handoff](study-assistant-integration.md).

Hai ca instrumentation trên Pixel 8 API 34 đều đạt. Một ca chạy ML Kit trên ảnh tạo bằng Android Canvas, ca còn lại lấy Firebase Emulator ID token và gọi PaddleOCR thật qua SSE. Cả hai trả đúng cụm từ tiếng Anh dùng để xác nhận.

`python -m backend.smoke_scanned_index --font <font-TrueType>` dùng PaddleOCR thật, tạo PDF chỉ chứa ảnh, lưu văn bản đã nhận dạng vào metadata phiên bản trên Firebase Emulator và tra cứu ngữ nghĩa qua API thật. Truy vấn trả đúng trang 1 và nguyên văn kết quả OCR. Khi xóa metadata OCR, cùng phiên bản mất kết quả tra cứu và coverage cập nhật. Lần đo worker OCR là 36.151 ms tính cả khởi tạo. Chưa chạy nghiệm thu toàn bộ thao tác scan nhiều trang trên thiết bị.
