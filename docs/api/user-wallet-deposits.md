# Giữ, hoàn và khấu trừ cọc cho Borrow

**Thiết kế đã xác nhận ngày 2026-11-29, chưa triển khai.** Borrow tính số tiền và điều phối theo trạng thái phiếu. Wallet quản lý số dư, khoản giữ và lịch sử giao dịch trên V7. [Quyết định đã chốt](../decisions/confirmed-decisions.md#user-wallet-deposit) · [OpenAPI thiết kế](user-wallet-design.yaml)

## Request và trách nhiệm của Borrow

Cả ba API nhận JSON với `userId` là số nguyên dương int32 và hai chuỗi `borrowReference`, `operationKey` có ít nhất một ký tự khác khoảng trắng. Wallet kiểm tra khoản giữ thuộc ví của `userId`. `borrowReference` nhận diện phiếu và chỉ có một khoản giữ trong V7. `operationKey` nhận diện một thao tác riêng. Borrow lưu key cùng dữ liệu thao tác trước khi gọi hoặc tạo key ổn định từ một sự kiện đã lưu. Áp dụng [giai đoạn hoãn xác thực service](../decisions/confirmed-decisions.md#deferred-service-auth).

<a id="deposit-hold"></a>

## POST /api/v1/internal/wallet/hold

Nhận thêm `amount`, chuỗi số nguyên VND dương trong phạm vi `BIGINT`. Chuyển đúng số tiền từ số dư khả dụng sang số dư đang giữ, tạo khoản giữ và ghi giao dịch `HOLD`. Thiếu số dư khả dụng trả 409 `INSUFFICIENT_WALLET_BALANCE`. Borrow gọi trước khi lưu phiếu `PENDING` và bỏ qua giữ cọc cho phiếu được miễn cọc.

```json
{
  "userId": 3,
  "borrowReference": "borrow-2026-0001",
  "operationKey": "2bb0e78d-3054-46f0-972a-76753b734dd4",
  "amount": "50000"
}
```

<a id="deposit-release"></a>

## POST /api/v1/internal/wallet/release

Chỉ nhận ba trường chung. Hoàn toàn bộ `RemainingAmount` về số dư khả dụng, ghi giao dịch `RELEASE`, đưa `RemainingAmount` về 0 và đặt `ClosedAt`. Borrow dùng khi từ chối phiếu, trả sách hoặc hủy tạo phiếu sau khi đã giữ cọc. Nếu các lần khấu trừ trước đã dùng hết cọc, số tiền còn lại để hoàn bằng 0. HTTP/mã lỗi khi một yêu cầu mới đến sau khi khoản cọc đã đóng vẫn chờ chốt.

<a id="deposit-deduct"></a>

## POST /api/v1/internal/wallet/deduct

Nhận thêm `amount` theo định dạng của `hold`. Trừ đúng số tiền yêu cầu khỏi số dư đang giữ và `RemainingAmount`, ghi giao dịch `DEDUCT`. Đặt `ClosedAt` khi khoản giữ về 0. Nếu số tiền yêu cầu vượt phần đang giữ của khoản cọc, trả HTTP 409 với `data.remainingAmount` là số tiền tại lúc kiểm tra, theo chuỗi số nguyên VND. Giao dịch bị từ chối giữ nguyên các số dư. Borrow có thể gửi số tiền đã điều chỉnh bằng key mới và xử lý phần phí còn thiếu theo nghiệp vụ của mình.

## Gửi lại và xử lý lỗi giữa hai service

- Tra giao dịch theo `(Source, OperationKey)` trước khi xử lý một thao tác mới. Cùng key và nội dung của thao tác đã commit trả lại ID và hai delta đã ghi, kể cả khi khoản cọc đã đóng. Cùng key nhưng khác loại thao tác, chủ ví, phiếu hoặc `amount` khi có trả 409 `IDEMPOTENCY_CONFLICT`.
- Mỗi thao tác mới khóa dòng `Wallets`, xác minh khoản giữ và cập nhật số dư, khoản giữ và lịch sử trong cùng transaction. Ràng buộc duy nhất trong V7 bảo vệ cả khi hai request đồng thời mang cùng key. Chỉ trả thành công sau commit. [Schema và bất biến số dư](../design/data-model.md#user-wallet-schema)
- Khi `hold` timeout, Borrow gửi lại cùng key và nội dung để xác định kết quả. Nếu đã giữ cọc và Borrow quyết định hủy tạo phiếu, Borrow lưu và dùng một key `release` riêng. Gửi lại `release` với cùng key khi kết quả chưa rõ.

## Response

Response dùng envelope JSON chung. Thành công trả ID giao dịch và hai delta đã ghi, với hai delta là chuỗi số nguyên VND có thể âm. Dùng HTTP 200 trong đặc tả thiết kế. Ví dụ dưới đây minh họa giao dịch giữ 50.000 đồng. Tên trường `transactionId` dùng cho ID giao dịch trong response của nhóm API ghi ví.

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

`WALLET_HOLD_SUCCESS` là mã minh họa. Mã thành công của ba thao tác và một số phản hồi nghiệp vụ vẫn ghi tại [quyết định còn mở](../decisions/open-decisions.md#wallet-deposit-responses). Sai định dạng JSON, validation và lỗi hạ tầng theo [quy tắc HTTP chung](http-errors.md).
