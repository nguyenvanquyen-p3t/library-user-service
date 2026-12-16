# Tích hợp hội viên nội bộ

User Service cung cấp hạng hội viên hiệu lực qua GET user nội bộ. Borrow áp dụng quy định mượn/cọc. [Book Service](../decisions/confirmed-decisions.md#book-service-reading) đối chiếu trạng thái tài khoản và hạng hội viên với `AccessLevel` của sách điện tử để xét quyền đọc. Admin tra cứu hội viên. Admin và Borrow dùng chung [API tra cứu số dư ví](#internal-admin-wallet-get). Admin có thêm API điều chỉnh hạng thủ công. [Quyết định đã chốt](../decisions/confirmed-decisions.md#internal-membership-decision) · [OpenAPI thiết kế](user-wallet-design.yaml)

<a id="internal-membership-get"></a>

## Mở rộng GET /api/v1/internal/users/{id}

**`IMPLEMENTED` ngày 2026-12-03.** HTTP 200 với `USER_GET_SUCCESS` trả năm trường V1 cùng hai trường luôn xuất hiện là `membershipTier` (`FREE` hoặc `VIP`) và `vipExpiredAt` (date-time UTC hoặc `null`). Chỉ trả `VIP` khi hạng lưu là `VIP` và `VipExpiredAt` còn trong tương lai. Đúng mốc hết hạn hoặc đã hết hạn trả `FREE` và vẫn hiển thị ngày hết hạn đã lưu. Tài khoản chưa có ngày hết hạn trả `null`. Borrow Service và Book Service dùng cả `status` để quyết định quyền nghiệp vụ. [GET nội bộ đang chạy](internal-integration.md#tra-cứu-user) · [Quy tắc hồ sơ](user-wallet-reads.md#wallet-profile-get) · [OpenAPI runtime](../../backend/src/main/resources/openapi/user-service.yaml)

```json
{
  "success": true,
  "messageCode": "USER_GET_SUCCESS",
  "message": "Lấy thông tin người dùng thành công",
  "data": {
    "id": 3,
    "userName": "reader01",
    "fullName": "Nguyen Van A",
    "status": "ACTIVE",
    "roles": ["READER"],
    "membershipTier": "FREE",
    "vipExpiredAt": "2026-11-28T00:00:00Z"
  }
}
```

<a id="internal-admin-wallet-get"></a>

## GET /api/v1/internal/users/{id}/wallet

**`IMPLEMENTED` ngày 2026-12-05.** Theo [quyết định ngày 2026-12-13](../decisions/confirmed-decisions.md#internal-wallet-callers), **Admin Service và Borrow Service** dùng chung API này. Cả hai nhận cùng hai số dư. Book Service chỉ dùng [GET user nội bộ](#internal-membership-get) để tra cứu trạng thái và hạng hội viên.

Borrow có thể xem số dư khi cần. Kết quả chỉ phản ánh thời điểm đọc, vì vậy Borrow có thể gọi thẳng [POST /api/v1/internal/wallet/hold](user-wallet-deposits.md#deposit-hold) khi cần giữ cọc. Thao tác này kiểm tra số dư và giữ tiền trong cùng transaction. Nếu số dư khả dụng không đủ, API giữ cọc trả 409 `INSUFFICIENT_WALLET_BALANCE`.

Hiện tại User Service mặc định tin tưởng service gọi và chưa kiểm tra danh tính để giới hạn truy cập theo phạm vi trên. API bỏ qua `Authorization` và `X-Admin-Access-Token`. Query và cookie không thay thế `id` trên path.

Không có request body. `id` là integer dương/int32 theo GET user nội bộ. Thành công HTTP 200 dùng `WALLET_GET_SUCCESS`, message `Lấy số dư ví thành công`. `data` chỉ có hai trường bắt buộc không null `availableBalance` và `heldBalance`, là chuỗi số nguyên VND không âm; số dư bằng không trả `"0"`. Đọc được cả ví của user `BANNED`.

| Trường hợp | HTTP / messageCode |
| --- | --- |
| User có ví | 200 `WALLET_GET_SUCCESS` |
| User không tồn tại | 404 `USER_NOT_FOUND`, data null |
| User tồn tại nhưng chưa có ví | 404 `WALLET_NOT_FOUND`, data null |
| ID không dương | 400 `VALIDATION_ERROR`, mã con `OUT_OF_RANGE` |
| ID sai kiểu hoặc vượt int32 | 400 `VALIDATION_ERROR`, mã con `TYPE_MISMATCH` |
| Method không hỗ trợ | 405 `METHOD_NOT_ALLOWED` theo MVC |
| Phụ thuộc tạm lỗi / lỗi ngoài dự kiến | 503 `SERVICE_UNAVAILABLE` / 500 `INTERNAL_ERROR` |

```json
{
  "success": true,
  "messageCode": "WALLET_GET_SUCCESS",
  "message": "Lấy số dư ví thành công",
  "data": {
    "availableBalance": "65000",
    "heldBalance": "50000"
  }
}
```

`InternalUserWalletController`/`InternalUserWalletService` dùng `ProfileWalletRepository.findByUserId`: một truy vấn LEFT JOIN phân biệt user thiếu với ví thiếu và đọc đồng thời hai số dư. Transaction `READ_COMMITTED` chỉ đọc, không khóa dòng, không sửa user/ví/phiên/token hoặc LastSeenAt. Mọi response runtime có `Cache-Control: no-store`. Các path lân cận giữ bảo vệ hiện có. [OpenAPI runtime](../../backend/src/main/resources/openapi/user-service.yaml) · [Quyết định đã chốt](../decisions/confirmed-decisions.md#internal-admin-wallet-read) · [Kiểm thử](../guides/development.md#kiểm-thử-hiện-có)

<a id="internal-admin-membership-patch"></a>

## PATCH /api/v1/internal/users/{id}/membership

**`IMPLEMENTED` ngày 2026-12-05.** [Quyết định đã chốt](../decisions/confirmed-decisions.md#internal-admin-membership-update) · [OpenAPI runtime](../../backend/src/main/resources/openapi/user-service.yaml)

### Danh tính và user đích

Giai đoạn chức năng mặc định tin tưởng service gọi, bỏ qua `Authorization`; vẫn bắt buộc `X-Admin-Access-Token` chứa JWT nguyên giá trị, không có tiền tố Bearer. Actor phải `ACTIVE`, phiên hợp lệ và có `ADMIN` hiện tại, theo [PATCH trạng thái](internal-integration.md#cap-nhat-trang-thai-implementation). Query/cookie/User Bearer không thay thế header actor. Service JWT và quyền service mới tiếp tục hoãn.

User đích phải có `READER`; cho phép nhiều role, user `BANNED`, Admin tự chỉnh hoặc chỉnh Admin khác có `READER`. Không yêu cầu user có ví. `id` là integer dương/int32, dùng quy tắc validation như GET user nội bộ.

### Request và response

JSON chỉ nhận ba trường sau; trường ngoài danh sách bị từ chối.

| Trường | Quy tắc |
| --- | --- |
| `membershipTier` | Bắt buộc, không null; `FREE` hoặc `VIP`. |
| `vipExpiredAt` | Với `VIP`: bắt buộc, không null, date-time ISO 8601 có offset (`Z` hoặc `±HH:MM`), năm 0001–9999, tối đa 9 chữ số thập phân. Chuẩn hóa UTC và cắt xuống microsecond trước kiểm tra/lưu; hạn phải lớn hơn `now` sau khóa. Cho phép tăng hoặc rút ngắn hạn hiện tại. Với `FREE`: chỉ bỏ trường hoặc gửi null; giữ nguyên hạn đã lưu, kể cả còn tương lai. |
| `reason` | Bắt buộc, không null; sau `strip()` dài 1–500 ký tự theo `String.length()`. Từ chối ký tự điều khiển, xuống dòng, U+2028/U+2029 trong chuỗi gốc. Audit dùng lý do đã chuẩn hóa. |

```json
{
  "membershipTier": "VIP",
  "vipExpiredAt": "2090-12-31T00:00:00Z",
  "reason": "Điều chỉnh hạng hội viên theo yêu cầu hỗ trợ"
}
```

Thành công HTTP 200 dùng `USER_MEMBERSHIP_UPDATE_SUCCESS`, message `Cập nhật hạng hội viên thành công`. `data` luôn có `id`, `membershipTier` và `vipExpiredAt` (UTC hoặc null), lấy từ dữ liệu đã lưu. Ví dụ sau khi hạ `FREE` và giữ hạn cũ:

```json
{
  "success": true,
  "messageCode": "USER_MEMBERSHIP_UPDATE_SUCCESS",
  "message": "Cập nhật hạng hội viên thành công",
  "data": {
    "id": 3,
    "membershipTier": "FREE",
    "vipExpiredAt": "2090-12-31T00:00:00Z"
  }
}
```

| Trường hợp | HTTP / mã |
| --- | --- |
| Thiếu/null trường bắt buộc, gồm hạn khi đặt VIP | 400 `VALIDATION_ERROR`, mã con `REQUIRED` tại trường tương ứng |
| Sai kiểu JSON; hạng ngoài danh sách; trường lạ | 400 `VALIDATION_ERROR`: `TYPE_MISMATCH`, `INVALID_VALUE`, `UNKNOWN_FIELD` |
| `reason` trắng; quá dài; có ký tự điều khiển/xuống dòng | 400 `VALIDATION_ERROR`: `NOT_BLANK`, `INVALID_LENGTH`, `INVALID_FORMAT` tại `reason` |
| Hạn VIP sai định dạng/thiếu múi giờ | 400 `VALIDATION_ERROR`, `INVALID_FORMAT` tại `vipExpiredAt` |
| Hạn VIP không còn tương lai sau khóa/cắt xuống microsecond | 400 `VALIDATION_ERROR`, `OUT_OF_RANGE` tại `vipExpiredAt` |
| FREE gửi hạn khác null | 400 `VALIDATION_ERROR`, `INVALID_VALUE` tại `vipExpiredAt` |
| User đích không tồn tại | 404 `USER_NOT_FOUND`, data null |
| User đích không có READER | 403 `ACCESS_DENIED`, data null |
| Thiếu/sai actor hoặc actor không đủ điều kiện | 401 `AUTHENTICATION_REQUIRED`/`ADMIN_ACTOR_INVALID`, hoặc 403 `ACCESS_DENIED`, theo PATCH trạng thái |
| JSON hỏng/thiếu body; method/media type sai; hạ tầng | Bộ lỗi chung 400 `INVALID_REQUEST`, 405/415/500/503 |

Lỗi validation dùng `data.errors`; các lỗi nghiệp vụ/xác thực dùng `data: null`. Mọi response có `Cache-Control: no-store`.

### Transaction, audit và gửi lại

`InternalUserMembershipController`/`InternalUserMembershipService` dùng `READ_COMMITTED`. Khóa actor và user đích theo ID tăng dần, mỗi ID một lần. Sau đủ khóa lấy `now`, kiểm tra lại JWT/actor/phiên/ADMIN; sau đó kiểm tra user đích, role READER và hạn tương lai. Cấu trúc JSON được kiểm tra trước khi gọi service, sau bước xác thực actor của filter.

`UserMembershipRepository` dùng JDBC tham gia cùng transaction JPA, chỉ UPDATE hai cột hội viên và lấy kết quả bằng RETURNING; không save lại entity có hai cột chỉ đọc. Trigger V5 quản lý UpdatedAt. Cùng hạng và hạn đã chuẩn hóa trả 200, không UPDATE user hoặc đổi UpdatedAt; vẫn audit sau commit. Chỉ trả thành công sau commit; lỗi ghi/dựng kết quả/commit rollback toàn bộ. Không thay role/status/password, phiên/token/LastSeenAt hoặc dữ liệu ví/cọc. GET hồ sơ và GET user nội bộ tiếp tục tính hạng hiệu lực theo quy tắc hiện hành.

`UserMembershipAudit` ghi sự kiện `USER_MEMBERSHIP_UPDATED` sau commit: request ID UUID server tạo, actor, target, hạng/hạn lưu trước–sau, reason đã chuẩn hóa và thời gian UTC. Reason được escape JSON trước khi ghi log; service là `UNVERIFIED_INTERNAL_CALLER`, `serviceAuthenticated=false`. Không ghi audit cho transaction rollback. Lỗi log không đảo kết quả commit; không thêm bảng/outbox hoặc cam kết audit bền vững/nguyên tử cùng database.

Các writer dùng cùng khóa user, xử lý tuần tự theo database. Timeout không chứng minh transaction thất bại: Admin GET lại hội viên để đối soát trước khi gửi lệnh mới. Không có idempotency key/exactly-once; retry lệnh cũ có thể ghi đè một thay đổi mới hơn. [Kiểm thử](../guides/development.md#kiểm-thử-hiện-có)

## Xác thực service và báo cáo

OpenAPI mô tả Service JWT cho kiến trúc đích. Giai đoạn chức năng theo [quyết định hoãn Service JWT](../decisions/confirmed-decisions.md#deferred-service-auth). Phạm vi đọc ví đã chốt cho Admin và Borrow. Tên quyền đọc ví, quyền tra cứu user của Book Service và quyền gọi PATCH hội viên của Admin còn chờ chốt. API sửa hội viên vẫn cần actor `ADMIN` hợp lệ.

Admin sẽ đọc [số hội viên theo hạng hiệu lực](internal-statistics.md#internal-user-statistics) và [doanh thu từ đơn VIP thành công](internal-statistics.md#internal-membership-revenue) qua hai GET đã duyệt ở mức `DESIGN_ONLY`. Cách báo cáo tổng tiền cọc đang giữ [vẫn còn mở](../decisions/open-decisions.md#internal-membership-pending).
