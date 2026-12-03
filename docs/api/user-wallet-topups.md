# Nạp tiền vào ví

**Thiết kế đã xác nhận ngày 2026-11-29, chưa triển khai.** User Service sở hữu yêu cầu nạp và ghi có ví. Hai API dành cho Web/Android dùng Bearer người dùng và envelope JSON chung. [Quyết định đã chốt](../decisions/confirmed-decisions.md#wallet-topup-flow) · [OpenAPI thiết kế](user-wallet-design.yaml)

<a id="wallet-topup-create"></a>

## POST /api/v1/users/me/wallet/top-ups

Lấy chủ ví từ phiên đăng nhập. Request JSON chỉ nhận `amount`, chuỗi số nguyên VND dương trong phạm vi `BIGINT`.

```json
{
  "amount": "50000"
}
```

User Service tạo yêu cầu `PENDING` trong `WalletTopUps` trước khi trả thông tin thanh toán. Response thiết kế dùng HTTP 201. `data` gồm `topUpId`, `amount`, `status: PENDING` và `payment`. `topUpId` là UUID do User Service cấp. Client giữ nguyên giá trị khi tra cứu. Nội dung `payment` còn chờ chốt. Tạo yêu cầu chưa làm thay đổi số dư.

<a id="wallet-topup-get"></a>

## GET /api/v1/users/me/wallet/top-ups/{topUpId}

Tra cứu yêu cầu theo `topUpId` và chủ ví từ phiên đăng nhập. Response thiết kế dùng HTTP 200 với `data.topUpId`, `data.amount` và `data.status`. Client hiển thị nạp thành công khi trạng thái là `SUCCEEDED` vì lúc này transaction cộng tiền đã commit. Người dùng quay lại ứng dụng trước khi backend nhận xác nhận có thể vẫn thấy `PENDING`.

Ví dụ phản hồi đã cộng tiền. Mã `WALLET_TOP_UP_GET_SUCCESS` dùng để minh họa.

```json
{
  "success": true,
  "messageCode": "WALLET_TOP_UP_GET_SUCCESS",
  "message": "Lấy trạng thái nạp tiền thành công",
  "data": {
    "topUpId": "0f4df00c-f2bf-4d5f-9ef5-42203deeb92e",
    "amount": "50000",
    "status": "SUCCEEDED"
  }
}
```

## Xác nhận thanh toán và cộng tiền

1. User Service xác minh thông báo thành công từ cổng thanh toán và đối chiếu mã yêu cầu, số tiền và đơn vị VND với yêu cầu đã lưu. Chỉ xử lý cộng tiền khi thông tin khớp.
2. Trong cùng transaction, khóa yêu cầu nạp và dòng `Wallets`. Với yêu cầu đủ điều kiện, tăng `AvailableBalance`, ghi `TOPUP` với `HeldDelta = 0`, lưu tham chiếu giao dịch đã xác nhận và chuyển yêu cầu sang `SUCCEEDED`.
3. Dùng mã giao dịch do cổng xác nhận để định danh `(Source, OperationKey)`. Nếu nhận lại cùng xác nhận cho giao dịch đã commit, dùng kết quả đã ghi. Mã giao dịch đã dùng cho yêu cầu khác hoặc mã khác đến cho yêu cầu đã `SUCCEEDED` không tạo lần cộng tiền thứ hai. Cách đối chiếu và giải quyết trường hợp thanh toán thật bị trùng còn chờ chốt.

Có thể dùng cùng hợp đồng nghiệp vụ với cổng sandbox hoặc production. Phản hồi khi tài khoản không có ví gọi tạo/tra cứu yêu cầu nạp, hợp đồng endpoint callback/webhook từ cổng thanh toán (bổ sung vào [OpenAPI thiết kế](user-wallet-design.yaml) sau khi chọn cổng), lựa chọn cổng và môi trường, xác thực thông báo, cấu trúc thông tin thanh toán, phản hồi trạng thái thất bại/hết hạn và danh mục mã trả về thuộc [quyết định còn mở](../decisions/open-decisions.md#wallet-topup-pending). [Mô hình lưu yêu cầu V8](../design/data-model.md#wallet-topup-storage)
