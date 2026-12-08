# Nạp tiền vào ví

**`IMPLEMENTED` ngày 2026-12-07.** Luồng lõi chốt ngày 2026-11-29; chủ dự án chấp nhận D01–D12 và chọn demo **VNPAY Sandbox với thẻ test NCB** ngày 2026-12-06; chốt [P01–P06 cho adapter/IPN](../decisions/confirmed-decisions.md#wallet-topup-adapter-decision) ngày 2026-12-07. Hai API người dùng, IPN và tác vụ hết hạn đã triển khai, kiểm thử tự động bằng cấu hình giả lập/PostgreSQL biệt lập; chưa thử giao dịch sandbox thật. V10 đã có SQL, chưa áp dụng vào database dự án; chỉ chạy khi WalletTopUps hoàn toàn rỗng. [OpenAPI runtime](../../backend/src/main/resources/openapi/user-service.yaml) · [Kế hoạch triển khai và kiểm thử](../guides/development.md#wallet-topup-plan)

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

**Đường dẫn runtime hiện có, sẽ được thay thế.** [Điều chỉnh ngày 2026-12-08](../decisions/confirmed-decisions.md#vnpay-single-ipn-decision) chốt một IPN chung `GET /api/v1/payments/vnpay/ipn` cho WT/MP, thay path nạp ví này và không giữ alias cũ. Code/OpenAPI runtime hiện chưa đổi; các mô tả implementation và kiểm thử dưới đây phản ánh endpoint WT đang có. [Hợp đồng đích IPN chung](user-membership-purchases.md#membership-payment-ipn).

**Đã triển khai ngày 2026-12-07 theo D01–D12/P01–P06.** Nhận query server-to-server từ VNPAY. Không yêu cầu User Bearer/Service JWT nhưng **bắt buộc xác minh chữ ký thanh toán**; việc hoãn Service JWT không bỏ bước này. Chỉ mở đúng path, không mở toàn bộ `/payments/**`.

Adapter đã chốt dùng PAY 2.1.0, HMAC-SHA512 theo [hướng dẫn VNPAY](https://sandbox.vnpayment.vn/apis/docs/thanh-toan-pay/pay.html). Xác minh chữ ký trước nghiệp vụ, rồi kiểm tra merchant, mã tham chiếu/mục đích, nội dung, số tiền và kết quả. Return URL cấu hình theo môi trường, không phải nguồn quyết định ghi có. Chuyển VND sang đơn vị cổng nhân 100 bằng số nguyên có kiểm tra; đối chiếu chính xác, không chia mất phần dư. Timestamp cổng là GMT+7, chuyển UTC khi xử lý/lưu.

Chỉ ghi có từ kết quả thành công đã xác minh, gồm `vnp_ResponseCode = 00` và `vnp_TransactionStatus = 00`, đáp ứng [điều kiện thời điểm](#wallet-topup-paid-at). `PaymentSource = VNPAY:SANDBOX:<merchant-code>`; `OperationKey`/`PaymentTransactionId` là mã giao dịch VNPAY đã xác nhận, giữ dạng chuỗi và khác `"0"` khi ghi có.

IPN trả JSON riêng `{ RspCode, Message }` theo [bảng đã chốt](#wallet-topup-ipn-responses), không dùng envelope chung. Chỉ xác nhận đã cập nhật sau commit; trùng đúng giao dịch đã áp dụng được xác nhận lại. DB/commit lỗi phải cho phép cổng gửi lại, không báo đã cập nhật. Không dùng “đã xử lý” để che nội dung xung đột. Còn chuẩn bị [môi trường thực tế](../decisions/open-decisions.md#wallet-topup-pending); các lựa chọn adapter/IPN bên dưới đã được hiện thực.

<a id="wallet-topup-adapter"></a>

### Adapter URL và kiểm tra query — P01

Các giá trị gửi đi đã chốt ngày 2026-12-07:

| Tham số | Giá trị |
| --- | --- |
| `vnp_Version`, `vnp_Command`, `vnp_CurrCode` | `2.1.0`, `pay`, `VND` |
| `vnp_TmnCode` | Merchant sandbox trong cấu hình |
| `vnp_TxnRef` | `WT` + UUID `topUpId` bỏ dấu gạch nối |
| `vnp_OrderInfo` | `Nap vi <UUID topUpId bỏ dấu gạch nối>` |
| `vnp_OrderType`, `vnp_Locale`, `vnp_BankCode` | `other`, `vn`, `VNBANK`; người dùng chọn NCB tại cổng |
| `vnp_Amount` | Amount VND đã lưu nhân 100 bằng số nguyên có kiểm tra |
| `vnp_ReturnUrl` | URL cố định theo cấu hình môi trường |
| `vnp_CreateDate`, `vnp_ExpireDate` | Cùng hai mốc lưu trong DB, biểu diễn GMT+7 theo `yyyyMMddHHmmss` |
| `vnp_IpAddr` | IP từ kết nối; cấu hình proxy tin cậy khi dựng demo qua proxy/tunnel |
| `vnp_SecureHash` | HMAC-SHA512 của dữ liệu tham số đã chuẩn bị |

Từ chối query có tham số lặp hoặc encoding hỏng. Dữ liệu ký bao gồm toàn bộ trường `vnp_*` nhận được, kể cả trường chưa dùng cho nghiệp vụ, trừ `vnp_SecureHash` và `vnp_SecureHashType`. Sắp tên tham số tăng dần, form URL-encode đúng một lần, dùng `+` cho khoảng trắng. Luôn kiểm tra HMAC-SHA512, không chọn thuật toán theo query. [Hướng dẫn chữ ký VNPAY](https://sandbox.vnpayment.vn/apis/docs/chuyen-doi-thuat-toan/changeTypeHash.html)

Nhóm query dùng cho xử lý IPN:

| Nhóm | Trường và kiểm tra |
| --- | --- |
| Danh tính/nội dung yêu cầu | `vnp_TmnCode`, `vnp_TxnRef`, `vnp_OrderInfo`, `vnp_Amount`: phải khớp cấu hình và yêu cầu đã lưu |
| Kết quả | `vnp_ResponseCode`, `vnp_TransactionStatus`: kiểm tra cùng nhau theo bảng P03 |
| Chữ ký | `vnp_SecureHash`: bắt buộc xác minh; không log |
| Mã giao dịch | `vnp_TransactionNo`: giữ dạng chuỗi; bắt buộc hợp lệ, khác `"0"` khi ghi có |
| Thời điểm | `vnp_PayDate`: bắt buộc khi kết quả thành công, xử lý theo P02 |
| Thông tin ngân hàng | `vnp_BankCode`, cùng `vnp_BankTranNo`/`vnp_CardType` khi cổng cung cấp; không thay khóa giao dịch VNPAY |

Không yêu cầu `vnp_CurrCode` trong IPN vì danh sách callback thông thường không có trường này. Ràng buộc VND từ yêu cầu đã lưu và đối chiếu amount nhân 100 chính xác; không lấy thiếu trường này làm lỗi hoặc tin client chọn đơn vị tiền.

<a id="wallet-topup-paid-at"></a>

### Bằng chứng thời điểm thanh toán — P02

Dùng `vnp_PayDate` thuộc dữ liệu đã xác minh chữ ký làm bằng chứng, không dùng thời điểm nhận IPN để thay ngày thanh toán. Parse nghiêm ngặt `yyyyMMddHHmmss` theo GMT+7 rồi chuyển UTC. Khi tạo yêu cầu, ghi `CreatedAt` với độ chính xác tới giây và `ExpiresAt = CreatedAt + 15 phút`, dùng cùng hai mốc cho URL.

Chỉ tự động ghi có khi `CreatedAt <= paidAt < ExpiresAt` và `paidAt` không sau thời điểm backend nhận IPN. Không áp dung sai JWT. Kết quả thành công thiếu ngày, ngày không hợp lệ, ngoài hạn hoặc ở tương lai chuyển đối soát, không ghi có. Ví dụ hết hạn 10:15:00: thanh toán 10:14:00/IPN tới 10:20:00 vẫn có thể áp dụng; thanh toán đúng 10:15:00 chuyển đối soát. `CreditedAt` tiếp tục là thời điểm ghi có, không thay bằng `paidAt`.

<a id="wallet-topup-result-mapping"></a>

### Mapping kết quả thanh toán — P03

Áp dụng sau khi xác minh chữ ký và danh tính/nội dung giao dịch. Hai mã phải phù hợp nhau; mã lạ hoặc mâu thuẫn chuyển đối soát, không mặc định mọi mã khác `00` là `FAILED`.

| `vnp_ResponseCode` | `vnp_TransactionStatus` | Kết quả xử lý |
| --- | --- | --- |
| `00` | `00` | Xét P02 rồi ghi có một lần |
| `24` | `02` | `CANCELLED` |
| `11` | `02` | `EXPIRED` |
| `09`, `10`, `12`, `13`, `51`, `65`, `75`, `79`, `99` | `02` | `FAILED` |
| Bất kỳ, không mâu thuẫn với trạng thái | `01` | Chưa kết luận; không ghi có, cho phép retry |
| `07` hoặc trạng thái `07` | Bất kỳ | Đối soát |
| Trạng thái `04`, `05`, `06`, `09`; mã lạ hoặc hai mã mâu thuẫn | — | Đối soát, giữ dữ liệu hiện có |

Thông báo không thành công chỉ chuyển yêu cầu còn `PENDING`; không ghi đè trạng thái đã kết thúc. Bổ sung chủ dự án xác nhận khi lập kế hoạch: yêu cầu đã `EXPIRED` nhận thất bại/hủy hợp lệ thì giữ `EXPIRED`, trả `RspCode=00`, không cộng tiền. Cùng phân loại kết quả không thành công đã phản ánh cũng trả `00`; khác kết quả `FAILED`/`CANCELLED` cần đối soát `99`. Thành công hợp lệ có thể chuyển từ `FAILED`/`CANCELLED`/`EXPIRED` sang `SUCCEEDED` theo D08. Khi đã `SUCCEEDED`, không hạ trạng thái hoặc tự trừ lại ví; thông báo mâu thuẫn chuyển đối soát. [Mã phản hồi VNPAY](https://sandbox.vnpayment.vn/apis/docs/bang-ma-loi/) · [Trạng thái PAY](https://sandbox.vnpayment.vn/apis/docs/thanh-toan-pay/pay.html)

<a id="wallet-topup-ipn-responses"></a>

### Phản hồi IPN và retry — P04

GET IPN đã được ứng dụng xử lý trả HTTP 200 với JSON riêng, `Content-Type: application/json` và `Cache-Control: no-store`. `RspCode` xác nhận tình trạng xử lý tại backend, không phải `vnp_ResponseCode` hay trạng thái thanh toán. `Message` mô tả mã phản hồi, không chứa dữ liệu nội bộ.

| `RspCode` | Khi trả |
| --- | --- |
| `00` | Đã commit kết quả hợp lệ, gồm cả ghi nhận thất bại/hủy/hết hạn; hoặc kết quả không thành công phù hợp đã được phản ánh |
| `02` | Xác nhận thành công gửi lại khớp yêu cầu, nguồn, mã giao dịch, amount và ledger đã ghi có |
| `01` | Không tìm thấy yêu cầu theo tham chiếu/mục đích nạp ví |
| `04` | Số tiền không hợp lệ hoặc không khớp |
| `97` | Thiếu/sai chữ ký |
| `99` | Dữ liệu thiếu/lặp/encoding hỏng, merchant sai, DB/commit lỗi, tràn số dư, chưa hoàn tất hoặc bằng chứng/xung đột cần đối soát |

Không dùng `02` chỉ vì yêu cầu đã hết hạn hoặc có trạng thái cuối. Chỉ xác nhận cập nhật sau commit; lỗi commit rollback toàn bộ rồi trả lỗi, không báo đã xử lý. Theo tài liệu VNPAY, `00`/`02` kết thúc luồng; `01`/`04`/`97`/`99` hoặc timeout kích hoạt retry, tối đa 10 lần gọi, cách nhau 5 phút. Retry hữu hạn không thay đối soát thủ công. [Cơ chế IPN](https://sandbox.vnpayment.vn/apis/docs/thanh-toan-pay/pay.html)

Ví dụ phản hồi xác nhận xử lý, không tự khẳng định đã ghi có:

```json
{
  "RspCode": "00",
  "Message": "Confirm Success"
}
```

<a id="wallet-topup-reconciliation"></a>

### Đối soát và giới hạn bằng chứng — P05

Giữ schema V10, chưa thêm bảng/cột lưu lịch sử IPN hoặc `paidAt`. Sai amount, mã đã gắn yêu cầu khác, mã khác cho yêu cầu thành công, thời điểm mâu thuẫn hoặc tràn số dư đều không được cộng tiền; trả mã theo P04 và ghi cảnh báo.

Log đối soát có mã yêu cầu, nguồn/mã giao dịch, amount, hai mã kết quả, `paidAt`, thời điểm nhận và lý do. Không ghi chữ ký, secret, URL thanh toán đầy đủ hoặc raw query. Người vận hành tra merchant sandbox và DB, xác định kết quả và hoàn tiền thủ công qua cổng khi cần; không tự sửa ledger hoặc cộng tiền để bỏ kiểm tra.

**Giới hạn chủ dự án chấp nhận:** log vận hành không phải kho bằng chứng bền vững; schema không lưu lịch sử IPN hoặc `paidAt`, không bảo đảm lưu nguyên tử log cùng transaction. Demo cần người theo dõi, kể cả sau khi hết retry. Nếu cần lưu/xử lý đối soát bền vững, thiết kế migration mới trước phần đó; không sửa V1–V10 để bổ sung ngầm.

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

Tác vụ riêng của nạp tiền chuyển `PENDING` quá hạn sang `EXPIRED`, tuần tự với IPN bằng khóa yêu cầu. P06 chốt chạy mỗi 60 giây, tối đa 100 yêu cầu/lượt, transaction ngắn với `FOR UPDATE SKIP LOCKED` để phối hợp nhiều instance. GET có thể tính trạng thái hiệu lực trước lượt chạy tác vụ; không sửa dữ liệu trong GET. Không dọn token/phiên hoặc xóa lịch sử.

IPN thành công hợp lệ đến muộn vẫn được áp dụng một lần nếu bằng chứng xác nhận đã thanh toán trong thời hạn, kể cả trước đó ghi `EXPIRED`/`FAILED`/`CANCELLED`. Không chỉ so thời điểm nhận IPN với hạn. Thanh toán ngoài hạn hoặc bằng chứng mâu thuẫn cần đối soát, không tự ghi có.

- Cùng xác nhận đã commit: dùng kết quả đã ghi, không cộng thêm.
- Mã khác cho yêu cầu đã thành công, mã đã gắn yêu cầu khác hoặc thông tin sai: không cộng; cảnh báo theo mã tham chiếu để đối soát thủ công. Không log secret, chữ ký hoặc URL thanh toán đầy đủ.
- Đợt sandbox dùng retry IPN của cổng và đối soát thủ công. Chưa có QUERYDR tự động hoặc API hoàn tiền; hoàn tiền nếu phát sinh xử lý thủ công qua cổng.

## Implementation và kiểm thử

`WalletTopUpController` dùng Bearer, DTO riêng và header key được kiểm tra đúng một UUID. `WalletTopUpService`/`WalletTopUpRepository` dùng JDBC trong transaction Spring; POST khóa user và kiểm tra phiên bằng thời gian đầy đủ trước khi cắt giây cho CreatedAt. GET chỉ đọc, ownership theo user từ principal. Hai mã thành công là `WALLET_TOP_UP_CREATE_SUCCESS` và `WALLET_TOP_UP_GET_SUCCESS`; lỗi thiếu/khác chủ là `WALLET_TOP_UP_NOT_FOUND`.

`VnpaySandboxAdapter` tạo URL cục bộ, không gọi mạng; đọc raw query, decode UTF-8 nghiêm ngặt, xác minh chữ ký trước nghiệp vụ. `VnpayIpnService` điều phối ngoài transaction, bắt lỗi sau khi proxy transactional kết thúc để lỗi COMMIT trả `99` sau rollback. Cảnh báo từ dữ liệu đã ký nhưng lỗi bằng chứng chỉ giữ các tham chiếu đã kiểm tra định dạng; không log raw query, URL hoặc chữ ký. Chain riêng chỉ mở đúng IPN, bỏ qua Authorization; filter chặn method khác GET bằng 405/Allow GET, HEAD không chạy nghiệp vụ và không có body. GET IPN đã xử lý trả JSON riêng với no-store; hai API user giữ envelope lỗi chung.

`WalletTopUpExpiryJob` gọi transaction hết hạn mỗi 60 giây (lượt đầu sau 60 giây), tối đa 100 dòng/lượt. Tác vụ dùng SKIP LOCKED và không khóa user/ví. Lỗi rollback lượt cập nhật, log loại lỗi rồi lượt sau tiếp tục. Không thêm entity Wallet, dependency thanh toán, migration hoặc API Return URL.

Các lớp `VnpaySandboxAdapterTests`, `WalletTopUpServiceTests`, `WalletTopUpIntegrationTests` kiểm tra chữ ký với vector Python độc lập, HTTP thật, ownership, ngày thanh toán, idempotency, rollback cả COMMIT và cạnh tranh PostgreSQL. Integration chỉ bật với system property chọn `UserDB_test`, tắt lịch tự động và dùng Clock/RSA/cấu hình VNPAY giả. [Kết quả thực tế](../guides/development.md#kết-quả-kiểm-thử-mới-nhất).

## Điều kiện môi trường và giới hạn đợt này

Cần merchant sandbox, secret qua cấu hình, URL HTTPS nhận IPN, Return URL của client và database demo/test riêng. P06 chốt tên `VNPAY_TMN_CODE`, `VNPAY_HASH_SECRET`, `VNPAY_RETURN_URL`, backend chỉ dùng URL thanh toán sandbox. Thiếu cấu hình vẫn cho ứng dụng khởi động; tạo yêu cầu mới trả 503 trước ghi DB, GET trạng thái vẫn đọc được. Đã bind cấu hình và thêm placeholder trong `.env.example`. Hạn mức qua `WALLET_TOP_UP_MIN_AMOUNT`/`WALLET_TOP_UP_MAX_AMOUNT`; cấu hình mới phải phù hợp giới hạn amount của cổng. `app.wallet.top-up.expiration-enabled=false` chỉ tắt lịch tự động trong test; service hết hạn vẫn gọi trực tiếp được. Gửi lại cùng key/amount lấy yêu cầu đã lưu trước khi xét cấu hình/hạn mức hiện tại, không sinh URL mới.

Không chép secret vào docs, `.env.example` hoặc Git. Chốt giao thức không đồng nghĩa đã có tài khoản/cấu hình. Merchant/HTTPS IPN/Return URL/DB demo cần trước thử xuyên suốt, không chặn viết kiểm thử tự động. Mọi response của hai API người dùng có `Cache-Control: no-store`, áp dụng [HTTP/lỗi chung](http-errors.md).

[V10](../design/data-model.md#wallet-topup-v10-design) lưu key, hạn và thông tin cần trả lại; không sửa V1–V9. [Kế hoạch triển khai/kiểm thử](../guides/development.md#wallet-topup-plan) đã duyệt về phạm vi; phần migration có kiểm thử riêng, ba API có kiểm thử tự động, chưa thử giao dịch sandbox thật. Luồng VIP có [hợp đồng riêng chốt tiếp ngày 2026-12-08](user-membership-purchases.md#membership-purchase-payment): VNPAY Sandbox và IPN chung ở thiết kế; theo điều chỉnh tiếp cùng ngày, endpoint chung sẽ thay path nạp ví hiện tại, không giữ alias. Runtime chưa đổi và vẫn chỉ xử lý WT. Lựa chọn VIP đến từ xác nhận riêng P01–P05, không suy ra từ quyết định nạp trước đó.
