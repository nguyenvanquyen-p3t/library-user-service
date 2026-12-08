# Bản đồ API Library User Service

Thiết kế đích giữ **31 API**. Runtime hiện có **29 operation đã triển khai**, trong đó IPN vẫn ở đường dẫn `/api/v1/payments/vnpay/top-ups/ipn`. Theo [điều chỉnh ngày 2026-12-08](../decisions/confirmed-decisions.md#vnpay-single-ipn-decision), IPN chung `/api/v1/payments/vnpay/ipn` sẽ thay endpoint cũ, không giữ alias và không tính thêm API. Bảng thiết kế đích gồm 28 operation giữ nguyên đường dẫn đã triển khai, hai API VIP mới và một operation đổi đường dẫn IPN chưa triển khai. [Phạm vi Wallet](#user-wallet-design)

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
| 15 | [GET /api/v1/internal/users/{id}](current-contract.md#internal-user-get) | Borrow, E-Reading và Admin, gồm hạng hội viên và hạn VIP | Giai đoạn chức năng tin tưởng service; Service JWT/users:read bổ sung sau |
| 16 | [PATCH /api/v1/internal/users/{id}/status](current-contract.md#internal-user-status) | Admin Service | Giai đoạn chức năng tin tưởng service; vẫn yêu cầu X-Admin-Access-Token và actor ADMIN hợp lệ; Service JWT/users:status:write bổ sung sau |
| 17 | [GET /api/v1/users/me/sessions](sessions.md#session-list) | UC10 | Phiên hợp lệ, chỉ dữ liệu của mình |
| 18 | [DELETE /api/v1/users/me/sessions/{sessionId}](sessions.md#session-revoke) | UC11 | Phiên hợp lệ; phiên đích của mình và khác sid |
| 19 | [POST /api/v1/users/me/sessions/revoke-others](sessions.md#session-revoke-others) | UC12 | Phiên hợp lệ; giữ sid từ token đã xác minh |
| 20 | [POST /api/v1/internal/oauth2/introspect](sessions.md#introspect) | Gateway | Giai đoạn chức năng tin tưởng service; user token vẫn trong form body; Service JWT/tokens:introspect bổ sung sau |

<a id="user-wallet-design"></a>

## Phạm vi Wallet

Phạm vi gồm hai phần mở rộng V1 đã triển khai và 11 API bổ sung so với V1, bao gồm một operation IPN. IPN chung thay đường dẫn IPN nạp tiền theo điều chỉnh ngày 2026-12-08, không thêm operation thứ hai. [P01–P05 VIP](../decisions/confirmed-decisions.md#membership-purchase-contract-decision) đã chốt; V11 đã có SQL và kiểm thử migration, chưa áp dụng DB dự án; API VIP chưa triển khai. Hợp đồng lấy gói thuộc Admin, không tính thêm operation của User Service. [Quyết định nạp tiền demo](../decisions/confirmed-decisions.md#wallet-topup-sandbox-decision). [OpenAPI thiết kế](user-wallet-design.yaml) · [Quyết định còn mở](../decisions/open-decisions.md#user-wallet-pending)

### API Wallet giữ nguyên đường dẫn `IMPLEMENTED`

| Method và đường dẫn | Luồng |
| --- | --- |
| [GET /api/v1/users/me/wallet/transactions](user-wallet-reads.md#wallet-transactions-get) | Xem lịch sử ví |
| [POST /api/v1/internal/wallet/hold](user-wallet-deposits.md#deposit-hold) | Giữ cọc cho Borrow |
| [POST /api/v1/internal/wallet/release](user-wallet-deposits.md#deposit-release) | Hoàn cọc cho Borrow |
| [POST /api/v1/internal/wallet/deduct](user-wallet-deposits.md#deposit-deduct) | Khấu trừ cọc cho Borrow |
| [GET /api/v1/internal/users/{id}/wallet](internal-membership.md#internal-admin-wallet-get) | Admin xem số dư ví |
| [PATCH /api/v1/internal/users/{id}/membership](internal-membership.md#internal-admin-membership-patch) | Admin nâng/hạ hạng hội viên |
| [POST /api/v1/users/me/wallet/top-ups](user-wallet-topups.md#wallet-topup-create) | Tạo yêu cầu nạp |
| [GET /api/v1/users/me/wallet/top-ups/{topUpId}](user-wallet-topups.md#wallet-topup-get) | Tra cứu yêu cầu nạp |

### Hai API VIP mới và một operation đổi đường dẫn `DESIGN_ONLY`

| Method và đường dẫn | Luồng |
| --- | --- |
| [POST /api/v1/users/me/membership/purchases](user-membership-purchases.md#membership-purchase-create) | Tạo đơn mua/gia hạn VIP |
| [GET /api/v1/users/me/membership/purchases/{purchaseId}](user-membership-purchases.md#membership-purchase-get) | Tra cứu đơn VIP |
| [GET /api/v1/payments/vnpay/ipn](user-membership-purchases.md#membership-payment-ipn) | Thay endpoint IPN nạp ví hiện tại, phân luồng WT/MP sau xác minh chữ ký; không giữ alias cũ |

Runtime/OpenAPI runtime hiện vẫn có GET `/api/v1/payments/vnpay/top-ups/ipn` đã triển khai, chỉ xử lý WT. Đường dẫn này được thay bằng dòng IPN chung ở bảng đích phía trên; không cộng cả hai đường dẫn thành hai API. Việc sửa code/security/cấu hình merchant và bỏ endpoint cũ chưa thực hiện trong lượt docs.

### 2 API V1 được mở rộng

| Method và đường dẫn | Phần mở rộng | Trạng thái |
| --- | --- | --- |
| [GET /api/v1/users/me](user-wallet-reads.md#wallet-profile-get) | Trả hạng hội viên, hạn VIP và số dư ví | `IMPLEMENTED` |
| [GET /api/v1/internal/users/{id}](internal-membership.md#internal-membership-get) | Trả hạng hội viên và hạn VIP cho Borrow, E-Reading và Admin | `IMPLEMENTED` |

## Đọc hợp đồng đúng phiên bản

Theo [quyết định ngày 2026-11-10](../decisions/confirmed-decisions.md#deferred-service-auth), giai đoạn code chức năng mặc định tin tưởng service; chỉ bổ sung xác thực/quyền service sau khi hoàn tất tất cả chức năng. Các yêu cầu Service JWT trong thiết kế/OpenAPI là hợp đồng đích cho bước sau, không chặn triển khai ba operation nội bộ. Xác thực user/phiên/actor vẫn áp dụng.

[15 API hiện hành](current-contract.md) là nơi tra cứu request/response của các API gốc theo quyết định mới nhất; [API phiên](sessions.md) duy trì 4 API mới. [Danh mục nguồn](source-catalog.md) giữ nguyên dữ liệu Excel lịch sử, không dùng làm bản hợp đồng cuối cùng. [Tích hợp nội bộ](internal-integration.md) mô tả trách nhiệm/quyền/retry; [use case](../design/use-cases.md) mô tả tương tác; [yêu cầu](../design/requirements.md) duy trì transaction.

Bản hiện hành dùng TTL và tác động lên session đã chốt thay ví dụ nguồn cũ. Mỗi operation ghi rõ điều kiện xác thực, quy tắc được xác nhận và phần còn chờ quyết định. Refresh/logout không đòi access token còn hạn; UC11 không cho chọn phiên hiện tại. Introspection dùng form URL encoded và JSON RFC 7662, không bọc envelope.

[User access token Q14 đã chốt ngày 2026-10-31](../decisions/confirmed-decisions.md#access-token-key-pair): issuer chung urn:library:user-service, aud ["library-api"], kid user-access-v1; cặp khóa cố định trong backend/.secrets/, phân phối public key qua file/cấu hình và thay khóa có kiểm soát. Cấu hình Service JWT Q03/Q11a vẫn mở; không áp các giá trị Q14 sang Service JWT.

[Schema JSON](json-schema.md) và [HTTP/lỗi](http-errors.md) chốt ngày 2026-10-25 duy trì envelope, required/null request/response của 15 API gốc, biến thể Google, mở rộng response, validation, PATCH, status/messageCode, data.errors và Retry-After. Ngày 2026-10-26 chốt [ba API phiên](../decisions/confirmed-decisions.md#session-response-contract), [danh mục mã phản hồi](../decisions/confirmed-decisions.md#response-code-contract) và [introspection](../decisions/confirmed-decisions.md#introspection-contract). Cả 20 API đã có schema request/response xác nhận: 19 API dùng envelope/mã thành công, introspection dùng JSON riêng với roles từ database và bộ lỗi/header đã chốt. Ngày 2026-10-31 chốt [Service JWT/quyền và actor Admin](../decisions/confirmed-decisions.md#internal-service-auth), [hành vi SMTP](../decisions/confirmed-decisions.md#otp-email-delivery), [quản trị trạng thái](../decisions/confirmed-decisions.md#admin-status-contract) và [lỗi tích hợp](../decisions/confirmed-decisions.md#integration-error-contract). Cấu hình JWT, lựa chọn/cấu hình môi trường SMTP và tình huống/mã ngoài danh mục vẫn thuộc [quyết định còn mở](../decisions/open-decisions.md). [Q13 đã chốt ngày 2026-10-25](../decisions/confirmed-decisions.md#password-otp-flow): UC05/UC09 gửi OTP cùng mật khẩu mới/xác nhận trong request hoàn tất; không có verify-code endpoint riêng trong 20 API. Đã có [OpenAPI/Swagger UI](openapi.md) cho hợp đồng; login/refresh/logout UC02–UC04, hồ sơ UC06, đổi mật khẩu UC07 và quản lý phiên UC10–UC12 và introspection cùng GET user nội bộ và PATCH trạng thái đã triển khai. Hai API UC01 được bổ sung ngày 2026-11-20.
