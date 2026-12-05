# Tích hợp hội viên nội bộ

User Service cung cấp hạng hội viên hiệu lực qua GET user nội bộ. Borrow áp dụng quy định mượn/cọc. E-Reading đối chiếu `AccessLevel`. Admin tra cứu hội viên. GET ví Admin đã triển khai; PATCH điều chỉnh hạng thủ công còn ở trạng thái `DESIGN_ONLY`. [Quyết định đã chốt](../decisions/confirmed-decisions.md#internal-membership-decision) · [OpenAPI thiết kế](user-wallet-design.yaml)

<a id="internal-membership-get"></a>

## Mở rộng GET /api/v1/internal/users/{id}

**`IMPLEMENTED` ngày 2026-12-03.** HTTP 200 với `USER_GET_SUCCESS` trả năm trường V1 cùng hai trường luôn xuất hiện là `membershipTier` (`FREE` hoặc `VIP`) và `vipExpiredAt` (date-time UTC hoặc `null`). Chỉ trả `VIP` khi hạng lưu là `VIP` và `VipExpiredAt` còn trong tương lai. Đúng mốc hết hạn hoặc đã hết hạn trả `FREE` và vẫn hiển thị ngày hết hạn đã lưu. Tài khoản chưa có ngày hết hạn trả `null`. Borrow và E-Reading dùng cả `status` để quyết định quyền nghiệp vụ. [GET nội bộ đang chạy](internal-integration.md#tra-cứu-user) · [Quy tắc hồ sơ](user-wallet-reads.md#wallet-profile-get) · [OpenAPI runtime](../../backend/src/main/resources/openapi/user-service.yaml)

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

**`IMPLEMENTED` ngày 2026-12-05.** Giai đoạn chức năng mặc định tin tưởng service gọi, không yêu cầu User Bearer hoặc `X-Admin-Access-Token`; bỏ qua các header token, query/cookie không thay `id` trên path. Service JWT và quyền service sẽ bổ sung sau; chưa xác minh danh tính Admin Service.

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

API dành cho Admin Service và yêu cầu `X-Admin-Access-Token` ở giai đoạn chức năng. Xác minh actor theo [quy tắc PATCH trạng thái hiện hành](internal-integration.md#cap-nhat-trang-thai-implementation). Dùng `membershipTier` để chọn `FREE` hoặc `VIP`, `reason` cho lý do thay đổi và `vipExpiredAt` là hạn tương lai theo UTC khi nâng lên VIP. Cách xử lý ngày hết hạn đã lưu khi hạ hạng chờ chốt.

```json
{
  "membershipTier": "VIP",
  "vipExpiredAt": "2026-12-31T00:00:00Z",
  "reason": "Điều chỉnh hạng hội viên theo yêu cầu hỗ trợ"
}
```

Khóa bản ghi user đích cùng quy ước với cập nhật VIP từ thanh toán. Sau khi commit thành công, ghi audit với actor, user đích, thay đổi và lý do. Response thiết kế HTTP 200 trả `data.id`, `data.membershipTier` và `data.vipExpiredAt` sau thay đổi. Mã phản hồi và các tình huống biên thuộc [quyết định còn mở](../decisions/open-decisions.md#internal-membership-pending).

## Xác thực service và báo cáo

OpenAPI mô tả Service JWT cho kiến trúc đích. Giai đoạn chức năng theo [quyết định hoãn Service JWT](../decisions/confirmed-decisions.md#deferred-service-auth). Quyền cụ thể của E-Reading và hai API riêng của Admin chờ chốt. API sửa hội viên vẫn cần actor `ADMIN` hợp lệ.

Hợp đồng báo cáo sẽ xác định cách Admin đọc số hội viên VIP hiệu lực, doanh thu từ đơn `SUCCEEDED` và tổng tiền cọc đang giữ. [Chi tiết còn mở](../decisions/open-decisions.md#internal-membership-pending)
