# Bản đồ API Library User Service

**34 API đã triển khai.** IPN chung `GET /api/v1/payments/vnpay/ipn` xác minh chữ ký rồi phân luồng nạp ví `WT` và mua/gia hạn VIP `MP`. [Quyết định chuyển đường dẫn IPN](../decisions/confirmed-decisions.md#vnpay-single-ipn-decision)

## 20 API V1 đã triển khai

Toàn bộ **20/20 API V1** đã triển khai (`IMPLEMENTED`); xem tổng quan hiện trạng tại [docs/README.md](../README.md) và lịch sử triển khai tại [changelog.md](../changelog.md). 12 use case không tương ứng một-một với 20 endpoint; hai endpoint nội bộ phục vụ Borrow/Admin Service và introspection phục vụ Gateway.

Ngày 2026-11-01 đã thêm [OpenAPI và Swagger UI](openapi.md) để đọc đủ 20 operation này. [Đặc tả YAML](../../backend/src/main/resources/openapi/user-service.yaml) ghi trạng thái `IMPLEMENTED` cho cả 20 operation, gồm hai API UC09 mới. UI tắt `Try it out`.

| # | Method và đường dẫn | Luồng | Danh tính/điều kiện đầu vào |
| --- | --- | --- | --- |
| 1 | [POST /api/v1/auth/register/request-code](current-contract.md#register-request-code) | UC01 | Công khai, username/email |
| 2 | [POST /api/v1/auth/register](current-contract.md#register) | UC01 | Công khai, OTP REGISTER và dữ liệu đăng ký |
| 3 | [POST /api/v1/auth/login](current-contract.md#login) | UC02 | Username/email và mật khẩu |
| 4 | [POST /api/v1/auth/refresh](current-contract.md#refresh) | UC03 | Refresh token, không yêu cầu access token còn hạn |
| 5 | [POST /api/v1/auth/logout](current-contract.md#logout) | UC04 | Refresh token kể cả token cũ còn xác định được phiên |
| 6 | [POST /api/v1/auth/forgot-password/request-code](current-contract.md#forgot-password-request-code) | UC05 | Công khai, email |
| 7 | [POST /api/v1/auth/reset-password](current-contract.md#reset-password) | UC05 | OTP PASSWORD_RESET và mật khẩu mới |
| 8 | [GET /api/v1/users/me](current-contract.md#profile-get) | UC06, gồm hạng hội viên và số dư ví | Access token, user ACTIVE, phiên hợp lệ |
| 9 | [PATCH /api/v1/users/me](current-contract.md#profile-update) | UC06 | Như trên; chỉ fullName/phoneNumber |
| 10 | [PUT /api/v1/users/me/password](current-contract.md#password-change) | UC07 | Phiên hợp lệ và mật khẩu hiện tại |
| 11 | [POST /api/v1/auth/google](current-contract.md#google) | UC08 | Google ID Token được server xác minh |
| 12 | [POST /api/v1/auth/google/register](current-contract.md#google-register) | UC08 | registrationToken hợp lệ và dữ liệu hoàn tất |
| 13 | [POST /api/v1/users/me/password/request-code](current-contract.md#password-request-code) | UC09 | Phiên hợp lệ, user chưa có mật khẩu |
| 14 | [POST /api/v1/users/me/password/set](current-contract.md#password-set) | UC09 | Phiên hợp lệ, OTP SET_PASSWORD, mật khẩu mới |
| 15 | [GET /api/v1/internal/users/{id}](current-contract.md#internal-user-get) | Borrow Service, Book Service và Admin Service, gồm hạng hội viên và hạn VIP | Hiện tin tưởng service gọi. [Quyền Service JWT của Book Service](../decisions/open-decisions.md#internal-membership-pending) còn chờ chốt |
| 16 | [PATCH /api/v1/internal/users/{id}/status](current-contract.md#internal-user-status) | Admin Service | Giai đoạn chức năng tin tưởng service; vẫn yêu cầu X-Admin-Access-Token và actor ADMIN hợp lệ; Service JWT/users:status:write bổ sung sau |
| 17 | [GET /api/v1/users/me/sessions](sessions.md#session-list) | UC10 | Phiên hợp lệ, chỉ dữ liệu của mình |
| 18 | [DELETE /api/v1/users/me/sessions/{sessionId}](sessions.md#session-revoke) | UC11 | Phiên hợp lệ; phiên đích của mình và khác sid |
| 19 | [POST /api/v1/users/me/sessions/revoke-others](sessions.md#session-revoke-others) | UC12 | Phiên hợp lệ; giữ sid từ token đã xác minh |
| 20 | [POST /api/v1/internal/oauth2/introspect](sessions.md#introspect) | Gateway | Giai đoạn chức năng tin tưởng service; user token vẫn trong form body; Service JWT/tokens:introspect bổ sung sau |

<a id="user-wallet-design"></a>

## Phạm vi Wallet

Phạm vi gồm hai phần mở rộng V1 và 11 API bổ sung, bao gồm một IPN chung. User Service dùng API lấy gói thuộc Admin để tạo đơn VIP. [OpenAPI runtime](../../backend/src/main/resources/openapi/user-service.yaml) · [Quyết định còn mở](../decisions/open-decisions.md#user-wallet-pending)

### Ví và hội viên nội bộ `IMPLEMENTED`

| Method và đường dẫn | Luồng |
| --- | --- |
| [GET /api/v1/users/me/wallet/transactions](user-wallet-reads.md#wallet-transactions-get) | Xem lịch sử ví |
| [POST /api/v1/internal/wallet/hold](user-wallet-deposits.md#deposit-hold) | Giữ cọc cho Borrow |
| [POST /api/v1/internal/wallet/release](user-wallet-deposits.md#deposit-release) | Hoàn cọc cho Borrow |
| [POST /api/v1/internal/wallet/deduct](user-wallet-deposits.md#deposit-deduct) | Khấu trừ cọc cho Borrow |
| [GET /api/v1/internal/users/{id}/wallet](internal-membership.md#internal-admin-wallet-get) | Admin và Borrow xem số dư khả dụng và số dư đang giữ |
| [PATCH /api/v1/internal/users/{id}/membership](internal-membership.md#internal-admin-membership-patch) | Admin nâng/hạ hạng hội viên |
| [POST /api/v1/users/me/wallet/top-ups](user-wallet-topups.md#wallet-topup-create) | Tạo yêu cầu nạp |
| [GET /api/v1/users/me/wallet/top-ups/{topUpId}](user-wallet-topups.md#wallet-topup-get) | Tra cứu yêu cầu nạp |

### Mua/gia hạn VIP và IPN chung `IMPLEMENTED`

| Method và đường dẫn | Luồng |
| --- | --- |
| [POST /api/v1/users/me/membership/purchases](user-membership-purchases.md#membership-purchase-create) | Tạo đơn mua/gia hạn VIP |
| [GET /api/v1/users/me/membership/purchases/{purchaseId}](user-membership-purchases.md#membership-purchase-get) | Tra cứu đơn VIP |
| [GET /api/v1/payments/vnpay/ipn](user-membership-purchases.md#membership-payment-ipn) | Thay endpoint IPN nạp ví hiện tại, phân luồng WT/MP sau xác minh chữ ký; không giữ alias cũ |

Đường dẫn `/api/v1/payments/vnpay/top-ups/ipn` đã được gỡ. Merchant và proxy/Gateway, nếu có, trỏ về IPN chung khi tích hợp.

### 2 API V1 được mở rộng

| Method và đường dẫn | Phần mở rộng | Trạng thái |
| --- | --- | --- |
| [GET /api/v1/users/me](user-wallet-reads.md#wallet-profile-get) | Trả hạng hội viên, hạn VIP và số dư ví | `IMPLEMENTED` |
| [GET /api/v1/internal/users/{id}](internal-membership.md#internal-membership-get) | Trả hạng hội viên và hạn VIP cho Borrow Service, Book Service và Admin Service | `IMPLEMENTED` |

<a id="admin-reads"></a>

## Ba API đọc cho Admin Service

[Chốt ngày 2026-12-14](../decisions/confirmed-decisions.md#admin-read-apis). Tổng phạm vi thiết kế là **34 API**. API 32–34 đã có trong OpenAPI runtime. [P01–P07 ngày 2026-12-16](../decisions/confirmed-decisions.md#admin-statistics-decisions) chốt kỳ thống kê chung và cách tính tỷ lệ VIP. [Điều kiện gọi và quyền đích](internal-integration.md#admin-read-access)

| # | Method và đường dẫn | Nghiệp vụ trong hồ sơ LibHub | Query |
| --- | --- | --- | --- |
| 32 | [GET /api/v1/internal/users](internal-user-management.md#internal-user-list) | `IMPLEMENTED` · FR-14 / US-14 · Danh sách tài khoản | `keyword`, `membershipTier`, `page`, `size` |
| 33 | [GET /api/v1/internal/stats/users](internal-statistics.md#internal-user-statistics) | `IMPLEMENTED` · FR-16 / US-16 · Người dùng và hội viên | Bắt buộc `from`, `to`, `granularity` |
| 34 | [GET /api/v1/internal/stats/membership-revenue](internal-statistics.md#internal-membership-revenue) | `IMPLEMENTED` · FR-16 / US-16 · Doanh thu VIP | Bắt buộc `from`, `to`, `granularity` |

API đổi role đã bị loại khỏi đề xuất. Hai PATCH hiện có chỉ cập nhật trạng thái hoặc hạng hội viên theo hợp đồng tương ứng.

## Đọc hợp đồng đúng phiên bản

Theo [quyết định ngày 2026-11-10](../decisions/confirmed-decisions.md#deferred-service-auth), giai đoạn code chức năng mặc định tin tưởng service; chỉ bổ sung xác thực/quyền service sau khi hoàn tất tất cả chức năng. Các yêu cầu Service JWT trong thiết kế và OpenAPI mô tả bước bổ sung xác thực service. Các kiểm tra user, phiên, quyền sở hữu và actor Admin vẫn áp dụng theo từng operation.

[16 API hiện hành](current-contract.md) là nơi tra cứu request/response của các API gốc theo quyết định mới nhất; [API phiên](sessions.md) duy trì 4 API mới. [Danh mục nguồn](source-catalog.md) giữ nguyên dữ liệu Excel lịch sử, không dùng làm bản hợp đồng cuối cùng. [Tích hợp nội bộ](internal-integration.md) mô tả trách nhiệm/quyền/retry; [use case](../design/use-cases.md) mô tả tương tác; [yêu cầu](../design/requirements.md) duy trì transaction.

Bản hiện hành dùng TTL và tác động lên session đã chốt thay ví dụ nguồn cũ. Mỗi operation ghi rõ điều kiện xác thực, quy tắc được xác nhận và phần còn chờ quyết định. Refresh/logout không đòi access token còn hạn; UC11 không cho chọn phiên hiện tại. Introspection dùng form URL encoded và JSON RFC 7662, không bọc envelope.

[User access token Q14 đã chốt ngày 2026-10-31](../decisions/confirmed-decisions.md#access-token-key-pair): issuer chung urn:library:user-service, aud ["library-api"], kid user-access-v1; cặp khóa cố định trong backend/.secrets/, phân phối public key qua file/cấu hình và thay khóa có kiểm soát. Cấu hình Service JWT Q03/Q11a vẫn mở; không áp các giá trị Q14 sang Service JWT.

[Schema JSON](json-schema.md) và [HTTP/lỗi](http-errors.md) chốt ngày 2026-10-25 duy trì envelope, required/null request/response của 16 API gốc, biến thể Google, mở rộng response, validation, PATCH, status/messageCode, data.errors và Retry-After. Ngày 2026-10-26 chốt [ba API phiên](../decisions/confirmed-decisions.md#session-response-contract), [danh mục mã phản hồi](../decisions/confirmed-decisions.md#response-code-contract) và [introspection](../decisions/confirmed-decisions.md#introspection-contract). Cả 20 API đã có schema request/response xác nhận: 19 API dùng envelope/mã thành công, introspection dùng JSON riêng với roles từ database và bộ lỗi/header đã chốt. Ngày 2026-10-31 chốt [Service JWT/quyền và actor Admin](../decisions/confirmed-decisions.md#internal-service-auth), [hành vi SMTP](../decisions/confirmed-decisions.md#otp-email-delivery), [quản trị trạng thái](../decisions/confirmed-decisions.md#admin-status-contract) và [lỗi tích hợp](../decisions/confirmed-decisions.md#integration-error-contract). Cấu hình JWT, lựa chọn/cấu hình môi trường SMTP và tình huống/mã ngoài danh mục vẫn thuộc [quyết định còn mở](../decisions/open-decisions.md). [Q13 đã chốt ngày 2026-10-25](../decisions/confirmed-decisions.md#password-otp-flow): UC05/UC09 gửi OTP cùng mật khẩu mới/xác nhận trong request hoàn tất; không có verify-code endpoint riêng trong 20 API. [OpenAPI/Swagger UI](openapi.md) công bố hợp đồng hiện hành của cả 34 operation.
