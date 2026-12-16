# Thống kê người dùng và doanh thu hội viên cho Admin Service

**Đã xác nhận ngày 2026-12-14 · `DESIGN_ONLY`.** Admin Service gọi độc lập hai API cho Dashboard (FR-16, US-16). User Service tổng hợp dữ liệu trong UserDB. [Quyết định](../decisions/confirmed-decisions.md#admin-read-apis) · [Bản đồ API](README.md#admin-reads) · [Điều kiện gọi](internal-integration.md#admin-read-access)

<a id="statistics-period"></a>

## Kỳ thống kê dùng chung

Cả hai GET nhận query `from` và `to` dạng ngày `YYYY-MM-DD` cùng `granularity`. Không có request body. Ngày bắt đầu và kết thúc đều thuộc kỳ, tính theo `Asia/Ho_Chi_Minh`. Khi đối chiếu với timestamp trong DB, lấy từ 00:00 ngày `from` đến trước 00:00 ngày kế tiếp `to` theo giờ Việt Nam. Ví dụ tháng 11/2026 bắt đầu lúc `2026-10-31T17:00:00Z` và kết thúc ngay trước `2026-11-30T17:00:00Z`.

| Kỳ Dashboard | `granularity` | Cách chia `series` |
| --- | --- | --- |
| Ngày | `HOUR` | 24 khoảng theo giờ |
| Tuần | `DAY` | 7 ngày từ thứ Hai đến Chủ Nhật |
| Tháng | `WEEK` | Tuần bắt đầu vào thứ Hai, cắt tuần đầu và cuối theo ranh giới tháng |
| Năm | `MONTH` | 12 tháng |

- Trả các khoảng theo thứ tự thời gian. Kỳ đã qua tính đủ cả kỳ. Kỳ hiện tại chỉ tính đến thời điểm đọc, kể cả khi `to` là ngày cuối kỳ.
- Khoảng đã diễn ra nhưng không có dữ liệu nhận giá trị 0 (tiền là `"0"`). Khoảng chưa diễn ra có cờ phân biệt. Khi phụ thuộc bị lỗi, Admin hiển thị nhóm dữ liệu không tải được thay vì suy ra giá trị 0.
- Hai API dùng chung validation và [envelope JSON](json-schema.md#envelope). Ngày sai định dạng, `from > to` hoặc `granularity` ngoài danh sách trả HTTP 400 `VALIDATION_ERROR`. Lỗi hạ tầng tạm thời trả 503, lỗi ngoài dự kiến trả 500 theo [HTTP/lỗi](http-errors.md).
- Ví dụ dưới đây là cùng một tháng đã kết thúc, có đủ sáu khoảng, gồm hai tuần chỉ có một ngày thuộc tháng. [Chi tiết kỹ thuật cần chốt](../decisions/open-decisions.md#admin-read-details) trước khi công bố schema runtime.

<a id="internal-user-statistics"></a>

## GET /api/v1/internal/stats/users

Nguồn dữ liệu gồm `Users`, `UserRoles` và `Roles`. **Chỉ `newUsers` và `series` phụ thuộc kỳ được chọn.** Khi Admin xem lại một tháng cũ, các số tổng, phân bố vai trò và hội viên vẫn phản ánh thời điểm xem.

| Trường trong `data` | Cách tính |
| --- | --- |
| `totalUsers`, `activeUsers`, `bannedUsers` | Đếm tài khoản hiện có, toàn bộ và theo từng trạng thái `ACTIVE`, `BANNED`. Không nhân số tài khoản theo số role. |
| `usersByRole` | Đếm người dùng theo từng vai trò `READER`, `LIBRARIAN`, `ADMIN`. Một người có thể thuộc nhiều nhóm. |
| `newUsers`, `series[].newUsers` | Đếm theo `Users.CreatedAt` trong kỳ và trong từng khoảng. |
| `membership.totalReaders` | Số tài khoản có vai trò `READER`, kể cả khi còn có vai trò khác. |
| `membership.vipActive` | Độc giả có hạng lưu `VIP` và `VipExpiredAt > now`. |
| `membership.free` | Độc giả có [hạng hiệu lực](internal-user-management.md#internal-user-list) `FREE`, gồm cả VIP hết hạn. |
| `membership.vipExpired` | Tập con của `free` có hạng lưu `VIP` và `VipExpiredAt <= now`. Không đếm người đã hạ thủ công về `FREE` chỉ vì có ngày hết hạn cũ. |
| `membership.vipPercentage` | `100 × vipActive / totalReaders` khi có độc giả. |

```http
GET /api/v1/internal/stats/users?from=2026-11-01&to=2026-11-30&granularity=WEEK
```

HTTP 200, `USER_STATISTICS_SUCCESS`.

```json
{
  "success": true,
  "messageCode": "USER_STATISTICS_SUCCESS",
  "message": "Lấy thống kê người dùng thành công",
  "data": {
    "totalUsers": 1000,
    "activeUsers": 980,
    "bannedUsers": 20,
    "newUsers": 120,
    "usersByRole": {"READER": 980, "LIBRARIAN": 18, "ADMIN": 5},
    "membership": {
      "totalReaders": 980,
      "free": 780,
      "vipActive": 200,
      "vipExpired": 35,
      "vipPercentage": 20.41
    },
    "series": [
      {"from": "2026-11-01", "to": "2026-11-01", "newUsers": 5},
      {"from": "2026-11-02", "to": "2026-11-08", "newUsers": 30},
      {"from": "2026-11-09", "to": "2026-11-15", "newUsers": 25},
      {"from": "2026-11-16", "to": "2026-11-22", "newUsers": 32},
      {"from": "2026-11-23", "to": "2026-11-29", "newUsers": 28},
      {"from": "2026-11-30", "to": "2026-11-30", "newUsers": 0}
    ]
  }
}
```

Trong ví dụ, 780 độc giả FREE đã gồm 35 người hết hạn VIP. Tổng độc giả là 780 + 200 = 980. Tổng theo vai trò là 1.003 lượt vì có người giữ nhiều vai trò.

<a id="internal-membership-revenue"></a>

## GET /api/v1/internal/stats/membership-revenue

Lọc [`MembershipPurchases`](user-membership-purchases.md) theo `Status = SUCCEEDED` và `AppliedAt` trong kỳ. Mỗi đơn mua hoặc gia hạn đóng góp một lần vào `successfulOrders` và cộng `Price` đã lưu trên đơn vào `totalRevenue`. Tính từng khoảng của `series` theo cùng quy tắc.

`AppliedAt` là lúc hệ thống áp dụng VIP. Nếu IPN hợp lệ đến muộn, doanh thu thuộc kỳ áp dụng, kể cả khi ngày tạo đơn và ngày thanh toán ở kỳ trước. Giá gói hiện tại ở Admin và hạn VIP hiện tại của người mua không làm thay đổi doanh thu cũ.

`currency` là `VND`. Các khoản tiền là chuỗi số nguyên theo đơn vị đồng. `revenueByTier.FREE` bằng `"0"`, `revenueByTier.VIP` bằng tổng doanh thu trong phạm vi hiện tại. Loại trừ nạp ví, giữ/hoàn/khấu trừ cọc, thao tác chỉnh hạng thủ công và mọi đơn chưa thành công.

```http
GET /api/v1/internal/stats/membership-revenue?from=2026-11-01&to=2026-11-30&granularity=WEEK
```

HTTP 200, `MEMBERSHIP_REVENUE_STATISTICS_SUCCESS`.

```json
{
  "success": true,
  "messageCode": "MEMBERSHIP_REVENUE_STATISTICS_SUCCESS",
  "message": "Lấy thống kê doanh thu hội viên thành công",
  "data": {
    "currency": "VND",
    "totalRevenue": "15000000",
    "successfulOrders": 300,
    "revenueByTier": {"FREE": "0", "VIP": "15000000"},
    "series": [
      {"from": "2026-11-01", "to": "2026-11-01", "revenue": "500000", "successfulOrders": 10},
      {"from": "2026-11-02", "to": "2026-11-08", "revenue": "3000000", "successfulOrders": 60},
      {"from": "2026-11-09", "to": "2026-11-15", "revenue": "4000000", "successfulOrders": 80},
      {"from": "2026-11-16", "to": "2026-11-22", "revenue": "3500000", "successfulOrders": 70},
      {"from": "2026-11-23", "to": "2026-11-29", "revenue": "4000000", "successfulOrders": 80},
      {"from": "2026-11-30", "to": "2026-11-30", "revenue": "0", "successfulOrders": 0}
    ]
  }
}
```
