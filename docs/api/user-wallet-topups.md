# Nạp tiền vào ví

**`DESIGN_ONLY`.** Luồng lõi chốt ngày 2026-11-29; chủ dự án chấp nhận D01–D12 và chọn demo **VNPAY Sandbox với thẻ test NCB** ngày 2026-12-06. Hai API người dùng và một IPN chưa triển khai. V10 đã có SQL theo xác nhận tiếp theo, chưa áp dụng vào database dự án; chỉ chạy khi WalletTopUps hoàn toàn rỗng. [Quyết định đã chốt](../decisions/confirmed-decisions.md#wallet-topup-sandbox-decision) · [OpenAPI thiết kế](user-wallet-design.yaml) · [Kế hoạch triển khai và kiểm thử](../guides/development.md#wallet-topup-plan)

## Phạm vi và luồng demo

User Service sở hữu yêu cầu nạp và ghi có ví. Web/Android dùng User Bearer, envelope chung và danh tính từ phiên hợp lệ. Demo dùng merchant sandbox và database dev/test riêng, không trả tiền thật hoặc bắt buộc quét QR. Không có API công khai tự đánh dấu đã thanh toán để cộng tiền.

1. Client giữ một UUID làm `Idempotency-Key` trước khi POST số tiền, ví dụ 50.000 VND.
2. Backend lưu yêu cầu `PENDING`, commit rồi trả URL thanh toán sandbox.
3. Người dùng mở URL, chọn thẻ ATM/tài khoản nội địa NCB và nhập dữ liệu thử.
4. VNPAY gửi IPN; backend xác minh rồi ghi có một lần. Return URL đưa client về trang kết quả, client GET trạng thái; chỉ `SUCCEEDED` xác nhận đã cộng tiền.
5. Số dư demo có thể dùng thử luồng giữ/hoàn/khấu trừ cọc.

Thẻ test công khai: NCB, số `9704198526191432198`, chủ thẻ `NGUYEN VAN A`, ngày phát hành `07/15`, OTP `123456`. Chỉ dùng trên sandbox. [Thông tin test chính thức](https://sandbox.vnpayment.vn/apis/docs/gioi-thieu/) · [Thẻ thử các tình huống lỗi](https://sandbox.vnpayment.vn/apis/vnpay-demo/)

<a id="wallet-topup-create"></a>

## POST /api/v1/users/me/wallet/top-ups

Lấy chủ ví từ phiên đăng nhập, không nhận `userId`. JSON chỉ nhận `amount`, chuỗi số nguyên VND dương trong phạm vi `BIGINT`, không có dấu/phần thập phân/số 0 đầu. Hạn mức sandbox mặc định **5.000–5.000.000 VND/lần**, cấu hình theo môi trường và kiểm tra theo giá trị số. Header `Idempotency-Key` bắt buộc, đúng một giá trị UUID; thiếu/sai dùng 400 `VALIDATION_ERROR` với bộ mã con hiện có. Không nhận return URL từ client.

```json
{
  "amount": "50000"
}
```

User Service tạo yêu cầu `PENDING` trong `WalletTopUps`; tạo mới trả 201 `WALLET_TOP_UP_CREATE_SUCCESS`. Data luôn có `topUpId` UUID, `amount`, `status` và `payment`. Khi còn `PENDING` và chưa hết hạn, `payment` có đủ `provider: VNPAY`, `paymentUrl` và `expiresAt` UTC không null. Khi đã kết thúc, `payment: null`. Hạn cố định **15 phút từ lúc tạo**, không gia hạn khi gửi lại. Tạo yêu cầu chưa làm thay đổi số dư.

| Trường hợp | Kết quả đã chốt |
| --- | --- |
| Cùng user, key và amount đã commit | 200 `WALLET_TOP_UP_CREATE_SUCCESS`, cùng ID, trạng thái hiện tại và thông tin thanh toán còn hiệu lực; không phát URL/hạn mới |
| Cùng user/key nhưng amount khác | 409 `IDEMPOTENCY_CONFLICT`, data null |
| User không có ví | 403 `ACCESS_DENIED`, data null; không tự tạo ví |
| Thiếu cấu hình/phụ thuộc tạm lỗi | 503 `SERVICE_UNAVAILABLE` trước khi tạo yêu cầu |

Hai user có thể dùng cùng UUID mà không trùng yêu cầu. Muốn nạp lần mới dùng key mới; timeout phải gửi lại key cũ. Không tự xóa key hoặc đặt TTL lưu key trong đợt này. Cấu trúc `payment` minh họa, URL là placeholder không sử dụng được:

```json
{
  "provider": "VNPAY",
  "paymentUrl": "https://sandbox.vnpayment.vn/paymentv2/vpcpay.html?demo=placeholder",
  "expiresAt": "2026-12-06T03:15:00Z"
}
```

Transaction tạo yêu cầu khóa cùng user và kiểm tra lại user/phiên sau khóa, mất hiệu lực dùng `SESSION_INACTIVE`. Tuần tự hóa cùng user/key và giữ UNIQUE ở database. Lưu yêu cầu cùng thông tin cần trả lại trong transaction, chỉ trả thành công sau commit.

<a id="wallet-topup-get"></a>

## GET /api/v1/users/me/wallet/top-ups/{topUpId}

Tra theo UUID `topUpId` và user từ phiên. Không tồn tại hoặc thuộc user khác đều trả 404 `WALLET_TOP_UP_NOT_FOUND`, data null. Không có ví trả 403 `ACCESS_DENIED`; UUID sai dùng 400 `VALIDATION_ERROR` theo bộ mã con hiện có.

Thành công 200 `WALLET_TOP_UP_GET_SUCCESS`. Data có các trường như POST và thêm `creditedAt` luôn xuất hiện: UTC khi đã ghi có, null khi chưa ghi có. GET chỉ đọc DB, không gọi cổng mỗi lần polling hoặc cập nhật DB. Khi đã tới hạn mà tác vụ chưa cập nhật, trả trạng thái hiệu lực `EXPIRED` và `payment: null`; chưa thể kết luận không có thanh toán đang chờ IPN. `SUCCEEDED` nghĩa là transaction ghi có đã commit. Ví dụ:

```json
{
  "success": true,
  "messageCode": "WALLET_TOP_UP_GET_SUCCESS",
  "message": "Lấy trạng thái nạp tiền thành công",
  "data": {
    "topUpId": "0f4df00c-f2bf-4d5f-9ef5-42203deeb92e",
    "amount": "50000",
    "status": "SUCCEEDED",
    "payment": null,
    "creditedAt": "2026-12-06T03:05:00Z"
  }
}
```

<a id="wallet-topup-ipn"></a>

## GET /api/v1/payments/vnpay/top-ups/ipn

**API mới được duyệt ngày 2026-12-06, chưa triển khai.** Nhận query server-to-server từ VNPAY. Không yêu cầu User Bearer/Service JWT nhưng **bắt buộc xác minh chữ ký thanh toán**; việc hoãn Service JWT không bỏ bước này. Chỉ mở đúng path, không mở toàn bộ `/payments/**`.

Adapter dự kiến dùng PAY 2.1.0, HMAC-SHA512 theo [hướng dẫn VNPAY](https://sandbox.vnpayment.vn/apis/docs/thanh-toan-pay/pay.html). Kiểm tra checksum, merchant, mã tham chiếu/mục đích nạp ví, số tiền và kết quả. Không lấy tùy ý một giá trị của tham số lặp. Return URL cấu hình theo môi trường, không phải nguồn quyết định ghi có. Chuyển VND sang đơn vị cổng nhân 100 bằng số nguyên có kiểm tra; đối chiếu chính xác, không chia mất phần dư. Timestamp cổng là GMT+7, chuyển UTC khi xử lý/lưu.

Chỉ ghi có từ kết quả thành công đã xác minh, gồm `vnp_ResponseCode = 00` và `vnp_TransactionStatus = 00`. `PaymentSource = VNPAY:SANDBOX:<merchant-code>`; `OperationKey`/`PaymentTransactionId` là mã giao dịch VNPAY đã xác nhận, giữ dạng chuỗi. Tham chiếu gửi đi phải phân biệt mục đích nạp và UUID. Cách mã hóa cụ thể là chi tiết kỹ thuật cần hoàn thiện khi thiết kế adapter.

IPN trả JSON riêng `{ RspCode, Message }` theo cổng, không dùng envelope chung. Chỉ xác nhận đã cập nhật sau commit; trùng đúng giao dịch đã áp dụng được xác nhận lại. DB/commit lỗi phải cho phép cổng gửi lại, không báo đã cập nhật. Không dùng “đã xử lý” để che nội dung xung đột. Mapping đầy đủ mã IPN, query và tình huống đối soát được hoàn thiện theo tài liệu cổng trước khi code phần bị ảnh hưởng; xem [phần còn mở](../decisions/open-decisions.md#wallet-topup-pending).

### Transaction ghi có và cạnh tranh

Sau xác minh, dùng `READ_COMMITTED`: khóa thao tác theo nguồn/mã giao dịch → khóa yêu cầu → khóa dòng `Wallets`. Đọc lại kết quả dưới khóa. Trong cùng transaction, tăng `AvailableBalance`, cập nhật `Wallets.UpdatedAt`, ghi `TOPUP` (`HeldDelta = 0`, không có khoản giữ), gắn tham chiếu thanh toán và đặt yêu cầu `SUCCEEDED` cùng `CreditedAt`. Đối chiếu ledger đúng chủ ví, loại và amount; giữ UNIQUE/FK V7–V8. Lỗi ghi/commit rollback toàn bộ, không giữ khóa DB khi chờ mạng cổng.

Kiểm tra tràn số trước cộng, không cắt số dư hoặc ghi có một phần. `HeldBalance` và khoản cọc không đổi; dùng cùng khóa ví với nghiệp vụ cọc. User đã `BANNED` hoặc phiên hết hạn sau khi bắt đầu thanh toán vẫn được ghi có từ IPN hợp lệ; không mở khóa hay phục hồi phiên/token.

### Trạng thái và kết quả đến muộn

| Trạng thái | Ý nghĩa |
| --- | --- |
| `PENDING` | Chờ kết quả, chưa ghi có |
| `SUCCEEDED` | Đã ghi có và commit; không bị thông báo thất bại đến sau hạ trạng thái |
| `FAILED` | Cổng xác nhận thất bại, chưa ghi có |
| `CANCELLED` | Cổng xác nhận người dùng hủy, chưa ghi có; đóng trình duyệt chưa chứng minh đã hủy |
| `EXPIRED` | Qua hạn yêu cầu mà chưa áp dụng kết quả thành công |

Tác vụ riêng của nạp tiền chuyển `PENDING` quá hạn sang `EXPIRED`, theo lô và tuần tự với IPN bằng khóa yêu cầu. GET có thể tính trạng thái hiệu lực trước lượt chạy tác vụ; không sửa dữ liệu trong GET. Không dọn token/phiên hoặc xóa lịch sử.

IPN thành công hợp lệ đến muộn vẫn được áp dụng một lần nếu bằng chứng xác nhận đã thanh toán trong thời hạn, kể cả trước đó ghi `EXPIRED`/`FAILED`/`CANCELLED`. Không chỉ so thời điểm nhận IPN với hạn. Thanh toán ngoài hạn hoặc bằng chứng mâu thuẫn cần đối soát, không tự ghi có.

- Cùng xác nhận đã commit: dùng kết quả đã ghi, không cộng thêm.
- Mã khác cho yêu cầu đã thành công, mã đã gắn yêu cầu khác hoặc thông tin sai: không cộng; cảnh báo theo mã tham chiếu để đối soát thủ công. Không log secret, chữ ký hoặc URL thanh toán đầy đủ.
- Đợt sandbox dùng retry IPN của cổng và đối soát thủ công. Chưa có QUERYDR tự động hoặc API hoàn tiền; hoàn tiền nếu phát sinh xử lý thủ công qua cổng.

## Điều kiện môi trường và giới hạn đợt này

Cần merchant sandbox, secret qua cấu hình, URL HTTPS nhận IPN, Return URL của client và database demo/test riêng. Không chép secret vào docs, `.env.example` hoặc Git. Chốt giao thức không đồng nghĩa đã có tài khoản/cấu hình. Mọi response của hai API người dùng có `Cache-Control: no-store`, áp dụng [HTTP/lỗi chung](http-errors.md).

[V10](../design/data-model.md#wallet-topup-v10-design) lưu key, hạn và thông tin cần trả lại; không sửa V1–V9. [Kế hoạch triển khai/kiểm thử](../guides/development.md#wallet-topup-plan) đã duyệt về phạm vi; phần migration có kiểm thử riêng, API và sandbox chưa chạy. Luồng VIP có hợp đồng riêng; chọn VNPAY cho nạp tiền không tự chốt cổng/callback của VIP.
