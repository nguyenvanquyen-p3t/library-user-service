# Giữ, hoàn và khấu trừ cọc cho Borrow

Borrow tính số tiền và điều phối theo trạng thái phiếu. Wallet quản lý số dư, khoản giữ và lịch sử giao dịch trên V7. Cả `hold`, `release` và `deduct` đã triển khai. [Quyết định đã chốt](../decisions/confirmed-decisions.md#user-wallet-deposit) · [OpenAPI runtime](../../backend/src/main/resources/openapi/user-service.yaml)

**[Xóa mềm](internal-integration.md#soft-delete).** Sau khi kiểm tra replay, HOLD mới khóa đọc user trước khi khóa ví và trả 409 `STATUS_CONFLICT` nếu tài khoản đã bị xóa. Giữ nguyên replay, hoàn và khấu trừ giao dịch cũ.

Borrow có thể dùng [GET số dư ví](internal-membership.md#internal-admin-wallet-get) cùng với Admin. Bước tra cứu này là tùy chọn. Khi giữ cọc, `hold` kiểm tra số dư khả dụng dưới khóa ví ngay trong transaction ghi.

## Request và trách nhiệm của Borrow

Cả ba API nhận JSON với `userId` là số nguyên dương int32 và hai chuỗi `borrowReference`, `operationKey` có ít nhất một ký tự khác khoảng trắng. Wallet kiểm tra khoản giữ thuộc ví của `userId`. `borrowReference` nhận diện phiếu và chỉ có một khoản giữ trong V7. `operationKey` nhận diện một thao tác riêng. Borrow lưu key cùng dữ liệu thao tác trước khi gọi hoặc tạo key ổn định từ một sự kiện đã lưu. [Quyền của Borrow](internal-integration.md#internal-key-access)

<a id="deposit-hold"></a>

## POST /api/v1/internal/wallet/hold

**`IMPLEMENTED` ngày 2026-12-04.** Nhận thêm `amount`, chuỗi số nguyên VND dương trong phạm vi `BIGINT`, bắt đầu bằng chữ số 1–9. `borrowReference` và `operationKey` được giữ nguyên và không chứa ký tự NUL. Chuyển đúng số tiền từ số dư khả dụng sang số dư đang giữ, tạo khoản giữ và ghi giao dịch `HOLD`. Borrow gọi trước khi lưu phiếu `PENDING` và bỏ qua giữ cọc cho phiếu được miễn cọc.

```json
{
  "userId": 3,
  "borrowReference": "borrow-2026-0001",
  "operationKey": "2bb0e78d-3054-46f0-972a-76753b734dd4",
  "amount": "50000"
}
```

| Trường hợp | HTTP và `messageCode` |
| --- | --- |
| Giữ cọc mới hoặc gửi lại cùng key và nội dung đã commit | 200 `WALLET_HOLD_SUCCESS` |
| Thiếu ví theo `userId`, kể cả khi user không tồn tại | 404 `WALLET_NOT_FOUND` |
| Tạo giữ cọc mới cho tài khoản `DELETED` | 409 `STATUS_CONFLICT` |
| Phiếu đã có khoản giữ và request dùng key khác | 409 `DEPOSIT_HOLD_ALREADY_EXISTS` |
| Key đã dùng cho loại thao tác, user, phiếu hoặc số tiền khác | 409 `IDEMPOTENCY_CONFLICT` |
| Số dư khả dụng thiếu | 409 `INSUFFICIENT_WALLET_BALANCE` |

Các lỗi nghiệp vụ trong bảng trả `data: null`. Runtime trả `Cache-Control: no-store` và chỉ cấp quyền cho `BORROW_TO_USER_KEY`. Xem [xác thực nội bộ](internal-integration.md#internal-key-access).

Trong transaction `READ_COMMITTED`, service lấy khóa advisory theo `Source = BORROW` và `operationKey` rồi tra lịch sử. Với thao tác mới, khóa dòng ví, tạo khoản giữ theo ràng buộc duy nhất của `borrowReference`, kiểm tra số dư và ghi số dư cùng lịch sử. Trả kết quả sau commit. Lỗi làm rollback toàn bộ, kể cả khoản giữ vừa tạo.

<a id="deposit-release"></a>

## POST /api/v1/internal/wallet/release

**`IMPLEMENTED` ngày 2026-12-04.** Chỉ nhận `userId`, `borrowReference` và `operationKey`. Hai chuỗi được giữ nguyên và không chứa ký tự NUL. Body có thêm `amount` bị từ chối. Borrow dùng khi từ chối phiếu, trả sách hoặc hủy tạo phiếu sau khi đã giữ cọc. [Phản hồi đã chốt](../decisions/confirmed-decisions.md#wallet-release-response)

```json
{
  "userId": 3,
  "borrowReference": "borrow-2026-0001",
  "operationKey": "d7ba13fb-af6c-461d-a7fb-c1188db0911b"
}
```

| Trường hợp | HTTP và `messageCode` |
| --- | --- |
| Hoàn cọc mới hoặc gửi lại cùng key và nội dung đã commit | 200 `WALLET_RELEASE_SUCCESS` |
| Thiếu ví theo `userId`, kể cả khi user không tồn tại | 404 `WALLET_NOT_FOUND` |
| Phiếu chưa có khoản giữ hoặc khoản giữ thuộc ví khác | 404 `DEPOSIT_HOLD_NOT_FOUND` |
| Khoản giữ đã đóng và request dùng key mới, kể cả khi cọc đã bị khấu trừ hết | 409 `DEPOSIT_HOLD_ALREADY_CLOSED` |
| Key đã dùng cho loại thao tác, user hoặc phiếu khác | 409 `IDEMPOTENCY_CONFLICT` |

Trong transaction `READ_COMMITTED`, lấy khóa advisory theo nguồn `BORROW` và `operationKey`, rồi tra lịch sử trước khi đọc ví. Với thao tác mới, khóa ví và khoản giữ theo `userId` và `borrowReference`. Chuyển toàn bộ `RemainingAmount` từ số dư đang giữ sang số dư khả dụng, đặt `RemainingAmount = 0` và `ClosedAt`, rồi ghi giao dịch `RELEASE`. Kết quả thành công được trả sau commit. Lỗi ghi hoặc commit rollback toàn bộ.

Response thành công trả `transactionId`, `availableDelta` dương và `heldDelta` âm dưới dạng chuỗi số nguyên VND. Ví dụ hoàn 50.000 đồng.

```json
{
  "success": true,
  "messageCode": "WALLET_RELEASE_SUCCESS",
  "message": "Hoàn tiền cọc thành công",
  "data": {
    "transactionId": 19,
    "availableDelta": "50000",
    "heldDelta": "-50000"
  }
}
```

Lỗi nghiệp vụ trong bảng trả `data: null`. Runtime trả `Cache-Control: no-store` và chỉ cấp quyền cho `BORROW_TO_USER_KEY`.

<a id="deposit-deduct"></a>

## POST /api/v1/internal/wallet/deduct

**`IMPLEMENTED` ngày 2026-12-04.** Nhận `userId`, `borrowReference`, `operationKey` và `amount` theo định dạng của `hold`. [Phản hồi đã chốt](../decisions/confirmed-decisions.md#wallet-deduct-response)

| Trường hợp | HTTP và `messageCode` |
| --- | --- |
| Khấu trừ mới hoặc gửi lại cùng key và nội dung đã commit | 200 `WALLET_DEDUCT_SUCCESS` |
| Thiếu ví theo `userId`, kể cả khi user không tồn tại | 404 `WALLET_NOT_FOUND` |
| Phiếu chưa có khoản giữ hoặc khoản giữ thuộc ví khác | 404 `DEPOSIT_HOLD_NOT_FOUND` |
| Khoản giữ đã đóng và request dùng key mới | 409 `DEPOSIT_HOLD_ALREADY_CLOSED` |
| Key đã dùng cho loại thao tác, user, phiếu hoặc số tiền khác | 409 `IDEMPOTENCY_CONFLICT` |
| Số tiền yêu cầu vượt phần cọc còn giữ | 409 `INSUFFICIENT_HELD_AMOUNT` |

Transaction `READ_COMMITTED` lấy khóa advisory theo nguồn `BORROW` và `operationKey`, rồi tra lịch sử trước khi đọc ví. Với thao tác mới, khóa ví rồi khóa khoản giữ, kiểm tra khoản đã đóng trước khi so số tiền yêu cầu với phần còn giữ. Nếu hợp lệ, giảm `HeldBalance` và `RemainingAmount` đúng số tiền yêu cầu, cập nhật `Wallets.UpdatedAt`, đặt `ClosedAt` khi phần còn giữ về 0 và ghi giao dịch `DEDUCT`. Số dư khả dụng giữ nguyên. Thành công trả ID giao dịch đã commit, `availableDelta: "0"` và `heldDelta` là chuỗi số nguyên VND âm.

Lỗi `INSUFFICIENT_HELD_AMOUNT` trả `data.remainingAmount` là chuỗi số nguyên VND tại thời điểm kiểm tra dưới khóa. Giao dịch bị từ chối giữ nguyên các số dư và khoản giữ. Borrow có thể gửi số tiền đã điều chỉnh bằng key mới và xử lý phần phí còn thiếu theo nghiệp vụ của mình. Các lỗi nghiệp vụ khác trong bảng trả `data: null`. Runtime trả `Cache-Control: no-store` và chỉ cấp quyền cho `BORROW_TO_USER_KEY`.

## Gửi lại và xử lý lỗi giữa hai service

- Tra giao dịch theo `(Source, OperationKey)` trước khi xử lý một thao tác mới. Cùng key và nội dung của thao tác đã commit trả lại ID và hai delta đã ghi, kể cả khi khoản cọc đã đóng. Cùng key nhưng khác loại thao tác, chủ ví, phiếu hoặc `amount` khi có trả 409 `IDEMPOTENCY_CONFLICT`.
- Mỗi thao tác mới khóa dòng `Wallets`, xác minh khoản giữ và cập nhật số dư, khoản giữ và lịch sử trong cùng transaction. Ràng buộc duy nhất trong V7 bảo vệ cả khi hai request đồng thời mang cùng key. Chỉ trả thành công sau commit. [Schema và bất biến số dư](../design/data-model.md#user-wallet-schema)
- Khi kết quả chưa rõ, Borrow gửi lại cùng key và nội dung để xác định kết quả. Nếu đã giữ cọc và Borrow quyết định hủy tạo phiếu, Borrow lưu và dùng một key `release` riêng.

## Response

Response dùng envelope JSON chung. Thành công HTTP 200 trả `transactionId` và hai delta đã ghi, với hai delta là chuỗi số nguyên VND có thể âm. Ví dụ minh họa giao dịch giữ 50.000 đồng.

```json
{
  "success": true,
  "messageCode": "WALLET_HOLD_SUCCESS",
  "message": "Giữ tiền cọc thành công",
  "data": {
    "transactionId": 18,
    "availableDelta": "-50000",
    "heldDelta": "50000"
  }
}
```

Sai định dạng JSON, validation và lỗi hạ tầng theo [quy tắc HTTP chung](http-errors.md).
