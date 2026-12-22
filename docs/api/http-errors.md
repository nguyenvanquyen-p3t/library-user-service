# HTTP status và phản hồi lỗi đã xác nhận

Chủ dự án chốt HTTP/lỗi ngày 2026-10-25, bổ sung API phiên, mã phản hồi và introspection ngày 2026-10-26; chốt lỗi tích hợp, SMTP và trạng thái ngày 2026-10-31. **Cả 20 API V1 đã triển khai cùng [OpenAPI/Swagger UI](openapi.md); xem tổng quan tại [docs/README.md](../README.md).** Quyết định duy trì tại [sổ quyết định](../decisions/confirmed-decisions.md#http-error-contract), [API phiên](../decisions/confirmed-decisions.md#session-response-contract), [danh mục mã phản hồi](../decisions/confirmed-decisions.md#response-code-contract), [introspection](../decisions/confirmed-decisions.md#introspection-contract) và [lỗi tích hợp bổ sung](../decisions/confirmed-decisions.md#integration-error-contract); schema chung tại [schema JSON](json-schema.md).

[Xóa mềm](internal-integration.md#soft-delete) có năm lỗi 409 tại PATCH trạng thái. PATCH hội viên và POST giữ cọc mới trả 409 `STATUS_CONFLICT` với tài khoản `DELETED`. [Mua VIP](user-membership-purchases.md) trả 400 khi tạo mới với mã khác `VIP` và 409 `MEMBERSHIP_PACKAGE_UNAVAILABLE` khi giá bằng 0.

**Thay đổi ngày 2026-12-20.** [Internal API Key](internal-integration.md#internal-key-access) thay phương án Service JWT. Lỗi user, phiên và actor vẫn áp dụng. Thiếu/sai khóa trả 401, khóa hợp lệ thiếu quyền trả 403 và phụ thuộc xác thực tạm không khả dụng trả 503. Giữ envelope chung trừ [introspection](#introspection-errors) và [IPN](user-wallet-topups.md#wallet-topup-ipn-responses).

<a id="internal-key-errors"></a>

## Xác thực trên 10 API nội bộ dùng envelope

**[Q09 P01 và P03](../decisions/confirmed-decisions.md#internal-key-errors) đã triển khai.** Áp dụng cho [các API nội bộ](internal-integration.md#internal-key-access) trừ [introspection](#introspection-errors). Xét [lỗi đầu tiên](internal-integration.md#internal-key-order) trên request đến đúng API.

| Tình huống | HTTP | `messageCode` | `WWW-Authenticate` |
| --- | --- | --- | --- |
| Thiếu header `X-Internal-Api-Key` | 401 | `AUTHENTICATION_REQUIRED` | `ApiKey realm="libhub-internal"` |
| Khóa sai, rỗng hoặc header lặp | 401 | `INTERNAL_API_KEY_INVALID` | `ApiKey realm="libhub-internal"` |
| Khóa hợp lệ, service thiếu quyền theo method/path | 403 | `ACCESS_DENIED` | Không gửi |
| Thiếu `X-Admin-Access-Token` trên một trong hai PATCH | 401 | `AUTHENTICATION_REQUIRED` | `Bearer` |
| JWT actor sai, hết hạn hoặc phiên mất hiệu lực | 401 | `ADMIN_ACTOR_INVALID` | `Bearer` |
| Actor không ACTIVE hoặc thiếu ADMIN | 403 | `ACCESS_DENIED` | Không gửi |
| Phụ thuộc xác thực tạm thời không khả dụng | 503 | `SERVICE_UNAVAILABLE` | Không gửi |

Các API nội bộ trả `Content-Type: application/json` và `Cache-Control: no-store`. Với 401 do User JWT hoặc JWT actor Admin, giữ `WWW-Authenticate: Bearer`. Khi thiếu cả hai header trên PATCH, trả challenge `ApiKey` vì kiểm tra khóa trước. Scheme `ApiKey` là quy ước nội bộ của LibHub. Request vẫn gửi khóa trong `X-Internal-Api-Key`.

Ví dụ phản hồi khi header khóa bị lặp

```json
{
  "success": false,
  "messageCode": "INTERNAL_API_KEY_INVALID",
  "message": "Khóa xác thực dịch vụ không hợp lệ",
  "data": null
}
```

## Thống kê cho Admin

[API 33 và 34](internal-statistics.md) trả HTTP 200 với `USER_STATISTICS_SUCCESS` hoặc `MEMBERSHIP_REVENUE_STATISTICS_SUCCESS`, kể cả khi kỳ trống. Lỗi query trả 400 `VALIDATION_ERROR` theo [bảng lỗi từng trường](internal-statistics.md#statistics-period). Sai phương thức ghi trả 405 kèm `Allow`. Lỗi phụ thuộc tạm thời trả 503, lỗi ngoài dự kiến trả 500. Tất cả phản hồi dùng `Cache-Control: no-store`.

<a id="admin-user-list-errors"></a>

## Danh sách tài khoản cho Admin

[GET /api/v1/internal/users](internal-user-management.md#internal-user-list) trả 200 `USER_LIST_SUCCESS` kể cả khi trang rỗng. Lỗi tham số trả 400 `VALIDATION_ERROR` với tên trường và mã con trong `data.errors`.

| Tham số | Trường hợp | Mã con |
| --- | --- | --- |
| `keyword` | Chứa ký tự NUL mà PostgreSQL không lưu được trong kiểu văn bản | `INVALID_FORMAT` |
| `membershipTier` | Có truyền nhưng khác `FREE` và `VIP`, kể cả chuỗi rỗng | `INVALID_VALUE` |
| `page`, `size` | Không chuyển được sang số nguyên int32 | `TYPE_MISMATCH` |
| `page`, `size` | Trang âm hoặc kích thước ngoài 1–100 | `OUT_OF_RANGE` |

Các method ghi trả 405 `METHOD_NOT_ALLOWED`. Lỗi kết nối tạm thời trả 503 `SERVICE_UNAVAILABLE`, lỗi ngoài dự kiến trả 500 `INTERNAL_ERROR`. Lỗi 401/403 do xác thực và quyền service theo [bảng lỗi chung](#internal-key-errors).

## Hợp đồng VIP đã triển khai

Hai API VIP chốt 201/200 MEMBERSHIP_PURCHASE_CREATE_SUCCESS, 200 MEMBERSHIP_PURCHASE_GET_SUCCESS, 404 MEMBERSHIP_PURCHASE_NOT_FOUND (thiếu/khác chủ), 404 MEMBERSHIP_PACKAGE_NOT_FOUND, 409 MEMBERSHIP_PACKAGE_UNAVAILABLE; khác nội dung với cùng key dùng IDEMPOTENCY_CONFLICT. POST yêu cầu READER, user/phiên giữ lỗi nền tảng; Admin lỗi/dữ liệu sai dùng 503 trước tạo đơn. IPN chung dùng JSON riêng RspCode/Message theo [hợp đồng VIP](user-membership-purchases.md#membership-payment-ipn).

<a id="status"></a>

## Nạp tiền demo đã triển khai ngày 2026-12-07

Ngày 2026-12-06 chốt 201 WALLET_TOP_UP_CREATE_SUCCESS khi tạo mới, 200 cùng mã khi gửi lại cùng user/key/amount, 200 WALLET_TOP_UP_GET_SUCCESS khi tra cứu. Không có ví dùng 403 ACCESS_DENIED; yêu cầu thiếu/khác chủ dùng 404 WALLET_TOP_UP_NOT_FOUND; key đã dùng với amount khác dùng 409 IDEMPOTENCY_CONFLICT. Validation, user/phiên và hạ tầng giữ bộ lỗi hiện có. Đã có enum/runtime và kiểm thử cho ba API nạp. [Chi tiết nạp](user-wallet-topups.md).

IPN VNPAY dùng JSON riêng RspCode/Message, không áp envelope hoặc bộ lỗi introspection. [P04 chốt ngày 2026-12-07](../decisions/confirmed-decisions.md#wallet-topup-adapter-decision) quy định GET IPN đã được ứng dụng xử lý trả HTTP 200: `00` xử lý kết quả hợp lệ sau commit, `02` trùng xác nhận thành công khớp ledger, `01` thiếu yêu cầu, `04` sai tiền, `97` thiếu/sai chữ ký, `99` dữ liệu/hạ tầng/bằng chứng hoặc xung đột chưa xử lý được. `00` không đồng nghĩa thanh toán thành công; không trả `02` chỉ vì yêu cầu đã kết thúc. [Bảng đầy đủ và retry](user-wallet-topups.md#wallet-topup-ipn-responses). Đã triển khai runtime và kiểm thử tự động; chưa thử giao dịch sandbox thật.

## Quy tắc HTTP status

| Status | Áp dụng |
| --- | --- |
| 200 | Đọc/cập nhật/thao tác thành công; gồm các nhánh Google trước hoàn tất đăng ký |
| 201 | Đăng ký Local hoặc hoàn tất đăng ký Google thành công |
| 400 | Request sai/không đạt validation; OTP không hợp lệ |
| 401 | Thiếu/sai thông tin xác thực, token hoặc phiên không hợp lệ |
| 403 | Không đủ quyền; tài khoản bị khóa trong luồng đã xác minh danh tính |
| 404 | Không tìm thấy tài nguyên được phép truy cập |
| 409 | Trùng dữ liệu hoặc trạng thái tài khoản không phù hợp thao tác |
| 429 | Vượt giới hạn gửi OTP |
| 500 | Lỗi server ngoài dự kiến |
| 503 | Tạm thời không xử lý được vì dịch vụ phụ thuộc/hạ tầng không khả dụng |

V1 dùng 400 cho lỗi định dạng và validation, không dùng 422. Sai HTTP method dùng 405; sai media type dùng 415, không gộp vào validation.

<a id="error-body"></a>

## Envelope lỗi và lỗi theo trường

**Hành vi hiện hành.** [Login và xác thực Bearer](../features/user-security.md) dùng envelope này. User Bearer đúng chữ ký nhưng user không tồn tại, bị khóa hoặc phiên mất hiệu lực trả 401 `SESSION_INACTIVE`. Login trả 403 `ACCOUNT_BANNED` sau khi password đúng. Lỗi filter dùng `data: null` và `Cache-Control: no-store`. Lỗi database tạm thời và lỗi mở transaction trả 503. [PATCH trạng thái](internal-integration.md#cap-nhat-trang-thai-implementation) xác minh actor Admin và dùng envelope chung. [Introspection](#introspection-errors) dùng JSON riêng.

Giữ đủ `success`, `messageCode`, `message`, `data`. Response lỗi có `success: false`; lỗi nghiệp vụ/xác thực không cần chỉ ra trường dùng `data: null`.

Ví dụ HTTP 401:

```json
{
  "success": false,
  "messageCode": "SESSION_INACTIVE",
  "message": "Phiên không còn hiệu lực. Vui lòng đăng nhập lại",
  "data": null
}
```

Lỗi validation HTTP 400 dùng `messageCode: VALIDATION_ERROR`, `data.errors` là mảng không rỗng. Mỗi phần tử luôn có `field`, `code`, `message` kiểu string không null; `field: "$"` chỉ lỗi của toàn bộ body. Trả các lỗi validation có thể xác định trong cùng lần kiểm tra; không yêu cầu thực hiện kiểm tra nghiệp vụ/xác thực tiếp khi chưa đủ điều kiện.

```json
{
  "success": false,
  "messageCode": "VALIDATION_ERROR",
  "message": "Dữ liệu không hợp lệ",
  "data": {
    "errors": [
      {
        "field": "confirmPassword",
        "code": "PASSWORD_MISMATCH",
        "message": "Mật khẩu xác nhận không khớp"
      }
    ]
  }
}
```

Không trả giá trị mật khẩu, OTP hoặc token đã nhập trong lỗi. Không trả SQL, stack trace, hash hoặc secret. [Bộ mã con validation](#validation-codes) đã chốt ngày 2026-10-26; không tự coi tên annotation/framework là mã công khai.

<a id="validation-codes"></a>

## Mã con validation đã chốt ngày 2026-10-26

HTTP 400, messageCode `VALIDATION_ERROR`; mã dưới đây nằm tại `data.errors[].code`, không thay messageCode cấp envelope. Áp dụng cho body/path/query khi có quy tắc validation tương ứng; `field` là tên trường, `$` chỉ lỗi toàn bộ body.

| code | Khi sử dụng |
| --- | --- |
| `REQUIRED` | Thiếu trường bắt buộc hoặc gửi null khi trường không cho phép |
| `TYPE_MISMATCH` | Sai kiểu dữ liệu |
| `NOT_BLANK` | Chuỗi rỗng hoặc toàn khoảng trắng khi quy tắc trường cấm |
| `INVALID_LENGTH` | Độ dài không đạt giới hạn |
| `INVALID_FORMAT` | Sai định dạng email, số điện thoại, OTP hoặc UUID |
| `INVALID_VALUE` | Giá trị không thuộc danh sách cho phép, ví dụ status khác ACTIVE/BANNED/DELETED |
| `OUT_OF_RANGE` | Giá trị số ngoài giới hạn, ví dụ page âm hoặc size lớn hơn 100 |
| `UNKNOWN_FIELD` | Request có trường không được phép |
| `EMPTY_PATCH` | PATCH hồ sơ gửi object rỗng `{}` |
| `PASSWORD_MISMATCH` | Xác nhận mật khẩu không khớp; giữ mã đã chốt trước đó |

Chỉ áp dụng mã tương ứng với quy tắc của trường; không dùng NOT_BLANK để tự cấm khoảng trắng trong mật khẩu, không trim mật khẩu/token. JSON hỏng hoặc thiếu toàn bộ body bắt buộc vẫn dùng `INVALID_REQUEST`, không đổi thành lỗi thiếu trường. Không tự thêm thứ tự ưu tiên hoặc mã khác khi nhiều quy tắc cùng lỗi.

Ví dụ query `page=-1` của danh sách phiên (message minh họa):

```json
{
  "success": false,
  "messageCode": "VALIDATION_ERROR",
  "message": "Dữ liệu không hợp lệ",
  "data": {
    "errors": [
      {
        "field": "page",
        "code": "OUT_OF_RANGE",
        "message": "page phải lớn hơn hoặc bằng 0"
      }
    ]
  }
}
```

<a id="codes"></a>

## Danh mục messageCode đã chốt

| Tình huống | HTTP | messageCode |
| --- | --- | --- |
| JSON không đọc được hoặc thiếu body bắt buộc | 400 | `INVALID_REQUEST` |
| Thiếu trường, sai kiểu, trường lạ hoặc không đạt validation | 400 | `VALIDATION_ERROR` |
| Không cung cấp thông tin xác thực cho API được bảo vệ | 401 | `AUTHENTICATION_REQUIRED` |
| `X-Internal-Api-Key` sai, rỗng hoặc lặp trên API dùng envelope | 401 | `INTERNAL_API_KEY_INVALID` |
| Token actor Admin đã cung cấp nhưng sai/hết hạn/phiên mất hiệu lực | 401 | `ADMIN_ACTOR_INVALID` |
| Không có tài khoản hoặc sai mật khẩu đăng nhập | 401 | `INVALID_CREDENTIALS` |
| Access token hết hạn/không hợp lệ | 401 | `ACCESS_TOKEN_INVALID` |
| Phiên hết hạn/đã thu hồi | 401 | `SESSION_INACTIVE` |
| Refresh token không hợp lệ, gồm token đã rotation | 401 | `REFRESH_TOKEN_INVALID` |
| Google ID Token không hợp lệ | 401 | `GOOGLE_TOKEN_INVALID` |
| registrationToken không hợp lệ/hết hạn | 401 | `REGISTRATION_TOKEN_INVALID` |
| Tài khoản bị khóa sau khi xác minh thông tin đăng nhập | 403 | `ACCOUNT_BANNED` |
| Người gọi/service không đủ quyền | 403 | `ACCESS_DENIED` |
| Username trùng | 409 | `USERNAME_ALREADY_EXISTS` |
| Email trùng | 409 | `EMAIL_ALREADY_EXISTS` |
| Chưa có mật khẩu nhưng gọi luồng yêu cầu đã có | 409 | `PASSWORD_NOT_CONFIGURED` |
| Đã có mật khẩu nhưng gọi thiết lập lần đầu | 409 | `PASSWORD_ALREADY_CONFIGURED` |
| Google identity đã được đăng ký khi hoàn tất đăng ký | 409 | `GOOGLE_IDENTITY_ALREADY_REGISTERED` |
| Mật khẩu hiện tại sai khi đổi mật khẩu | 400 | `CURRENT_PASSWORD_INCORRECT` |
| OTP sai/hết hạn/đã dùng/đã bị thay thế | 400 | `OTP_INVALID` |
| OTP đã đạt giới hạn nhập sai | 400 | `OTP_ATTEMPTS_EXCEEDED` |
| Vượt giới hạn gửi OTP | 429 | `OTP_RATE_LIMITED` |
| Không tìm thấy user qua API nội bộ | 404 | `USER_NOT_FOUND` |
| Phiên đích không tồn tại hoặc thuộc người khác | 404 | `SESSION_NOT_FOUND` |
| UC11 chọn phiên hiện tại | 400 | `CURRENT_SESSION_REVOKE_NOT_ALLOWED` |
| HTTP method không được hỗ trợ | 405 | `METHOD_NOT_ALLOWED` |
| Kiểu nội dung request không được hỗ trợ | 415 | `UNSUPPORTED_MEDIA_TYPE` |
| Phụ thuộc tạm thời không khả dụng | 503 | `SERVICE_UNAVAILABLE` |
| Lỗi ngoài dự kiến | 500 | `INTERNAL_ERROR` |

Mã dùng `UPPER_SNAKE_CASE`. Client dựa vào HTTP status và messageCode. Thiếu token actor trả 401 `AUTHENTICATION_REQUIRED`, token actor sai trả 401 `ADMIN_ACTOR_INVALID`. Actor không ACTIVE, thiếu ADMIN hoặc yêu cầu khóa ADMIN trả 403 `ACCESS_DENIED`. Mã `SERVICE_TOKEN_INVALID` thuộc thiết kế cũ. Xem [lỗi API Key đã chốt](#internal-key-errors).

<a id="success-codes"></a>

## Mã thành công của 16 API gốc đã chốt ngày 2026-10-26

Dùng tên trong đề xuất đã được chủ dự án chốt; ba nhánh Google thuộc cùng một operation. Riêng thiết lập mật khẩu dùng PASSWORD_SET_SUCCESS theo đề xuất, thay SET_PASSWORD_SUCCESS trong ví dụ cũ; danh mục nguồn giữ tên lịch sử. Tất cả response thành công dùng success true, data theo schema đã chốt; nội dung message là minh họa.

| Operation | HTTP | messageCode |
| --- | --- | --- |
| `POST /api/v1/auth/register/request-code` | 200 | `REGISTER_CODE_SENT` |
| `POST /api/v1/auth/register` | 201 | `REGISTER_SUCCESS` |
| `POST /api/v1/auth/login` | 200 | `LOGIN_SUCCESS` |
| `POST /api/v1/auth/refresh` | 200 | `TOKEN_REFRESH_SUCCESS` |
| `POST /api/v1/auth/logout` | 200 | `LOGOUT_SUCCESS` |
| `POST /api/v1/auth/forgot-password/request-code` | 200 | `PASSWORD_RESET_CODE_SENT` |
| `POST /api/v1/auth/reset-password` | 200 | `PASSWORD_RESET_SUCCESS` |
| `GET /api/v1/users/me` | 200 | `PROFILE_GET_SUCCESS` |
| `PATCH /api/v1/users/me` | 200 | `PROFILE_UPDATE_SUCCESS` |
| `PUT /api/v1/users/me/password` | 200 | `PASSWORD_CHANGE_SUCCESS` |
| `POST /api/v1/auth/google`, identity đã có | 200 | `GOOGLE_LOGIN_SUCCESS` |
| `POST /api/v1/auth/google`, vừa tự liên kết Local | 200 | `GOOGLE_ACCOUNT_LINKED` |
| `POST /api/v1/auth/google`, cần hoàn tất đăng ký | 200 | `GOOGLE_REGISTRATION_REQUIRED` |
| `POST /api/v1/auth/google/register` | 201 | `GOOGLE_REGISTER_SUCCESS` |
| `POST /api/v1/users/me/password/request-code` | 200 | `SET_PASSWORD_CODE_SENT` |
| `POST /api/v1/users/me/password/set` | 200 | `PASSWORD_SET_SUCCESS` |
| `GET /api/v1/internal/users/{id}` | 200 | `USER_GET_SUCCESS` |
| `PATCH /api/v1/internal/users/{id}/status` | 200 | `USER_STATUS_UPDATE_SUCCESS` |

Giữ ngoại lệ nghiệp vụ: LOGOUT_SUCCESS là kết quả chung kể cả không tìm thấy token; PASSWORD_RESET_CODE_SENT giữ HTTP 200/thông báo chung khi email không tồn tại hoặc bước gửi SMTP lỗi/timeout theo [Q06 chốt ngày 2026-10-31](../decisions/confirmed-decisions.md#otp-email-delivery). Tên mã không bảo đảm thư đã vào Inbox. Gửi lại cùng trạng thái trả USER_STATUS_UPDATE_SUCCESS theo [Q10](../decisions/confirmed-decisions.md#admin-status-contract); khóa đối tượng ADMIN bị cấm.

<a id="session-success-codes"></a>

**PATCH hội viên Admin chốt ngày 2026-12-05:** HTTP 200 `USER_MEMBERSHIP_UPDATE_SUCCESS`, message `Cập nhật hạng hội viên thành công`. User thiếu dùng 404 USER_NOT_FOUND, đích thiếu READER dùng 403 ACCESS_DENIED; validation reason/hạn có data.errors theo [hợp đồng hội viên](internal-membership.md#internal-admin-membership-patch). Lỗi actor/hạ tầng dùng bộ hiện có.

## Mã thành công API phiên đã chốt ngày 2026-10-26

| Operation | HTTP | messageCode | data |
| --- | --- | --- | --- |
| GET danh sách phiên UC10 | 200 | `SESSION_LIST_SUCCESS` | SessionPage |
| DELETE một phiên khác UC11 | 200 | `SESSION_REVOKE_SUCCESS` | null |
| POST thu hồi các phiên khác UC12 | 200 | `OTHER_SESSIONS_REVOKED` | RevokeOthersResult với revokedCount |

Áp dụng [schema và hành vi API phiên](sessions.md#session-list). Nội dung message là minh họa, client không so sánh chuỗi message. Cùng [mã thành công của 16 API gốc](#success-codes), đây là danh mục thành công đã chốt cho 19 API dùng envelope; introspection không dùng messageCode.

<a id="operations"></a>

## Ánh xạ vào 20 operation

**UC03 đã chốt và triển khai ngày 2026-11-11:** ưu tiên token → user → phiên. Token không tồn tại/hết hạn/đã thu hồi trả 401 REFRESH_TOKEN_INVALID kể cả khi user BANNED hoặc phiên kết thúc. Token còn hợp lệ mới xét BANNED (403 ACCOUNT_BANNED), user không còn/phiên thiếu, sai owner, hết hạn/thu hồi (401 SESSION_INACTIVE). UC04 không yêu cầu user ACTIVE; token cũ còn xác định được phiên vẫn logout. Mọi response UC03–UC04 có Cache-Control no-store.

Bảng liệt kê lỗi nghiệp vụ/token đặc thù đã ánh xạ; mã thành công tra hai bảng ở trên. Request JSON/path/query áp dụng 400 INVALID_REQUEST/VALIDATION_ERROR khi tương ứng. API dùng envelope được bảo vệ có 401 AUTHENTICATION_REQUIRED khi thiếu xác thực, ACCESS_TOKEN_INVALID/SESSION_INACTIVE khi đúng nguyên nhân; lỗi API nội bộ theo bảng trên. User access token không thay API Key. 405/415 dùng METHOD_NOT_ALLOWED/UNSUPPORTED_MEDIA_TYPE. Tất cả operation có 500/503 khi đúng nhóm lỗi, ngoại trừ bước gửi SMTP của xin mã quên mật khẩu giữ 200; lỗi database/phụ thuộc ngoài SMTP vẫn áp dụng 500/503. Introspection giữ body riêng. Không coi mọi lỗi hạ tầng là 503 nếu nguyên nhân là lỗi server ngoài dự kiến.

| # | Operation | Thành công | Lỗi đặc thù đã chốt |
| --- | --- | --- | --- |
| 1 | `POST /api/v1/auth/register/request-code` | 200 | 409 `USERNAME_ALREADY_EXISTS`/`EMAIL_ALREADY_EXISTS`; 429 `OTP_RATE_LIMITED`; SMTP lỗi/timeout sau commit dùng 503 `SERVICE_UNAVAILABLE` |
| 2 | `POST /api/v1/auth/register` | 201 | 400 `OTP_INVALID`/`OTP_ATTEMPTS_EXCEEDED`; 409 `USERNAME_ALREADY_EXISTS`/`EMAIL_ALREADY_EXISTS` |
| 3 | `POST /api/v1/auth/login` | 200 | 401 `INVALID_CREDENTIALS`; 403 `ACCOUNT_BANNED`; 409 `PASSWORD_NOT_CONFIGURED` |
| 4 | `POST /api/v1/auth/refresh` | 200 | 401 `REFRESH_TOKEN_INVALID`/`SESSION_INACTIVE`; 403 `ACCOUNT_BANNED` khi đã xác định đúng tài khoản theo token |
| 5 | `POST /api/v1/auth/logout` | 200 | Không biến token không tìm thấy/phiên kết thúc thành 401; lỗi database/transaction vẫn trả lỗi |
| 6 | `POST /api/v1/auth/forgot-password/request-code` | 200 | 409 `PASSWORD_NOT_CONFIGURED`, 429 `OTP_RATE_LIMITED`, 503 nếu thiếu cấu hình SMTP/HMAC trước khi cấp. Email không tồn tại hoặc SMTP lỗi/timeout sau commit vẫn trả 200/thông báo chung. |
| 7 | `POST /api/v1/auth/reset-password` | 200 | 400 `OTP_INVALID`/`OTP_ATTEMPTS_EXCEEDED`; 409 `PASSWORD_NOT_CONFIGURED`; không mở khóa BANNED |
| 8 | `GET /api/v1/users/me` | 200 | Kiểm tra access token/phiên hợp lệ theo quy tắc chung |
| 9 | `PATCH /api/v1/users/me` | 200 | 400 `VALIDATION_ERROR`; gửi lại giá trị hiện có vẫn thành công |
| 10 | `PUT /api/v1/users/me/password` | 200 | 400 `CURRENT_PASSWORD_INCORRECT`; 409 `PASSWORD_NOT_CONFIGURED` |
| 11 | `POST /api/v1/auth/google` | 200 | 401 `GOOGLE_TOKEN_INVALID` gồm email trùng nhưng không đủ điều kiện liên kết; 403 `ACCOUNT_BANNED`; 503 `SERVICE_UNAVAILABLE` khi thiếu cấu hình hoặc JWKS không khả dụng |
| 12 | `POST /api/v1/auth/google/register` | 201 | 401 `REGISTRATION_TOKEN_INVALID`; 409 `USERNAME_ALREADY_EXISTS`/`GOOGLE_IDENTITY_ALREADY_REGISTERED`/`EMAIL_ALREADY_EXISTS` |
| 13 | `POST /api/v1/users/me/password/request-code` | 200 | 409 `PASSWORD_ALREADY_CONFIGURED`; 429 `OTP_RATE_LIMITED`; SMTP lỗi/timeout sau commit dùng 503 `SERVICE_UNAVAILABLE` |
| 14 | `POST /api/v1/users/me/password/set` | 200 | 400 `OTP_INVALID`/`OTP_ATTEMPTS_EXCEEDED`; 409 `PASSWORD_ALREADY_CONFIGURED` |
| 15 | `GET /api/v1/internal/users/{id}` | 200 | 401 `AUTHENTICATION_REQUIRED`/`INTERNAL_API_KEY_INVALID`; 403 `ACCESS_DENIED`; 404 `USER_NOT_FOUND`; user BANNED vẫn được trả khi đủ quyền |
| 16 | `PATCH /api/v1/internal/users/{id}/status` | 200 | 401 `AUTHENTICATION_REQUIRED`/`INTERNAL_API_KEY_INVALID`/`ADMIN_ACTOR_INVALID`; 403 `ACCESS_DENIED` gồm actor thiếu quyền hoặc khóa/xóa ADMIN; 404 `USER_NOT_FOUND`; 409 [xung đột trạng thái hoặc điều kiện xóa](internal-integration.md#soft-delete); cùng trạng thái vẫn 200 |
| 17 | `GET /api/v1/users/me/sessions` | 200 `SESSION_LIST_SUCCESS` | Query sai kiểu/giới hạn dùng 400; trang vượt kết quả vẫn 200/items rỗng |
| 18 | `DELETE /api/v1/users/me/sessions/{sessionId}` | 200 `SESSION_REVOKE_SUCCESS` | 400 `CURRENT_SESSION_REVOKE_NOT_ALLOWED`; 404 `SESSION_NOT_FOUND`; phiên đích của mình đã thu hồi/hết hạn vẫn thành công nếu phiên gọi hợp lệ |
| 19 | `POST /api/v1/users/me/sessions/revoke-others` | 200 `OTHER_SESSIONS_REVOKED` | Giữ phiên hiện tại; không có phiên cần thu hồi trả revokedCount 0; transaction lỗi không trả số đếm một phần |
| 20 | `POST /api/v1/internal/oauth2/introspect` | 200 active true/false | 400/405/415/500/503 và 401/403 cho API Key. [JSON riêng](#introspection-errors) |

Áp dụng [thứ tự kiểm tra P04](internal-integration.md#internal-key-order) cho API nội bộ và [Q10](../decisions/confirmed-decisions.md#admin-status-contract) cho retry, đối soát timeout. Các tình huống ngoài danh mục vẫn thuộc Q09.

<a id="exceptions"></a>

## Ngoại lệ và xử lý ở client

- Xin mã quên mật khẩu: email không tồn tại hoặc bước gửi SMTP lỗi/timeout trả 200/thông báo chung; không trả USER_NOT_FOUND/EMAIL_NOT_FOUND. Lỗi database vẫn trả lỗi phù hợp.
- Xin OTP REGISTER/SET_PASSWORD: SMTP lỗi/timeout sau commit trả 503 SERVICE_UNAVAILABLE; mã đã cấp vẫn tính giới hạn gửi, không phục hồi mã cũ hoặc tự cấp mã retry.
- Cập nhật trạng thái: timeout cần đọc lại để đối soát, không tự gửi lại lệnh cũ; gửi lại là lệnh mới. Cấm khóa đối tượng ADMIN, kể cả tự khóa, dùng 403 ACCESS_DENIED.
- Hoàn tất đăng ký Google: email trong registrationToken đã được tài khoản khác sử dụng trước khi hoàn tất trả 409 EMAIL_ALREADY_EXISTS, rollback đăng ký; hướng người dùng quay lại đăng nhập Google theo luồng đã xác nhận. Không tự tạo/liên kết hoặc cấp token tại request hoàn tất bị từ chối.
- Logout: token không tìm thấy/phiên đã kết thúc trả 200/kết quả chung, không khẳng định vừa thu hồi được phiên phía server. Database/transaction lỗi không báo thành công.
- UC11: phiên đích của mình đã thu hồi hoặc hết hạn trả 200 nếu phiên gọi hợp lệ; không ghi đè thời gian/lý do thu hồi cũ, không cập nhật lại phiên hết hạn.
- PATCH hồ sơ: gửi lại giá trị đang có trả 200, không phải xung đột; giữ trigger UpdatedAt hiện hành.
- 429 kèm `Retry-After` tính bằng giây, theo thời điểm thực sự được xin mã tiếp trong chính sách đã chốt. Giới hạn nhập sai OTP trả 400 `OTP_ATTEMPTS_EXCEEDED`, không dùng 429 thay cho yêu cầu xin mã mới.
- UC01 ghi nhận lần nhập sai thứ 5 trước khi trả `400 OTP_ATTEMPTS_EXCEEDED`. Trong thời gian hiệu lực, mọi lần thử tiếp theo với mã đã đạt giới hạn nhận cùng mã lỗi.
- 503 không tự khiến client xóa token hoặc kết luận phiên bị thu hồi; không tự retry vô hạn.

<a id="introspection-errors"></a>

## Introspection tách khỏi envelope chung

Introspection nhận form, trả JSON riêng. User kiểm tra danh tính và quyền của service trước khi xử lý form. Token người dùng không hợp lệ hoặc phiên mất hiệu lực trả HTTP 200 với `{"active": false}`.

| Tình huống | HTTP | JSON body | Header bổ sung |
| --- | --- | --- | --- |
| Thiếu khóa, khóa sai, rỗng hoặc header lặp | 401 | `{"error":"invalid_client"}` | `WWW-Authenticate: ApiKey realm="libhub-internal"` |
| Khóa hợp lệ nhưng thiếu quyền introspection | 403 | `{"error":"insufficient_scope"}` | Không gửi `WWW-Authenticate` |
| Form thiếu/sai tham số | 400 | `{"error":"invalid_request"}` | Không thêm header riêng theo hợp đồng này |
| Sai HTTP method | 405 | `{"error":"invalid_request"}` | `Allow: POST` |
| Sai media type | 415 | `{"error":"invalid_request"}` | Không thêm header riêng theo hợp đồng này |
| Database/phụ thuộc tạm không khả dụng | 503 | `{"error":"temporarily_unavailable"}` | Không thêm header riêng theo hợp đồng này |
| Lỗi server ngoài dự kiến | 500 | `{"error":"server_error"}` | Không thêm header riêng theo hợp đồng này |

Mọi response introspection có `Content-Type: application/json`, `Cache-Control: no-store`. Không dùng envelope, không trả thông tin xác thực hoặc lỗi nội bộ.

[Q09 P02–P03](../decisions/confirmed-decisions.md#internal-key-errors) thay quy tắc 401 thiếu quyền của thiết kế cũ. Các mã `invalid_client` và `insufficient_scope` cho API Key là quy ước riêng của LibHub. Không trả `active: false` khi xác thực service thất bại hoặc hạ tầng gặp lỗi. Xem [cách Gateway trả kết quả cho frontend](sessions.md#introspection-caller-errors).

Tham chiếu ngữ nghĩa HTTP: [RFC 9110](https://www.rfc-editor.org/rfc/rfc9110.html), [429 và Retry-After](https://www.rfc-editor.org/rfc/rfc6585.html#section-4), [RFC 7662](https://www.rfc-editor.org/rfc/rfc7662.html). Các lựa chọn cụ thể cho dự án là quyết định của chủ dự án, không phải toàn bộ đều do RFC quy định.
