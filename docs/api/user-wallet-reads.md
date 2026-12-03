# Hồ sơ và đọc ví

Hai thao tác dùng Bearer của người dùng và envelope JSON hiện hành. Backend lấy user từ phiên hợp lệ và chỉ đọc dữ liệu của chính user đó. [Quyết định đã chốt](../decisions/confirmed-decisions.md#user-wallet-read)

<a id="wallet-profile-get"></a>

## Mở rộng GET /api/v1/users/me

**`IMPLEMENTED`.** Giữ HTTP 200 và `PROFILE_GET_SUCCESS` khi thành công. Schema `UserProfileWithWallet` giữ đủ trường của `UserProfile` và thêm ba trường bắt buộc xuất hiện dưới `data`. Thao tác giữ xác thực và ánh xạ lỗi hiện hành. [Hợp đồng GET đang chạy](current-contract.md#profile-get) · [OpenAPI runtime](../../backend/src/main/resources/openapi/user-service.yaml)

| Trường | Kiểu | Quy tắc |
| --- | --- | --- |
| `membershipTier` | string `FREE` hoặc `VIP` | Trả `VIP` khi hạng lưu là `VIP` và `VipExpiredAt > now`. Các trường hợp còn lại trả `FREE`. |
| `vipExpiredAt` | string date-time UTC hoặc null | Trả ngày hết hạn đã lưu, kể cả ngày đã qua. Trả null khi chưa có ngày hết hạn. |
| `wallet` | object hoặc null | Có đủ `availableBalance` và `heldBalance` khi có ví. Trả null khi không có ví. |

Hai số dư là chuỗi số nguyên VND không âm, chẳng hạn `"0"`. Ví dụ response của `READER` mới.

```json
{
  "success": true,
  "messageCode": "PROFILE_GET_SUCCESS",
  "message": "Lấy thông tin cá nhân thành công",
  "data": {
    "id": 3,
    "userName": "reader01",
    "email": "reader@example.com",
    "fullName": "Nguyen Van A",
    "phoneNumber": null,
    "status": "ACTIVE",
    "roles": ["READER"],
    "hasPassword": true,
    "linkedProviders": [],
    "membershipTier": "FREE",
    "vipExpiredAt": null,
    "wallet": {
      "availableBalance": "0",
      "heldBalance": "0"
    }
  }
}
```

<a id="wallet-transactions-get"></a>

## GET /api/v1/users/me/wallet/transactions

**`IMPLEMENTED`.** HTTP 200 dùng `WALLET_TRANSACTION_LIST_SUCCESS`. [OpenAPI runtime](../../backend/src/main/resources/openapi/user-service.yaml) · [Quyết định mã thành công](../decisions/confirmed-decisions.md#wallet-transaction-list-success)

Request chỉ dùng query để phân trang. Dùng quy ước phân trang của [API danh sách phiên](sessions.md#session-list).

| Query | Kiểu | Mặc định | Giới hạn |
| --- | --- | --- | --- |
| `page` | integer int32 | 0 | Từ 0 |
| `size` | integer int32 | 20 | 1–100 |

Sắp xếp theo `createdAt DESC, id DESC`. `data` có đủ `items`, `page`, `size` và `totalElements` theo quy ước danh sách phiên. Tổng đếm toàn bộ giao dịch của ví. Ví chưa có giao dịch hoặc trang vượt kết quả trả 200 với `items: []` và giữ `page`/`size` đã yêu cầu. Tài khoản không có ví trả 403 `ACCESS_DENIED`. Query sai kiểu hoặc ngoài giới hạn trả 400 `VALIDATION_ERROR`. Lỗi xác thực, method và hạ tầng dùng [quy tắc HTTP chung](http-errors.md).

Backend lấy chủ ví từ `UserPrincipal`. Kiểm tra ví, đếm tổng và đọc trang trong cùng snapshot `REPEATABLE_READ` chỉ đọc. Index V7 trên `UserId`, `CreatedAt DESC`, `Id DESC` hỗ trợ truy vấn trang.

Mỗi mục xuất hiện đủ năm trường sau.

| Trường | Kiểu | Ý nghĩa |
| --- | --- | --- |
| `id` | integer int64 dương | ID giao dịch |
| `type` | string | `TOPUP`, `HOLD`, `RELEASE` hoặc `DEDUCT` |
| `availableDelta` | string | Thay đổi số dư khả dụng, số nguyên VND có thể âm |
| `heldDelta` | string | Thay đổi số dư đang giữ, số nguyên VND có thể âm |
| `createdAt` | string date-time UTC | Thời điểm ghi giao dịch |

Ví dụ 200 sau một giao dịch giữ 50.000 đồng.

```json
{
  "success": true,
  "messageCode": "WALLET_TRANSACTION_LIST_SUCCESS",
  "message": "Lấy lịch sử giao dịch ví thành công",
  "data": {
    "items": [
      {
        "id": 18,
        "type": "HOLD",
        "availableDelta": "-50000",
        "heldDelta": "50000",
        "createdAt": "2026-11-29T09:00:00Z"
      }
    ],
    "page": 0,
    "size": 20,
    "totalElements": 1
  }
}
```
