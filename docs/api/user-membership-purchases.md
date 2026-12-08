# Mua và gia hạn VIP

**`DESIGN_ONLY`.** Luồng lõi chốt ngày 2026-11-29; chủ dự án chấp nhận **P01–P05 ngày 2026-12-08** cho hợp đồng Admin, VNPAY Sandbox, hai API VIP, vòng đời và phạm vi V11. Chưa triển khai code nghiệp vụ hoặc thử thanh toán VIP. V11 sau đó đã có SQL/kiểm thử migration, chưa áp dụng DB dự án. Runtime giữ 29 API; thiết kế đích giữ 31 API với hai API VIP mới. IPN chung sẽ thay đường dẫn IPN nạp ví, không giữ alias; việc chuyển đổi chưa triển khai. [Điều chỉnh IPN ngày 2026-12-08](../decisions/confirmed-decisions.md#vnpay-single-ipn-decision). [Quyết định đã chốt](../decisions/confirmed-decisions.md#membership-purchase-contract-decision) · [OpenAPI thiết kế](user-wallet-design.yaml)

User Service sở hữu đơn `MembershipPurchases`, Admin Service sở hữu gói `MembershipPackages`. Mua mới và gia hạn dùng chung luồng thanh toán riêng với ví cọc. Hợp đồng đã chấp nhận không phải bằng chứng API phía Admin đã triển khai.

<a id="membership-package-admin-contract"></a>

## Hợp đồng lấy gói từ Admin — P01

User Service gọi **Admin Service**: `GET /api/v1/internal/membership-packages/{packageId}`. Endpoint này thuộc Admin, không tính vào 31 API của User Service; Service JWT tiếp tục hoãn trong giai đoạn chức năng. Response dùng envelope chung với `data` đủ bốn trường không null:

```json
{
  "packageId": "vip-30",
  "price": "50000",
  "durationDays": 30,
  "active": true
}
```

- `packageId` là chuỗi không rỗng/trắng, khớp mã yêu cầu, lưu TEXT theo V9. `price` là chuỗi số nguyên VND dương trong BIGINT; `durationDays` là integer/int32 dương theo số ngày cố định. Giá phải phù hợp hạn mức sandbox đã cấu hình.
- Gói thiếu trả `404 MEMBERSHIP_PACKAGE_NOT_FOUND`; ngừng bán trả `409 MEMBERSHIP_PACKAGE_UNAVAILABLE` ở API tạo đơn của User Service. Admin timeout/lỗi/dữ liệu không hợp lệ dùng `503 SERVICE_UNAVAILABLE`, chưa tạo đơn; không chuyển nguyên response lỗi nội bộ cho client.
- Gọi Admin với timeout hữu hạn ngoài transaction ghi. Lưu giá/số ngày lấy được để lập đơn; thay đổi hoặc ngừng bán gói sau đó không ảnh hưởng đơn đã tạo. IPN không gọi lại Admin. Triển khai phía Admin/base URL môi trường cần phối hợp trước tích hợp; test có thể giả lập HTTP.

<a id="membership-purchase-create"></a>

## POST /api/v1/users/me/membership/purchases

User Bearer hợp lệ, user ACTIVE và phiên đúng owner/còn hiệu lực. POST yêu cầu thêm READER, cho phép nhiều role; không dùng số dư ví cọc. Backend lấy người mua từ phiên, không nhận userId.

Header `Idempotency-Key` bắt buộc đúng một UUID, phạm vi theo user và luồng VIP. JSON chỉ nhận `packageId` string bắt buộc, không null/rỗng/trắng; từ chối trường lạ. Validation/header/UUID dùng bộ mã con hiện có.

```json
{
  "packageId": "vip-30"
}
```

Tra đơn theo user/key trước khi lấy gói mới. Nếu chưa có, gọi Admin ngoài transaction ghi; khi ghi khóa cùng user, lấy now, kiểm tra lại user/phiên/READER và key rồi tạo đơn. Lỗi ghi/commit rollback toàn bộ, thành công chỉ trả sau commit. Không giữ khóa DB khi chờ Admin hoặc cổng.

| Trường hợp | HTTP / messageCode |
| --- | --- |
| Tạo đơn mới PENDING | 201 `MEMBERSHIP_PURCHASE_CREATE_SUCCESS` |
| Gửi lại cùng user/key/packageId đã commit | 200, cùng mã, trả đơn và trạng thái hiện tại |
| Cùng user/key nhưng packageId khác | 409 `IDEMPOTENCY_CONFLICT` |
| Không có READER | 403 `ACCESS_DENIED` |
| Gói thiếu / ngừng bán | 404 `MEMBERSHIP_PACKAGE_NOT_FOUND` / 409 `MEMBERSHIP_PACKAGE_UNAVAILABLE` |
| Admin/cấu hình thanh toán không khả dụng, dữ liệu gói không hợp lệ | 503 `SERVICE_UNAVAILABLE`, chưa tạo đơn |

Gửi lại đơn đã commit không gọi Admin, không lấy giá mới, sinh URL mới hoặc gia hạn. Muốn mua lần khác dùng key mới; timeout gửi lại key cũ. UNIQUE theo user/key bảo vệ cạnh tranh.

<a id="membership-purchase-get"></a>

## GET /api/v1/users/me/membership/purchases/{purchaseId}

User Bearer, user ACTIVE và phiên hợp lệ; không yêu cầu thêm READER khi đọc đơn đã thuộc mình. Tra bằng UUID purchaseId và user từ phiên. Thiếu/khác chủ đều trả `404 MEMBERSHIP_PURCHASE_NOT_FOUND`, data null. UUID sai dùng `400 VALIDATION_ERROR`.

Thành công `200 MEMBERSHIP_PURCHASE_GET_SUCCESS`. GET chỉ đọc DB, không gọi Admin/cổng hoặc ghi trạng thái. PENDING đã tới hạn nhưng tác vụ chưa cập nhật trả trạng thái hiệu lực EXPIRED và payment null. SUCCEEDED xác nhận cập nhật VIP đã commit. Hạng/hạn hiện tại đọc từ [GET hồ sơ](user-wallet-reads.md#wallet-profile-get).

## Response chung của hai API — P03

Envelope chung, mọi response có Cache-Control no-store. Data đủ bảy trường; chỉ payment/appliedAt nhận null:

| Trường | Kiểu / quy tắc |
| --- | --- |
| purchaseId | UUID do User Service cấp |
| packageId | String mã gói đã lưu |
| price | Chuỗi số nguyên VND dương đã lưu |
| durationDays | Integer/int32 dương đã lưu |
| status | PENDING, SUCCEEDED, FAILED, CANCELLED, EXPIRED |
| payment | Khi PENDING/chưa hết hạn: provider VNPAY, paymentUrl, expiresAt UTC; kết thúc/hết hạn: null |
| appliedAt | UTC khi đã áp dụng VIP; chưa áp dụng: null |

Ví dụ GET sau khi đã áp dụng:

```json
{
  "success": true,
  "messageCode": "MEMBERSHIP_PURCHASE_GET_SUCCESS",
  "message": "Lấy trạng thái đơn mua VIP thành công",
  "data": {
    "purchaseId": "79d2ce9c-b394-49a5-aeb8-37a174887e3c",
    "packageId": "vip-30",
    "price": "50000",
    "durationDays": 30,
    "status": "SUCCEEDED",
    "payment": null,
    "appliedAt": "2026-12-08T03:05:00Z"
  }
}
```

Lỗi nghiệp vụ/xác thực dùng data null; validation dùng data.errors. Giữ lỗi user/phiên, JSON, method/media type và 500/503 theo nền tảng. Các mã VIP mới chốt hợp đồng, chưa có enum/runtime.

<a id="membership-purchase-payment"></a>

## Thanh toán VNPAY Sandbox — P02/P04

VIP dùng VNPAY Sandbox/thẻ test NCB, cùng merchant và cấu hình secret/Return URL hiện có. Hạn thanh toán 15 phút. Kế thừa phần ký/xác minh PAY 2.1.0/HMAC-SHA512 của [adapter nạp tiền](user-wallet-topups.md#wallet-topup-adapter), phân biệt mục đích:

| Luồng | vnp_TxnRef | vnp_OrderInfo |
| --- | --- | --- |
| Nạp ví | WT + UUID bỏ gạch nối, giữ hiện hành | `Nap vi <UUID bỏ gạch nối>` |
| Mua/gia hạn VIP | MP + UUID bỏ gạch nối | `Mua VIP <UUID bỏ gạch nối>` |

Nguồn tiếp tục là `VNPAY:SANDBOX:<merchant-code>`. Thanh toán VIP không cộng/trừ số dư hoặc ghi giao dịch ví. Return URL chỉ đưa client trở lại để GET trạng thái, không áp dụng VIP.

<a id="membership-payment-ipn"></a>

## GET /api/v1/payments/vnpay/ipn — thay endpoint nạp ví

**DESIGN_ONLY.** Đăng ký URL HTTPS này với merchant khi tích hợp. Không User Bearer/Service JWT nhưng bắt buộc xác minh chữ ký trước phân luồng WT/MP và nghiệp vụ. Chỉ mở đúng path; method khác GET trả 405/Allow GET trước nghiệp vụ, HEAD không áp dụng thanh toán. Khi triển khai, thay [endpoint nạp hiện tại](user-wallet-topups.md#wallet-topup-ipn) bằng path chung này; không giữ `/api/v1/payments/vnpay/top-ups/ipn` làm endpoint/alias thứ hai. Code và OpenAPI runtime hiện vẫn ở path cũ, chỉ xử lý WT; lượt này chưa chuyển đổi. Cấu hình IPN merchant/Gateway/proxy nếu có phải cập nhật sang path chung khi triển khai.

Kiểm tra merchant, mục đích, tham chiếu, nội dung, số tiền và thời điểm như nạp. Thành công bắt buộc mã giao dịch hợp lệ khác "0" và vnp_PayDate đã ký, parse GMT+7 sang UTC. CreatedAt chính xác tới giây, ExpiresAt sau đúng 15 phút. Chỉ áp dụng khi `CreatedAt <= paidAt < ExpiresAt` và paidAt không sau lúc nhận IPN; không dùng dung sai JWT.

Kế thừa [mapping kết quả](user-wallet-topups.md#wallet-topup-result-mapping) và [RspCode](user-wallet-topups.md#wallet-topup-ipn-responses) tương ứng: 00 sau xử lý hợp lệ; 02 chỉ thành công gửi lại khớp đơn/nguồn/mã giao dịch/giá và kết quả đã áp dụng; 01 thiếu đơn; 04 sai tiền; 97 thiếu/sai chữ ký; 99 dữ liệu/hạ tầng/bằng chứng hoặc xung đột cần đối soát. GET IPN đã xử lý trả HTTP 200/JSON RspCode/Message riêng, no-store; không xác nhận thành công khi COMMIT lỗi.

Thông báo không thành công hợp lệ chỉ chuyển đơn PENDING sang FAILED/CANCELLED/EXPIRED. Cùng kết quả không thành công đã phản ánh trả 00; EXPIRED nhận thất bại/hủy hợp lệ giữ EXPIRED và trả 00. Thành công hợp lệ đến muộn vẫn áp dụng một lần từ FAILED/CANCELLED/EXPIRED nếu thanh toán trong hạn. SUCCEEDED không bị hạ trạng thái; mã giao dịch khác/thông báo mâu thuẫn chuyển đối soát, không cộng thêm ngày.

### Transaction và tính hạn

1. Sau xác minh, READ_COMMITTED khóa theo nguồn/mã giao dịch, dùng cùng quy ước với nạp ví. Kiểm tra mã đã áp dụng ở cả hai luồng: UNIQUE V9 chỉ trong MembershipPurchases, không tự bảo đảm duy nhất với WalletTopUps/ledger.
2. Khóa đơn rồi khóa cùng user với các writer hiện có, đọc lại đơn và hạng/hạn dưới khóa. Xác nhận trùng khớp dùng kết quả đã ghi; giao dịch đã áp dụng nơi khác không áp dụng tiếp. Không giữ khóa DB khi gọi mạng.
3. Xác định mốc tính hạn sau khi khóa. Nếu `MembershipTier = VIP` và `VipExpiredAt` còn trong tương lai, cộng thời hạn gói vào hạn hiện tại. Với hạng `FREE` hoặc hạn VIP đã qua hay vừa chạm mốc hết hạn, cộng thời hạn gói từ thời điểm áp dụng giao dịch. Ví dụ VIP còn 10 ngày và mua thêm gói 30 ngày thì còn 40 ngày.
4. Cập nhật `MembershipTier = VIP`, hạn mới, mã thanh toán, AppliedAt và đơn SUCCEEDED cùng transaction. Lỗi tính hạn/ghi/commit không cập nhật một phần; chỉ xác nhận sau commit.
5. User bị BANNED hoặc phiên hết hiệu lực sau khi tạo đơn vẫn nhận VIP từ thanh toán hợp lệ; không đổi trạng thái khóa/phục hồi phiên/token. Hai API người dùng vẫn yêu cầu user/phiên hợp lệ.
6. Admin chỉnh hạng và IPN theo thứ tự khóa user trong DB: IPN áp dụng sau có thể nâng lại VIP từ FREE; Admin chỉnh sau có thể hạ hạng. Không ưu tiên hoặc hủy đơn ngầm khi Admin chỉnh hạng.

Hồ sơ trả hạng hiệu lực `FREE` sau khi VIP hết hạn và hiển thị ngày hết hạn đã lưu. [Hợp đồng hồ sơ](user-wallet-reads.md#wallet-profile-get)

Tác vụ hết hạn mỗi 60 giây, tối đa 100 đơn/lượt, khóa đơn với FOR UPDATE SKIP LOCKED; GET chỉ tính trạng thái hiệu lực. Đối soát thủ công và giới hạn log như [demo nạp](user-wallet-topups.md#wallet-topup-reconciliation): chưa có kho bằng chứng bền vững/lịch sử IPN/paidAt hoặc hoàn tiền tự động. Không log secret, chữ ký, raw query hoặc URL đầy đủ.

<a id="membership-purchase-expiry-storage"></a>

## VIP hết hạn và migration V11 — P05

Giữ hạng/hạn đã lưu khi VIP hết hạn; GET hồ sơ và GET user nội bộ tiếp tục tính hạng hiệu lực FREE bằng logic hiện có. Không thêm tác vụ tự hạ hạng.

[V11 đã có SQL](../design/data-model.md#membership-purchase-v11-design) chỉ mở rộng MembershipPurchases với IdempotencyKey, ExpiresAt, PaymentUrl, UNIQUE user/key, kiểm tra hạn/URL/năm trạng thái và index PENDING. Giữ ràng buộc thanh toán/AppliedAt của V9. Khóa bảng, chỉ nâng khi MembershipPurchases hoàn toàn rỗng; có dữ liệu phải dừng, không xóa/backfill giả. SQL và kiểm thử migration đã có theo yêu cầu tiếp; chỉ kiểm thử trên PostgreSQL biệt lập, chưa kiểm tra dữ liệu/chạy migration DB dự án, không sửa V1–V10.

## Phần môi trường còn lại

P01–P05 đã chốt. Còn phối hợp triển khai API Admin/base URL môi trường, merchant/secret, HTTPS IPN chung, Return URL và DB demo/test trước thử xuyên suốt; test tự động có thể giả lập Admin/VNPAY và dùng PostgreSQL biệt lập. V11 đã có SQL và kiểm thử; áp dụng môi trường đích cần kiểm tra điều kiện bảng rỗng, không tự xóa đơn để vượt guard. [Theo dõi tích hợp](../decisions/open-decisions.md#membership-purchase-pending)
