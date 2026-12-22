# Danh sách tài khoản cho Admin Service

**Đã triển khai ngày 2026-12-16 · `IMPLEMENTED`.** [Quyết định mở rộng](../decisions/confirmed-decisions.md#admin-read-apis) · [Bản đồ API](README.md#admin-reads) · [Điều kiện gọi nội bộ](internal-integration.md#admin-read-access) · [OpenAPI](../../backend/src/main/resources/openapi/user-service.yaml)

**Xóa mềm.** [Tài khoản DELETED](internal-integration.md#soft-delete) bị loại trước khi lọc, tính `totalElements` và phân trang. GET trực tiếp theo ID vẫn trả trạng thái này.

<a id="internal-user-list"></a>

## GET /api/v1/internal/users

Admin Service dùng API này cho màn hình quản lý tài khoản (FR-14, US-14). User Service đọc `Users`, `UserRoles` và `Roles`. Để xem một tài khoản theo ID, Admin tiếp tục dùng [GET user nội bộ](internal-integration.md#tra-cứu-user). API danh sách chỉ đọc vai trò.

### Tìm kiếm và phân trang

Không có request body. Tất cả tham số query đều tùy chọn.

| Tham số | Kiểu | Quy tắc |
| --- | --- | --- |
| `keyword` | string | Tìm chuỗi con trong tên đăng nhập, email hoặc họ tên, không phân biệt hoa thường và dấu tiếng Việt. |
| `membershipTier` | string | `FREE` hoặc `VIP` theo hạng hiệu lực tại thời điểm đọc. Bỏ qua để lấy cả hai hạng. |
| `page` | integer | Từ 0, mặc định 0. |
| `size` | integer | Từ 1 đến 100, mặc định 20. Admin dùng `size` thay cho `limit` trong thiết kế nguồn. |

Theo [P01–P04 chốt ngày 2026-12-16](../decisions/confirmed-decisions.md#admin-user-search), bỏ khoảng trắng ở hai đầu `keyword` bằng `strip()` và giữ nguyên khoảng trắng bên trong. Nếu thiếu từ khóa hoặc chuỗi sau khi xử lý rỗng, bỏ qua riêng bộ lọc này.

Tài khoản khớp khi `userName`, `email` hoặc `fullName` chứa toàn bộ chuỗi tìm kiếm ở bất kỳ vị trí nào. Chỉ bỏ qua hoa thường và dấu khi so sánh. Kết quả giữ nguyên cách viết đã lưu. Các ký tự đặc biệt như `%` và `_` được tìm theo nghĩa đen.

| Giá trị `keyword` sau khi giải mã URL | Kết quả mong đợi |
| --- | --- |
| `"  VAN A  "` | Khớp họ tên `Nguyễn Văn An`. |
| `"dang"` | Khớp họ tên `Đặng Thị Mai`. |
| `"user_01"` | Khớp `user_01`, không khớp `userA01` khi xét tên đăng nhập. |
| `"%"` | Chỉ khớp tài khoản có ký tự `%` trong ít nhất một trường tìm kiếm. Trên URL, gửi `keyword=%25`. |
| `""` hoặc `"   "` | Nếu có `membershipTier=VIP`, vẫn chỉ lấy tài khoản VIP còn hiệu lực. |

Khi có cả hai bộ lọc, tài khoản phải khớp từ khóa và hạng hiệu lực. Dùng cùng quy tắc với [hồ sơ](user-wallet-reads.md#wallet-profile-get) và `MembershipTier.effective`. Chỉ trả `VIP` nếu hạng lưu là `VIP` và `VipExpiredAt > now`. Ngay tại mốc hết hạn, tài khoản thuộc nhóm `FREE` và vẫn trả hạn đã lưu. Hạ thủ công về `FREE` cũng giữ hạng hiệu lực `FREE` dù hạn cũ còn trong tương lai.

Sắp xếp cố định theo `CreatedAt DESC, Id DESC`. Lọc, đếm và đọc trang dùng cùng một mốc `now` trong transaction `REPEATABLE_READ` chỉ đọc. Mỗi tài khoản xuất hiện một lần dù có nhiều role. `totalElements` đếm số tài khoản khớp bộ lọc trước phân trang. Trang vượt kết quả trả `items: []` và giữ nguyên thông tin phân trang.

### Ví dụ

```http
GET /api/v1/internal/users?keyword=VAN%20A&membershipTier=VIP&page=0&size=20
```

HTTP 200, `USER_LIST_SUCCESS`. Trong ví dụ này, `VAN A` khớp phần `Văn A` trong họ tên. Tên đăng nhập và email đều không chứa khoảng trắng.

```json
{
  "success": true,
  "messageCode": "USER_LIST_SUCCESS",
  "message": "Lấy danh sách người dùng thành công",
  "data": {
    "items": [
      {
        "id": 12,
        "userName": "nguyenvana",
        "email": "nguyenvana@example.com",
        "fullName": "Nguyễn Văn A",
        "roles": ["LIBRARIAN", "READER"],
        "status": "ACTIVE",
        "membershipTier": "VIP",
        "vipExpiredAt": "2027-01-14T10:00:00Z",
        "createdAt": "2026-12-01T10:00:00Z"
      }
    ],
    "page": 0,
    "size": 20,
    "totalElements": 1
  }
}
```

`roles` là mảng vai trò hiện tại. `status` nhận `ACTIVE` hoặc `BANNED`. `createdAt` và `vipExpiredAt` dùng thời gian UTC, `vipExpiredAt` có thể là `null`. Chỉ trả các trường trong hợp đồng, không trả mật khẩu, mã xác minh, token hoặc giá trị băm. Admin tra số dư qua [GET ví nội bộ](internal-membership.md#internal-admin-wallet-get) khi cần.

Áp dụng [envelope](json-schema.md#envelope) và [HTTP/lỗi](http-errors.md#admin-user-list-errors) chung. Không tìm thấy tài khoản khớp vẫn trả HTTP 200 cùng danh sách rỗng và `totalElements: 0`.

### Triển khai và tích hợp

Admin Service kiểm tra quyền quản trị trước khi gọi trong mạng nội bộ. User Service dùng `internalSecurityFilterChain` cho đúng đường dẫn trên, bỏ qua `Authorization` và không yêu cầu `X-Admin-Access-Token`. Quyền `users:list` được kiểm tra cùng Internal API Key. Mọi phản hồi có `Cache-Control: no-store`.

`InternalUserListService` lấy thời điểm từ `Clock` một lần với độ chính xác microsecond của PostgreSQL. `InternalUserListRepository` dùng JDBC với tham số ràng buộc và cùng điều kiện cho truy vấn đếm và đọc trang. Truy vấn trang lấy vai trò theo tên tăng dần cho từng tài khoản đã phân trang. Tài khoản chưa có vai trò trả `roles: []`.

Trên PostgreSQL dùng mã hóa UTF-8, `normalize(..., NFD)` tách dấu, `translate` bỏ dấu tiếng Việt và chuyển `Đ`/`đ` thành `d`, rồi `lower` đưa về chữ thường. Áp dụng cùng biểu thức cho mỗi trường và từ khóa trước khi tìm bằng `strpos`. Không cần extension hay migration mới. Tìm chuỗi con có thể phải quét nhiều hàng khi dữ liệu lớn.
