# Thống kê người dùng và doanh thu hội viên cho Admin Service

**API 33–34 · `IMPLEMENTED` ngày 2026-12-16.** Admin Service gọi độc lập hai API cho Dashboard (FR-16, US-16). User Service tổng hợp dữ liệu trong UserDB. [Phạm vi ngày 2026-12-14](../decisions/confirmed-decisions.md#admin-read-apis) · [P01–P07 ngày 2026-12-16](../decisions/confirmed-decisions.md#admin-statistics-decisions) · [Bản đồ API](README.md#admin-reads) · [Điều kiện gọi](internal-integration.md#admin-read-access)

**Xóa mềm.** Loại `DELETED` khỏi tổng tài khoản, thống kê role, hội viên, `newUsers` và mọi khoảng đăng ký mới, kể cả kỳ quá khứ. Doanh thu vẫn tính các đơn thành công của tài khoản đã xóa.

<a id="statistics-period"></a>

## Kỳ thống kê dùng chung

### Chọn kỳ và kiểm tra tham số (P01–P03)

Cả hai GET bắt buộc có đủ ba tham số query `from`, `to` và `granularity`. Không có request body. Kể cả khi chọn `HOUR`, client vẫn gửi `from` và `to` dưới dạng ngày `YYYY-MM-DD`. Hai ngày này đều thuộc kỳ, tính theo `Asia/Ho_Chi_Minh`.

| `granularity` | Kỳ bắt buộc | Ví dụ `from` → `to` | Cách chia `series` |
| --- | --- | --- | --- |
| `HOUR` | Một ngày, `from = to` | 2026-12-16 → 2026-12-16 | 24 giờ |
| `DAY` | Một tuần từ thứ Hai đến Chủ Nhật | 2026-12-14 → 2026-12-20 | 7 ngày |
| `WEEK` | Một tháng dương lịch, từ ngày đầu đến ngày cuối tháng | 2026-11-01 → 2026-11-30 | 4–6 khoảng, tuần bắt đầu thứ Hai, cắt tuần đầu và cuối theo ranh giới tháng |
| `MONTH` | Một năm dương lịch, từ 01/01 đến 31/12 | 2026-01-01 → 2026-12-31 | 12 tháng |

Khi đối chiếu với timestamp trong DB, lấy từ 00:00 ngày `from` đến trước 00:00 ngày kế tiếp `to` theo giờ Việt Nam. Ví dụ tháng 11/2026 bắt đầu lúc `2026-10-31T17:00:00Z` và kết thúc ngay trước `2026-11-30T17:00:00Z`.

Admin gửi trọn kỳ ngay cả khi kỳ chưa kết thúc. Ví dụ, ngày 16/12/2026 muốn xem tháng hiện tại thì gửi 01/12–31/12 với `WEEK`. Gửi 01/12–16/12 sẽ bị từ chối. Backend chỉ tính số liệu đến thời điểm đọc.

Hai API dùng [envelope JSON](json-schema.md#envelope) và [HTTP/lỗi](http-errors.md) chung. Ngày sai định dạng, `from > to`, `granularity` ngoài danh sách hoặc các lỗi sau đều trả HTTP 400 `VALIDATION_ERROR`.

| Trường hợp | Mã con trong `data.errors` |
| --- | --- |
| Thiếu một hoặc nhiều tham số, kể cả thiếu cả ba | `REQUIRED` tại từng trường thiếu |
| Ngày rỗng, sai định dạng hoặc không tồn tại | `INVALID_FORMAT` tại trường tương ứng |
| `granularity` rỗng hoặc ngoài danh sách viết hoa | `INVALID_VALUE` tại `granularity` |
| Lặp một trong ba tham số bắt buộc | `INVALID_VALUE` tại trường bị lặp |
| `from > to` hoặc khoảng ngày không khớp kỳ đã chọn | `INVALID_VALUE` tại `to` |
| Toàn bộ kỳ ở tương lai, tức `from` sau ngày hiện tại theo giờ Việt Nam | `OUT_OF_RANGE` tại `from` |

Lỗi hạ tầng tạm thời trả 503, lỗi ngoài dự kiến trả 500. Admin hiển thị nhóm dữ liệu không tải được khi API lỗi.

### Triển khai và tính nhất quán

`InternalStatisticsController` đọc `Clock` một lần. `StatisticsPeriod` kiểm tra query trước khi gọi service, bỏ qua tham số ngoài hợp đồng và dùng thời điểm đọc chính xác đến microsecond. Mỗi GET dùng một transaction `REPEATABLE_READ` chỉ đọc. Không chia sẻ snapshot giữa hai request.

`InternalStatisticsRepository` dùng JDBC với tham số ràng buộc. API 33 tổng hợp vai trò theo từng tài khoản trước khi nối với `Users`, sau đó truy vấn số đăng ký mới riêng. API 34 dùng một truy vấn tổng hợp đơn. Cả hai lọc trực tiếp timestamp theo kỳ và đến hết thời điểm đọc, nhóm bằng `date_trunc` theo giờ Việt Nam và cắt tuần đầu tại đầu tháng. Java tạo đủ khoảng rồi ghép kết quả, tính tổng và tỷ lệ. [Kiểm thử](../guides/development.md#admin-read-tests)

### Mốc thời gian và khoảng chưa diễn ra (P04–P05)

Trả đầy đủ các khoảng theo thứ tự thời gian. Với `DAY`, `WEEK` và `MONTH`, `series[].from` và `series[].to` là ngày `YYYY-MM-DD` theo giờ Việt Nam, tính cả hai ngày. Với `HOUR`, hai mốc là datetime ISO 8601 UTC, tính theo `[from, to)`. Ví dụ, 08:00–09:00 giờ Việt Nam ngày 16/12/2026 tương ứng `[2026-12-16T01:00:00Z, 2026-12-16T02:00:00Z)`. Tài khoản tạo đúng 09:00 thuộc giờ kế tiếp.

Mỗi phần tử `series` luôn có `isFuture` kiểu boolean, không nhận `null`. Giữ nguyên hai mốc của khoảng đang diễn ra. Tính tổng theo kỳ bằng cách cộng các giá trị khác `null` của từng chỉ số.

| Trạng thái khoảng tại thời điểm đọc | `isFuture` | API 33 · `newUsers` | API 34 · `revenue`, `successfulOrders` |
| --- | --- | --- | --- |
| Đã kết thúc | `false` | Số đăng ký cả khoảng | Doanh thu và số đơn cả khoảng |
| Đang diễn ra, kể cả đúng mốc bắt đầu | `false` | Số đăng ký đến thời điểm đọc | Doanh thu và số đơn đến thời điểm đọc |
| Đã bắt đầu nhưng chưa có dữ liệu | `false` | `0` | `"0"`, `0` |
| Chưa bắt đầu | `true` | `null` | `null`, `null` |

Ví dụ trích ba phần tử liên tiếp của `series` API 33 khi xem ngày 16/12/2026 lúc 08:30 giờ Việt Nam. Giờ 07:00 không có đăng ký, giờ 08:00 đang diễn ra và giờ 09:00 chưa bắt đầu.

```json
[
  {"from": "2026-12-16T00:00:00Z", "to": "2026-12-16T01:00:00Z", "newUsers": 0, "isFuture": false},
  {"from": "2026-12-16T01:00:00Z", "to": "2026-12-16T02:00:00Z", "newUsers": 5, "isFuture": false},
  {"from": "2026-12-16T02:00:00Z", "to": "2026-12-16T03:00:00Z", "newUsers": null, "isFuture": true}
]
```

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
| `membership.vipPercentage` | Số JSON bắt buộc, không kèm `%`. Trả `0` khi `totalReaders = 0` (P06). Khi có độc giả, tính `100 × vipActive / totalReaders` bằng `BigDecimal` và làm tròn một lần ở kết quả cuối đến hai chữ số thập phân theo `RoundingMode.HALF_UP` (P07). |

Ví dụ, 2 độc giả VIP trong 3 độc giả cho kết quả `66.67`. Với 1 VIP trong 32 độc giả, `3.125` làm tròn thành `3.13`. Admin định dạng số để hiển thị. Khi cần phân biệt chưa có độc giả và chưa có VIP, kiểm tra `totalReaders`.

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
      {"from": "2026-11-01", "to": "2026-11-01", "newUsers": 5, "isFuture": false},
      {"from": "2026-11-02", "to": "2026-11-08", "newUsers": 30, "isFuture": false},
      {"from": "2026-11-09", "to": "2026-11-15", "newUsers": 25, "isFuture": false},
      {"from": "2026-11-16", "to": "2026-11-22", "newUsers": 32, "isFuture": false},
      {"from": "2026-11-23", "to": "2026-11-29", "newUsers": 28, "isFuture": false},
      {"from": "2026-11-30", "to": "2026-11-30", "newUsers": 0, "isFuture": false}
    ]
  }
}
```

Trong ví dụ, 780 độc giả FREE đã gồm 35 người hết hạn VIP. Tổng độc giả là 780 + 200 = 980. Tổng theo vai trò là 1.003 lượt vì có người giữ nhiều vai trò.

<a id="internal-membership-revenue"></a>

## GET /api/v1/internal/stats/membership-revenue

Lọc [`MembershipPurchases`](user-membership-purchases.md) theo `Status = SUCCEEDED` và `AppliedAt` trong kỳ. Mỗi đơn mua hoặc gia hạn đóng góp một lần vào `successfulOrders` và cộng `Price` đã lưu trên đơn vào `totalRevenue`. Tính từng khoảng của `series` theo cùng quy tắc.

`AppliedAt` là lúc hệ thống áp dụng VIP. Nếu IPN hợp lệ đến muộn, doanh thu thuộc kỳ áp dụng, kể cả khi ngày tạo đơn và ngày thanh toán ở kỳ trước. Giá gói hiện tại ở Admin và hạn VIP hiện tại của người mua không làm thay đổi doanh thu cũ.

`currency` là `VND`. Trả số tiền bằng chuỗi số nguyên theo đơn vị đồng, trừ `series[].revenue` bằng `null` khi `isFuture = true`. `revenueByTier.FREE` bằng `"0"`, `revenueByTier.VIP` bằng tổng doanh thu trong phạm vi hiện tại. Loại trừ nạp ví, giữ/hoàn/khấu trừ cọc, thao tác chỉnh hạng thủ công và mọi đơn chưa thành công.

Ví dụ một phần tử của `series` khi xem tuần 14–20/12/2026 vào ngày 16/12/2026 với `granularity=DAY`.

```json
{"from": "2026-12-17", "to": "2026-12-17", "revenue": null, "successfulOrders": null, "isFuture": true}
```

Ví dụ phản hồi đầy đủ cho tháng 11/2026 đã kết thúc, cùng kỳ với ví dụ API 33.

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
      {"from": "2026-11-01", "to": "2026-11-01", "revenue": "500000", "successfulOrders": 10, "isFuture": false},
      {"from": "2026-11-02", "to": "2026-11-08", "revenue": "3000000", "successfulOrders": 60, "isFuture": false},
      {"from": "2026-11-09", "to": "2026-11-15", "revenue": "4000000", "successfulOrders": 80, "isFuture": false},
      {"from": "2026-11-16", "to": "2026-11-22", "revenue": "3500000", "successfulOrders": 70, "isFuture": false},
      {"from": "2026-11-23", "to": "2026-11-29", "revenue": "4000000", "successfulOrders": 80, "isFuture": false},
      {"from": "2026-11-30", "to": "2026-11-30", "revenue": "0", "successfulOrders": 0, "isFuture": false}
    ]
  }
}
```
