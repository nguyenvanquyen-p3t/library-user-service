# Tích hợp nội bộ

**Hiện tại.** User Service đã triển khai 11 operation nội bộ. Mỗi operation yêu cầu khóa hợp lệ và quyền theo method/path. Hai PATCH vẫn xác minh actor Admin và introspection vẫn kiểm tra JWT người dùng trong form. Audit sau commit ghi service đã xác thực. Xem [hiện trạng](../README.md) và [thứ tự cập nhật trạng thái](../decisions/confirmed-decisions.md#admin-status-contract).

<a id="internal-key-access"></a>

## Xác thực và phân quyền service

**Đã triển khai phía User Service ngày 2026-12-21.** Theo [Q03/Q11a](../decisions/confirmed-decisions.md#internal-api-key), bên cung cấp API cấp một khóa riêng cho từng bên gọi. Tên biến cấu hình đọc từ bên gọi đến bên nhận request. Ví dụ, User cấp `BORROW_TO_USER_KEY` cho Borrow để Borrow gọi User.

Bên gọi gửi `X-Internal-Api-Key` qua TLS 1.2 trở lên. Bên nhận so sánh khóa an toàn, xác định service, kiểm tra quyền theo method và path. Mặc định từ chối các cặp method/path ngoài danh sách. Quyền do bên nhận quản lý. Không nhận tên service, quyền hay danh tính người dùng do client tự khai.

Theo [D01–D05](../decisions/confirmed-decisions.md#internal-api-key-runtime), gửi đúng một header `X-Internal-Api-Key` chứa 64 ký tự Hex (`0–9`, `a–f`, `A–F`). Không thêm `0x`, dấu phân cách hoặc khoảng trắng. User giải mã thành 32 byte và đối chiếu với cả bốn khóa chiều vào. Đường dẫn nội bộ ngoài bảng trả 401 khi thiếu/sai khóa hoặc 403 khi khóa hợp lệ. Path đã đăng ký nhưng method không hỗ trợ trả 405 với `Allow`, kể cả HEAD và OPTIONS. ID sai kiểu trên đúng mẫu path vẫn được kiểm tra sau xác thực. [Cấu hình và bàn giao](../guides/local-development.md#internal-key-setup)

<a id="internal-key-order"></a>

### Thứ tự kiểm tra và ưu tiên lỗi

Theo [Q09 P04](../decisions/confirmed-decisions.md#internal-key-errors), với request đến đúng API nội bộ, dừng ở bước đầu tiên không đạt.

1. Xác minh `X-Internal-Api-Key`. Thiếu, sai, rỗng hoặc lặp header trả 401.
2. Kiểm tra service được gọi đúng method và path. Thiếu quyền trả 403, kể cả khi request mang JWT ADMIN hợp lệ.
3. Với hai PATCH, kiểm tra `X-Admin-Access-Token`, phiên và quyền ADMIN. Giữ kiểm tra lại actor sau khi khóa bản ghi.
4. Kiểm tra dữ liệu đầu vào. Riêng introspection chỉ đọc và kiểm tra form sau khi xác thực và phân quyền service.
5. Xử lý nghiệp vụ. Với introspection, bước này xác minh token người dùng, phiên và roles.

Ví dụ, khóa sai kèm body sai trả 401. Borrow gọi PATCH trạng thái với khóa Borrow hợp lệ trả 403. Admin có khóa đúng quyền nhưng thiếu JWT actor nhận 401 với `WWW-Authenticate: Bearer`. Khi đã qua các bước xác thực và phân quyền, lỗi validation trả 400. [Bảng mã và header](http-errors.md#internal-key-errors)

| Biến cấu hình | Chiều gọi | Phạm vi tới User Service |
| --- | --- | --- |
| `GATEWAY_TO_USER_KEY` | Gateway → User | Introspection |
| `BORROW_TO_USER_KEY` | Borrow → User | Introspection, tra cứu user và ví, giữ/hoàn/khấu trừ cọc |
| `BOOK_TO_USER_KEY` | Book → User | Introspection và [tra cứu user để xét quyền đọc](../decisions/confirmed-decisions.md#book-service-reading) |
| `ADMIN_TO_USER_KEY` | Admin → User | Introspection, tra cứu user và ví, quản trị và thống kê |

### Danh sách 11 API nội bộ

| Method và path | Service được gọi | Điều kiện bổ sung |
| --- | --- | --- |
| `POST /api/v1/internal/oauth2/introspect` | Gateway, Borrow, Book, Admin | [Form chứa token người dùng](sessions.md#introspect) sau bước xác thực service |
| `GET /api/v1/internal/users/{id}` | Borrow, Book, Admin | [Thông tin tài khoản và hạng hiệu lực](#tra-cứu-user) |
| `GET /api/v1/internal/users/{id}/wallet` | Borrow, Admin | [Hai số dư ví](internal-membership.md#internal-admin-wallet-get) |
| `POST /api/v1/internal/wallet/hold` | Borrow | [Giữ cọc](user-wallet-deposits.md#deposit-hold) |
| `POST /api/v1/internal/wallet/release` | Borrow | [Hoàn cọc](user-wallet-deposits.md#deposit-release) |
| `POST /api/v1/internal/wallet/deduct` | Borrow | [Khấu trừ cọc](user-wallet-deposits.md#deposit-deduct) |
| `GET /api/v1/internal/users` | Admin | [Danh sách tài khoản](#admin-read-access) |
| `GET /api/v1/internal/stats/users` | Admin | [Thống kê người dùng](#admin-read-access) |
| `GET /api/v1/internal/stats/membership-revenue` | Admin | [Doanh thu VIP](#admin-read-access) |
| `PATCH /api/v1/internal/users/{id}/status` | Admin | [JWT actor Admin](#cập-nhật-trạng-thái) |
| `PATCH /api/v1/internal/users/{id}/membership` | Admin | [JWT actor Admin](internal-membership.md#internal-admin-membership-patch) |

Hai PATCH yêu cầu đồng thời hai header dưới đây. JWT actor gửi nguyên giá trị, không có tiền tố Bearer. Admin Service lấy JWT người quản trị đã xác minh để lập request nội bộ. User kiểm tra tài khoản ACTIVE, phiên còn hiệu lực, role ADMIN hiện tại và các điều kiện riêng của thao tác.

```http
X-Internal-Api-Key: <khoa_admin_goi_user>
X-Admin-Access-Token: <jwt_nguoi_quan_tri>
```

### User gọi Admin và các chiều gọi khác

Khi tạo đơn VIP, User gọi [GET /api/v1/admin/packages/VIP](user-membership-purchases.md#membership-purchase-create) với `USER_TO_ADMIN_KEY` do Admin cấp. Đây là API của Admin. Client chỉ gửi khóa chiều đi qua HTTPS, không theo redirect. Admin trả 401/403 hoặc TLS lỗi thì User trả 503, chưa tạo đơn. Không chuyển khóa Admin gọi User sang chiều ngược lại.

Ngoài phạm vi User Service, phương án LibHub đề xuất `BORROW_TO_BOOK_KEY` cho sách và tồn kho, `BORROW_TO_ADMIN_KEY` cho quy định mượn/phạt, `ADMIN_TO_BORROW_KEY` cho thống kê và tiền phạt, `ADMIN_TO_BOOK_KEY` cho thống kê nếu có. Mỗi bên cung cấp chỉ cấp khóa cho chiều gọi thực tế theo hợp đồng của mình. [Quản lý khóa](../guides/local-development.md#internal-key-setup)

<a id="admin-read-access"></a>

## Ba GET dành cho Admin Service

[Danh sách tài khoản](internal-user-management.md#internal-user-list) đã triển khai. [Hai báo cáo thống kê](internal-statistics.md) đã triển khai. Mỗi GET đọc một snapshot riêng và trả `Cache-Control: no-store`.

[Quyết định ngày 2026-12-14](../decisions/confirmed-decisions.md#admin-read-apis) chỉ bổ sung API đọc. Web/Android truy cập chức năng quản trị qua Admin Service. Admin Service kiểm tra quyền quản trị của người dùng rồi gọi User Service trong mạng nội bộ. Không công khai ba đường dẫn này cho client hoặc cho Admin đọc trực tiếp UserDB.

Chỉ khóa của Admin được gọi ba GET này. Ba GET không yêu cầu User Bearer hoặc `X-Admin-Access-Token` ở User Service. Hai PATCH trạng thái và hội viên vẫn bắt buộc xác minh actor `ADMIN`. Các quyền được kiểm tra theo bảng dưới đây.

| API | Quyền |
| --- | --- |
| [Danh sách tài khoản](internal-user-management.md#internal-user-list) | `users:list` |
| [Thống kê người dùng và hội viên](internal-statistics.md#internal-user-statistics) | `stats:users:read` |
| [Doanh thu hội viên](internal-statistics.md#internal-membership-revenue) | `stats:membership-revenue:read` |

## Tra cứu user

**IMPLEMENTED ngày 2026-11-15, mở rộng hội viên ngày 2026-12-03.** [GET /api/v1/internal/users/{id}](current-contract.md#internal-user-get) phục vụ Borrow Service, Book Service và Admin Service. Kiểm tra `InternalApiKey` và quyền `users:read` trước khi tra cứu.

`internal.web.InternalUserController` nhận ID integer dương/int32, trả `ApiResponse<InternalUserSummary>` với `USER_GET_SUCCESS`. DTO có `id`, `userName`, `fullName`, `status`, `roles`, `membershipTier` và `vipExpiredAt`. Role hiện tại lấy từ database theo tên tăng dần, mảng rỗng trả `[]`. User không tồn tại trả 404 `USER_NOT_FOUND`. ID không dương trả 400 `VALIDATION_ERROR` với `OUT_OF_RANGE`. ID sai kiểu hoặc vượt int32 dùng `TYPE_MISMATCH`.

`internal.service.InternalUserService.getUser` dùng `READ_COMMITTED` chỉ đọc. `UserRepository.findById` đọc hai cột hội viên từ `Users`, sau đó `RoleRepository.findNamesByUserId` đọc role. Service dùng `Clock` và quy tắc tính hạng chung với GET hồ sơ. DTO được dựng trong transaction, kết quả trả sau khi transaction hoàn tất.

Chain stateless riêng khớp đúng mẫu /api/v1/internal/users/{id}, bỏ qua Authorization, kể cả header sai/hết hạn/lặp. Danh tính trong header/query/cookie không tham gia chọn user. Cache-Control no-store áp dụng cả thành công/lỗi. Method ghi tới đúng path dùng lỗi 405 nền tảng; từ ngày 2026-11-17, path /status dùng chain actor Admin riêng, các path nội bộ khác áp dụng bảng quyền và quy tắc mặc định từ chối. Lỗi phụ thuộc tạm thời dùng 503 SERVICE_UNAVAILABLE; lỗi ngoài dự kiến dùng 500 INTERNAL_ERROR.

`InternalUserServiceTests` kiểm tra hạng hiệu lực tại biên hết hạn, 404 và lỗi repository. `InternalUserHttpTests` kiểm tra response, filter, validation và header. `InternalUserIntegrationTests` dùng `UserDB_test` và khóa RSA tạm để xác nhận transaction đọc thật, role hiện tại, tài khoản `ACTIVE` và `BANNED`, ngày hết hạn UTC và dữ liệu trước/sau GET. [Kết quả kiểm thử](../guides/development.md#kiểm-thử-hiện-có)

API trả cả user BANNED và DELETED để service gọi kiểm tra nghiệp vụ. HTTP 200 chỉ xác nhận tra cứu thành công, không bảo đảm đủ điều kiện mượn. Borrow Service chịu trách nhiệm kiểm tra điều kiện nghiệp vụ từ status/roles và dữ liệu thuộc phạm vi của mình.

[Book Service phụ trách đọc sách điện tử](../decisions/confirmed-decisions.md#book-service-reading). Book Service đối chiếu `status` và `membershipTier` với `AccessLevel` của sách để quyết định quyền đọc toàn bộ hoặc đọc thử. Luồng này không cần số dư ví. [

[Quy tắc tra cứu hội viên và thiết kế API quản trị ví/hội viên](internal-membership.md) được duy trì tại tài liệu hội viên nội bộ.

## Cập nhật trạng thái

<a id="soft-delete"></a>

### Xóa mềm qua Admin · 2026-12-21

Admin kiểm tra phiếu mượn chưa trả qua Borrow trước khi gọi User. Gửi `PATCH /api/v1/internal/users/{id}/status` với `X-Internal-Api-Key` của Admin, `X-Admin-Access-Token` chứa JWT nguyên giá trị và JSON sau.

```json
{"status":"DELETED"}
```

| Từ | Đích được phép | Khi thành công |
|---|---|---|
| `ACTIVE` | `ACTIVE`, `BANNED`, `DELETED` | 200 `USER_STATUS_UPDATE_SUCCESS` |
| `BANNED` | `BANNED`, `ACTIVE`, `DELETED` | 200 cùng mã |
| `DELETED` | Chỉ `DELETED` | 200, giữ nguyên thời gian và lịch sử thu hồi |

`data` giữ hai trường `id` và `status`. Không được khóa hoặc xóa người có bất kỳ role `ADMIN` nào, kể cả chính mình (403 `ACCESS_DENIED`). Thiếu tài khoản đích trả 404 `USER_NOT_FOUND`. Sau khi khóa user và kiểm tra lại actor, User kiểm tra các điều kiện sau theo thứ tự. Mọi lỗi trong bảng trả 409, không thay đổi dữ liệu.

| Điều kiện | `messageCode` |
|---|---|
| Chuyển từ `DELETED` sang `ACTIVE` hoặc `BANNED` | `STATUS_CONFLICT` |
| Số dư khả dụng dương | `ACCOUNT_HAS_WALLET_BALANCE` |
| Tiền giữ cọc dương | `ACCOUNT_HAS_HELD_BALANCE` |
| Có đơn nạp ví hoặc mua VIP lưu trạng thái `PENDING`, kể cả đã tới hạn nhưng chưa cập nhật | `ACCOUNT_HAS_PENDING_PAYMENT` |
| Hạng lưu `VIP` và hạn sau thời điểm kiểm tra | `ACCOUNT_HAS_ACTIVE_VIP` |

Không có ví vẫn được xóa nếu đủ điều kiện. User khóa ví sau khi khóa tài khoản, đọc trạng thái đơn đã commit mà không khóa đơn theo chiều ngược với IPN. Xóa lần đầu thu hồi refresh token và phiên còn hiệu lực trong cùng transaction, ghi `ACCOUNT_DELETED` cho phiên mới thu hồi. Audit `USER_STATUS_UPDATED` sau commit. Gửi lại `DELETED` giữ nguyên dữ liệu dù có IPN đến muộn.

Giữ định danh, role, liên kết Google, ví, lịch sử phiên và thanh toán. GET theo ID trả `DELETED` cho service đúng quyền. Bên gọi phải kiểm tra `ACTIVE` trước khi cấp quyền. GET ví vẫn phục vụ đối soát. Danh sách và thống kê tài khoản loại người đã xóa, doanh thu giữ nguyên. Cấm chỉnh hội viên và tạo giữ cọc mới. IPN hợp lệ đến muộn vẫn ghi có hoặc áp dụng VIP đúng một lần, không mở tài khoản hay khôi phục phiên.

**Phối hợp với Admin.** Khi ghi nhật ký phía Admin thất bại hoặc mất phản hồi, đọc lại trạng thái để đối soát. Không gửi lệnh chuyển về trạng thái trước xóa. Admin cần đọc đúng GET chi tiết và kết quả PATCH `{id, status}` của User.

<a id="cap-nhat-trang-thai-implementation"></a>

### Implementation ngày 2026-11-17

`InternalUserStatusController`/`InternalUserStatusService` đã triển khai PATCH trạng thái. Runtime có chain riêng cho đúng /api/v1/internal/users/{id}/status, kiểm tra khóa Admin, bỏ qua Authorization và yêu cầu X-Admin-Access-Token chứa JWT nguyên giá trị, không tiền tố Bearer, không trim; thiếu header trả 401 AUTHENTICATION_REQUIRED, header rỗng/lặp/JWT sai hoặc phiên không hợp lệ trả 401 ADMIN_ACTOR_INVALID. Token/phiên actor hợp lệ nhưng user không ACTIVE hoặc thiếu ADMIN hiện tại trả 403 ACCESS_DENIED. Lỗi database tạm thời vẫn 503, lỗi ngoài dự kiến 500. Mọi response có Cache-Control no-store.

AdminActorAuthenticator xác minh JWT bằng nền tảng hiện có, kiểm tra user tồn tại, phiên đúng owner/chưa thu hồi/chưa hết hạn rồi ACTIVE/ADMIN. Transaction ghi READ_COMMITTED khóa actor và user đích theo ID tăng dần, mỗi ID một lần; lấy now sau đủ khóa và kiểm tra lại JWT/actor/phiên/ADMIN bằng dữ liệu trong transaction. Actor hợp lệ rồi mới trả 404 USER_NOT_FOUND nếu thiếu user đích. Cấm BANNED cho đối tượng ADMIN kể cả tự khóa/trạng thái đã BANNED.

Trạng thái trùng trả 200 USER_STATUS_UPDATE_SUCCESS/data gồm id/status, không ghi user/phiên/token. ACTIVE → BANNED cập nhật status và thu hồi mọi phiên/token chưa thu hồi/chưa hết hạn cùng now/transaction, dùng truy vấn revokeActiveByUser hiện có; token còn hiệu lực của phiên đã kết thúc vẫn được thu hồi. Phiên ghi ACCOUNT_BANNED. BANNED → ACTIVE chỉ đổi trạng thái. Giữ lịch sử, liên kết rotation, metadata, LastSeenAt và dữ liệu ngoài phạm vi. UpdatedAt do trigger V5 quản lý. Chỉ thành công sau commit; lỗi ghi/thu hồi/dựng kết quả/commit rollback.

UserStatusAudit ghi log sau commit, kể cả thao tác cùng trạng thái: actor, target, before/after, thời gian UTC và requestId UUID server tạo. Danh tính do filter xác minh được ghi thành `service=ADMIN` và `serviceAuthenticated=true`. Không ghi JWT/hash/secret; lỗi log không thay kết quả commit. Không có outbox/bảng audit hoặc bảo đảm log nguyên tử/bền vững; Admin Service vẫn chịu trách nhiệm audit yêu cầu/kết quả và đối soát timeout.

InternalUserStatusServiceTests/HttpTests/IntegrationTests kiểm tra hợp đồng, actor, rollback cả COMMIT, cạnh tranh khóa/login/refresh và actor mất hiệu lực lúc chờ khóa. Nhóm tích hợp chỉ chạy trên UserDB_test, RSA tạm, dọn fixture theo ID. Kết quả thực tế tại [development](../guides/development.md#kiểm-thử-hiện-có).

**Xác thực kép.** [PATCH /api/v1/internal/users/{id}/status](current-contract.md#internal-user-status) yêu cầu `X-Internal-Api-Key` của Admin Service với quyền users:status:write và access token quản trị viên trong `X-Admin-Access-Token`. User Service xác minh user token, phiên, user ACTIVE và role ADMIN hiện tại từ database; không nhận actorId/role tự khai thay bằng chứng này. Admin Service khởi xướng và điều phối.

Chính sách [khóa/mở khóa](../decisions/confirmed-decisions.md#account-lifecycle) đã chốt. Ghi trạng thái và thu hồi phiên/token khi khóa phải cùng [transaction](../design/requirements.md#ranh-giới-transaction); mở khóa không phục hồi phiên/token cũ. Theo thiết kế introspection, access token của phiên bị thu hồi bị từ chối ở lần kiểm tra sau commit, không cam kết hủy request đã qua kiểm tra.

Theo [Q10 đã chốt](../decisions/confirmed-decisions.md#admin-status-contract), gửi lại trạng thái đang có trả 200 USER_STATUS_UPDATE_SUCCESS, không ghi đè thời điểm/lý do thu hồi cũ. Lệnh khóa/mở khóa cùng user khóa cùng bản ghi và xử lý tuần tự theo database. V1 cấm khóa đối tượng có role ADMIN, kể cả tự khóa, trả 403 ACCESS_DENIED.

Timeout chưa xác định được kết quả commit: Admin đọc lại user để đối soát, không tự retry lệnh trạng thái cũ; gửi lại sau đối soát là lệnh mới. Admin ghi audit yêu cầu/kết quả; User ghi sự kiện gồm service, actor, user đích, trạng thái trước/sau, thời gian và request ID, không ghi dữ liệu xác thực. Không thêm bảng hoặc cam kết audit log ngoài database nguyên tử với transaction.

## Quản lý role ngoài phạm vi V1

[Phạm vi role](../decisions/confirmed-decisions.md#roles) giữ nguyên: database hỗ trợ nhiều role; V1 không có API gán/thêm/gỡ/thay thế role. Không mở rộng API trạng thái hoặc API hồ sơ để xử lý role.

## Điều kiện hoàn tất hợp đồng

| Nhóm vấn đề | Cần chốt/đáp ứng trước triển khai |
| --- | --- |
| Danh tính và quyền | Áp dụng [bảng quyền](#internal-key-access) và giữ kiểm tra actor theo Q14. |
| HTTP | Áp dụng [schema JSON](json-schema.md), [mã lỗi và header](http-errors.md#internal-key-errors) cùng [quy tắc xử lý của bên gọi](sessions.md#introspection-caller-errors). |
| Retry và cạnh tranh | [Q10 đã chốt](../decisions/confirmed-decisions.md#admin-status-contract): trạng thái đích, tuần tự hóa theo user, đối soát timeout, audit và cấm khóa ADMIN; không bảo đảm exactly-once |
| Dữ liệu | Các writer trạng thái/login/refresh/password/thu hồi phải giữ [tính nhất quán](../design/requirements.md#tính-nhất-quán-khi-có-request-đồng-thời); không ghi trực tiếp UserDB từ service khác |

Xem [kiểm thử phía User và kế hoạch tích hợp Gateway](../guides/development.md#internal-key-tests).
