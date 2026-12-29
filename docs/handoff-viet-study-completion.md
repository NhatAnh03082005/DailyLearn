# Bàn giao Việt · Ghi nhận ngày học F-TC01

Tài liệu mô tả điểm nối C5 trên nhánh `feat/study-activity-recorder`. Cần đối chiếu lại hợp đồng và quyết định P07 trước khi ghép vào `main`; trạng thái test được ghi trong PR của nhánh, không suy ra từ tài liệu này.

## Trách nhiệm của Luyện tập

- Hoàn thành phiên ôn có ít nhất một thẻ được đánh giá, hoặc nộp quiz/đề có ít nhất một câu trả lời. Chỉ lật 10 thẻ không phát sự kiện.
- Lưu kết quả và cờ chờ gửi trong cùng giao dịch. Cấp `eventId` ổn định cho phiên, lưu trước khi gửi và giữ nguyên khi thử lại. Cùng một sự kiện không được dùng lại cho phiên khác. Định dạng cụ thể chờ P07.
- Đóng băng `completedAt` UTC, `localDate` và `timeZoneId` tại lúc hoàn thành, không tính lại sau khi đổi múi giờ. Cần kiểm ví dụ 00:30 Việt Nam trong `contracts/examples/study-completion-event.example.json`.
- Gọi `StudyActivityRecorder.record` sau khi lưu kết quả. `RECORDED` hoặc `DUPLICATE` đều có thể đánh dấu đã bàn giao; `INVALID_INPUT` cần sửa dữ liệu, `FORBIDDEN` giữ chờ tới đúng hồ sơ, lỗi lưu giữ chờ để retry cùng ID.
- Gửi một sự kiện cho phiên hoàn tất, không gửi từng thẻ, không phát từ dữ liệu mẫu cũ.

## Cách kết nối

Hợp đồng Kotlin nằm ở `core/domain/repository/StudyActivityRecorder.kt`. Chọn `FLASHCARD_REVIEW` với `ratedCardCount >= 1`; chọn `QUIZ_SUBMISSION` hoặc `EXAM_SUBMISSION` với `answeredQuestionCount >= 1`. Các trường còn lại theo C5. `completedAt` dùng `yyyy-MM-dd'T'HH:mm:ss.SSS'Z'`, `localDate` dùng `yyyy-MM-dd`, `timeZoneId` dùng ID múi giờ được thiết bị hỗ trợ; ngày địa phương phải khớp thời điểm và múi giờ.

Composition root có thể tạo receiver qua `StudyJourneyModule.recorder(context) { activeProfileId }`. Callback phải trả về ID của hồ sơ hiện hành thực tế, bao gồm hồ sơ Học thử khi đã tích hợp; không dùng workspace thay cho hồ sơ. Không hardcode ID hay giữ callback phiên cũ sau đăng xuất. Phần cấp phiên chung và định dạng hồ sơ khách còn phụ thuộc Huy.

`StudyJourneyModule.journey(context, profileId, activeProfileFlow)` cung cấp ngày học và hoạt động để các màn hình Hành trình tiêu thụ. `activeProfileFlow` phải phát giá trị mới khi đổi hoặc đóng phiên; màn hình cần hủy collector cũ và xóa trạng thái hiển thị khi hồ sơ thay đổi.

Ví dụ giao diện gọi sau khi kết quả đã lưu và phiên thực tế đang mở:

```kotlin
val event = StudyCompletionEvent(
    eventId = savedEventId, // lấy lại cùng ID từ bản ghi chờ khi retry
    userId = currentProfileId,
    workspaceId = currentWorkspaceId,
    activityType = ActivityType.FLASHCARD_REVIEW,
    sessionId = savedSessionId,
    completedAt = savedCompletedAtUtc,
    localDate = savedLocalDate,
    timeZoneId = savedTimeZoneId,
    topic = savedTopic,
    ratedCardCount = savedRatedCardCount,
)
when (recorder.record(event)) {
    RecordResult.RECORDED, RecordResult.DUPLICATE -> markPendingDelivered(event.eventId)
}
```

Tên biến và hàm ví dụ do phía Luyện tập cung cấp. Không gọi `markPendingDelivered` trước khi `record` thành công; khi catch lỗi không nuốt `CancellationException`. Phía producer chịu trách nhiệm hộp thư chờ bền vững và khôi phục sau khi app bị dừng; receiver không thể thay thế việc lưu kết quả và cờ chờ trong cùng giao dịch của producer.

Receiver loại trùng theo `(userId, eventId)`, ghi một ngày theo `(userId, localDate)` qua mọi workspace và lưu loại hoạt động để xem chi tiết. Không dùng `LearningEvent` cũ để tính chuỗi mới. Thành công ở receiver không khẳng định đồng bộ giữa thiết bị đã được tích hợp.

## Kiểm thử ghép hai bên

1. Lưu phiên ôn có đánh giá, gửi sự kiện; gửi lại cùng ID và xác nhận chỉ một hoạt động và một ngày.
2. Gửi một quiz khác cùng ngày hoặc workspace khác cùng tài khoản: có hai hoạt động nhưng một ngày học.
3. Không đánh giá thẻ hoặc nộp bài không có câu trả lời: không phát sự kiện.
4. Thử ngày địa phương lúc 00:30, qua tháng/năm; đổi múi giờ sau khi phát và xác nhận ngày đã đóng băng không đổi.
5. Đổi từ Học thử sang tài khoản và giữa hai tài khoản; sự kiện chờ của hồ sơ cũ không ghi cho hồ sơ mới.
6. Giả lập lỗi ghi/giao nhận sau khi lưu kết quả, mở lại app rồi thử lại cùng ID; không mất hoạt động hoặc ghi trùng.

Ghi lại commit, lệnh, thiết bị, các ca đã chạy và chưa chạy trong PR; không đặt dữ liệu thật hoặc thông tin đăng nhập trong log.

## Tình trạng hiện tại

Nhánh cung cấp receiver và dữ liệu Room để ghép; chưa nối producer của Việt, hồ sơ Học thử, navigation hay màn hình Hành trình trên APK Release. Các ca Room trên Android Emulator đã kiểm tra lưu qua mở lại, chống trùng giữa workspace và rollback khi hồ sơ đổi trong giao dịch. Các ca ghép thực tế ở trên phải được chạy lại sau khi producer và session thật được tích hợp.

Kiểm tra cục bộ trên mã tính năng ở nhánh này: `:app:testDebugUnitTest` có 41 test đạt; `:app:connectedDebugAndroidTest` chọn `StudyJourneyDatabaseTest` có 3 test đạt trên Android Emulator API 37; `:app:assembleRelease` và `:app:lintDebug` thành công; `python tools/check_architecture.py` và `python contracts/validate.py` thành công. Android test là kiểm thử receiver độc lập, không chứng minh luồng producer của Việt hay Học thử đã được ghép. Chưa có kết quả CI cho nhánh local.
