# Quyết định đã xác nhận

Nguồn: chủ dự án xác nhận ngày 2026-10-17, mở rộng phạm vi ngày 2026-10-19 và xác nhận bổ sung theo ngày ghi tại từng mục. Biên tập, liên kết lại ngày 2026-10-24; bổ sung Q13, schema JSON và HTTP/lỗi của Q09 ngày 2026-10-25, hợp đồng ba API phiên ngày 2026-10-26; chốt Q03/Q06/Q10, lỗi tích hợp Q09 và user access token Q14 ngày 2026-10-31. Ban đầu hoãn cấu hình JWT để nghiên cứu, sau đó chốt riêng Q14; Q03/Q11a sau đó được chốt theo [Internal API Key](#internal-api-key) và [triển khai phía User](#internal-api-key-runtime). Đây là nơi duy trì đầy đủ chính sách đã chốt, chưa phải hành vi đang chạy. Tra cứu HTTP tại [bản đồ API](../api/README.md), hiện trạng tại [mục lục docs](../README.md#trạng-thái-và-nguồn-sự-thật).

<a id="project-db-v12"></a>

## Xác nhận V12 trên UserDB_DEV · 2026-12-22

Đã đối chiếu trực tiếp bằng truy vấn chỉ đọc trên schema `public` của `UserDB_DEV`. Flyway ghi nhận đủ 12 migration thành công từ V1 đến V12. Bản ghi `V12__add_deleted_user_status.sql` có `success = true` và `installed_on = 2026-12-22 09:03:55.980901`.

Ràng buộc `CK_Users_Status` trên `Users.Status` đã được xác thực và chấp nhận `ACTIVE`, `BANNED`, `DELETED`. Database vẫn có 12 bảng nghiệp vụ. Giữ nguyên V1–V12. Xem [mô hình dữ liệu](../design/data-model.md#user-status-v12) và [điều kiện xóa mềm](../api/internal-integration.md#soft-delete).

<a id="soft-delete-vip"></a>

## Xóa mềm và mã gói VIP · 2026-12-21

Chủ dự án duyệt mở rộng [PATCH trạng thái](../api/internal-integration.md#soft-delete). `DELETED` là trạng thái cuối, cấm xóa mọi ADMIN. Giữ định danh và lịch sử. Không xóa khi còn tiền, cọc, đơn chờ hoặc VIP hiệu lực. Admin kiểm tra phiếu mượn. User trả `id` và `status`. Giữ GET theo ID và số dư cho đối soát, loại tài khoản đã xóa khỏi danh sách và thống kê user, bảo toàn doanh thu. [V12](../design/data-model.md#user-status-v12) mở rộng CHECK và [đã áp dụng ngày 22/12](#project-db-v12). Quyết định này thay giới hạn hai trạng thái trước đây. Quản lý role vẫn ngoài phạm vi.

[Hợp đồng VIP](../api/user-membership-purchases.md) thay phần tra gói P01 ngày 08/12. Đơn mới dùng `packageId` bằng `VIP`. Admin cung cấp `GET /api/v1/admin/packages/VIP` qua HTTPS. Giá 0 tương ứng ngừng bán. Đơn cũ vẫn đọc, replay đúng mã và nhận IPN như trước.

Các câu ghi “chưa triển khai”, “chỉ cập nhật docs” hoặc số lượng API/bảng trong từng quyết định mô tả **thời điểm xác nhận tương ứng**. Giữ nguyên nội dung lịch sử; tra cứu tiến độ hiện hành tại [docs/README.md](../README.md) và [bản đồ API](../api/README.md), kết quả kiểm thử tại [hướng dẫn phát triển](../guides/development.md#kiểm-thử-hiện-có).

<a id="internal-api-key-runtime"></a>

## Triển khai Internal API Key — D01–D05 ngày 2026-12-21

Chủ dự án đã duyệt kế hoạch triển khai [Q03/Q11a](#internal-api-key) và [Q09](#internal-key-errors) cho User Service. Đã áp dụng [ma trận quyền](../api/internal-integration.md#internal-key-access) trên 11 API nội bộ và khóa chiều User → Admin cho API lấy gói VIP.

| Mã | Quyết định |
| --- | --- |
| D01 | Mỗi chiều dùng 32 byte ngẫu nhiên riêng, biểu diễn bằng đúng 64 ký tự Hex trong cấu hình và header `X-Internal-Api-Key`. User chấp nhận `0–9`, `a–f`, `A–F` và so sánh 32 byte sau giải mã. |
| D02 | Bốn khóa chiều vào bắt buộc khi khởi động. Nếu khai báo `ADMIN_SERVICE_BASE_URL`, bắt buộc có `USER_TO_ADMIN_KEY`. Khi chưa khai báo URL, lấy gói mới trả 503. Từ chối khóa sai định dạng hoặc trùng giữa các chiều. |
| D03 | Proxy nội bộ cùng máy kết thúc TLS 1.2 trở lên. User chỉ gửi khóa lấy gói VIP qua HTTPS, xác minh chứng thư và hostname, không theo redirect. |
| D04 | Với path ngoài bảng dưới `/api/v1/internal/**`, thiếu/sai khóa trả 401, có khóa hợp lệ trả 403. Với path đã đăng ký nhưng method không hỗ trợ, trả 405 và `Allow`. |
| D05 | Khi triển khai sau proxy, đặt `SERVER_ADDRESS=127.0.0.1` để chặn truy cập từ xa trực tiếp vào backend. Giữ cách chạy local mặc định. |

**Điều chỉnh D01 ngày 2026-12-21.** Chủ dự án chọn Hex theo hướng dẫn tạo khóa tại mục 10.1 của `LibHub_Co_che_xac_thuc.docx`. Quyết định này thay định dạng Base64 ban đầu cho Internal API Key, gồm cả chiều User → Admin. Các khóa HMAC cho OTP và đăng ký Google giữ nguyên định dạng.

[Bàn giao khóa và triển khai](../guides/local-development.md#internal-key-setup) · [Kiểm thử](../guides/development.md#internal-key-tests). Gateway và các service khác cần thực hiện phần tích hợp tại hệ thống tương ứng.

<a id="internal-api-key"></a>

## Xác thực và phân quyền LibHub — chốt ngày 2026-12-20

Chủ dự án yêu cầu áp dụng các quyết định trong `LibHub_Co_che_xac_thuc.docx` (mục 1–10) vào tài liệu. **Q03 và Q11a chuyển sang Internal API Key.** Quyết định này thay phương án Service JWT, yêu cầu không dùng API Key ngày 2026-11-10 và phần lỗi xác thực service cũ của Q09. Các mục cũ bên dưới giữ nguyên để truy vết. Không còn cần chọn bên phát, thuật toán, claim, TTL hay khóa cho Service JWT.

- **Người dùng (Q04/Q14).** User Service là bên duy nhất ký JWT RS256. Giữ cặp khóa, claims, thời hạn, phiên, rotation và thu hồi hiện có. Đọc roles hiện tại từ UserDB. Gateway chuyển tiếp JWT gốc sau kiểm tra quyền theo tuyến. Borrow, Book và Admin tự xác minh lại JWT, gọi introspection bằng khóa riêng và kiểm tra quyền nghiệp vụ cùng quyền sở hữu. User kiểm tra phiên trong nội bộ. Không cache kết quả active.
- **Service (Q03/Q11a).** Bên cung cấp API cấp khóa ngẫu nhiên 256 bit riêng cho từng chiều gọi. Bên gọi gửi `X-Internal-Api-Key`. Bên nhận xác định service, giới hạn HTTP method và path, mặc định từ chối. Gateway, Borrow, Book và Admin được gọi introspection. Hai PATCH quản trị vẫn yêu cầu thêm JWT của actor trong `X-Admin-Access-Token` và kiểm tra lại sau khóa. [Bảng quyền](../api/internal-integration.md#internal-key-access)
- **Lỗi (Q09).** Thiếu hoặc sai khóa trả 401, khóa hợp lệ thiếu quyền trả 403, kể cả tại introspection. Phụ thuộc xác thực tạm thời không khả dụng trả 503. Giữ JSON riêng của introspection, trong đó token người dùng không hợp lệ trả 200 với `active: false`. [HTTP/lỗi](../api/http-errors.md#introspection-errors) · [P01–P05 đã chốt](#internal-key-errors)
- **Triển khai.** Dùng TLS 1.2 trở lên, hạn chế truy cập trực tiếp và giữ bí mật ngoài mã nguồn. [Kiến trúc](../design/architecture.md#luồng-tích-hợp-mục-tiêu) · [Bàn giao khóa](../guides/local-development.md#internal-key-setup)

**Trạng thái khi chốt.** 34 API đã có nghiệp vụ. Xác thực service bằng API Key chưa triển khai. Runtime vẫn tin tưởng service gọi, kiểm tra user, phiên và actor theo từng API. Đợt này chỉ cập nhật hợp đồng và tài liệu.

<a id="internal-key-errors"></a>

## Q09 — Xử lý lỗi Internal API Key, chốt P01–P05 ngày 2026-12-20

Chủ dự án đã duyệt cả năm quyết định bổ sung cho [phương án xác thực LibHub](#internal-api-key). Phần lỗi API Key của Q09 đã đóng. Hợp đồng dưới đây áp dụng khi bổ sung xác thực service. Runtime hiện vẫn tin tưởng service gọi.

| Mã | Quyết định |
| --- | --- |
| P01 | [10 API nội bộ dùng envelope](../api/http-errors.md#internal-key-errors) phân biệt thiếu khóa với khóa sai, rỗng hoặc lặp. Bổ sung duy nhất `INTERNAL_API_KEY_INVALID` vào danh mục lỗi của hợp đồng. Giữ các mã của actor Admin. |
| P02 | [Introspection](../api/http-errors.md#introspection-errors) dùng JSON riêng. Lỗi khóa trả 401 `invalid_client`, thiếu quyền trả 403 `insufficient_scope`. Với request hợp lệ, token người dùng mất hiệu lực trả 200 và `active: false`. |
| P03 | [Header xác thực](../api/http-errors.md#internal-key-errors) phân biệt 401 do khóa service với 401 do JWT người dùng hoặc actor. Không gửi `WWW-Authenticate` cho 403, 503. |
| P04 | [Thứ tự kiểm tra](../api/internal-integration.md#internal-key-order) trên đúng API nội bộ là khóa → quyền theo method/path → actor nếu cần → validation → nghiệp vụ. Trả lỗi đầu tiên. |
| P05 | [Gateway và service gọi introspection](../api/sessions.md#introspection-caller-errors) trả 503 cho frontend khi xác thực service thất bại, introspection lỗi 500/503 hoặc timeout. Giữ phiên client. Chỉ xử lý 401 do token người dùng theo luồng xác thực người dùng. |

Không ghi khóa, JWT, hash hoặc secret vào log. Các lựa chọn mã lỗi và scheme `ApiKey` là quy ước của LibHub. Không thay đổi JWT người dùng, nghiệp vụ, endpoint hoặc schema DB.

<a id="admin-statistics-decisions"></a>

## Thống kê cho Admin — chốt P01–P07 ngày 2026-12-16

Chủ dự án xác nhận các quy tắc bổ sung cho [thiết kế ngày 2026-12-14](#admin-read-apis). P01–P05 dùng chung cho [API 33 và 34](../api/internal-statistics.md#statistics-period). P06–P07 chỉ áp dụng cho [tỷ lệ VIP của API 33](../api/internal-statistics.md#internal-user-statistics).

| Mã | Quyết định |
| --- | --- |
| P01 | Bắt buộc truyền đủ `from`, `to`, `granularity`. Thiếu tham số trả HTTP 400 `VALIDATION_ERROR` với mã con `REQUIRED` tại trường thiếu. |
| P02 | Mỗi request chọn đúng một kỳ theo giờ Việt Nam. `HOUR` cho một ngày, `DAY` cho một tuần thứ Hai–Chủ Nhật, `WEEK` cho một tháng dương lịch, `MONTH` cho một năm dương lịch. Khoảng ngày không khớp kỳ trả 400 `VALIDATION_ERROR` với mã con `INVALID_VALUE`. |
| P03 | Nếu `from` sau ngày hiện tại tại `Asia/Ho_Chi_Minh`, trả 400 `VALIDATION_ERROR` với mã con `OUT_OF_RANGE` tại `from`. Chấp nhận kỳ hiện tại có `to` ở tương lai và chỉ tính đến thời điểm đọc. |
| P04 | Với `HOUR`, trả mốc `from`, `to` trong `series` dưới dạng ISO 8601 UTC, lấy cả đầu và loại cuối khoảng. Ba mức còn lại dùng ngày `YYYY-MM-DD` theo giờ Việt Nam, tính cả hai ngày. |
| P05 | Trả đủ các khoảng theo thứ tự thời gian. Mỗi phần tử có `isFuture` kiểu boolean bắt buộc. Khoảng chưa bắt đầu trả `true` và các chỉ số bằng `null`. Khoảng đã bắt đầu trả `false`, giữ nguyên ranh giới và trả 0 nếu chưa có dữ liệu (tiền là `"0"`). Tổng theo kỳ chỉ cộng các giá trị khác `null`. |
| P06 | `membership.vipPercentage` bằng `0` khi `totalReaders = 0`. |
| P07 | Khi có độc giả, tính `100 × vipActive / totalReaders` bằng `BigDecimal`, làm tròn kết quả đến hai chữ số thập phân theo `RoundingMode.HALF_UP`. Trả số JSON, không gắn ký hiệu phần trăm. |

Hai API vẫn là `DESIGN_ONLY`. Đợt này chỉ cập nhật tài liệu. [Kế hoạch kiểm thử](../guides/development.md#admin-read-tests)

Bổ sung khi duyệt triển khai ngày 2026-12-16. Chủ dự án xác nhận `from > to` và khoảng không khớp kỳ cùng trả `INVALID_VALUE` tại `to`. Ngày rỗng trả `INVALID_FORMAT`. `granularity` rỗng và tham số bắt buộc bị lặp trả `INVALID_VALUE` tại trường tương ứng. [Hai API đã triển khai](../api/internal-statistics.md).

<a id="admin-user-search"></a>

## Tìm kiếm tài khoản cho Admin — chốt P01–P04 ngày 2026-12-16

Chủ dự án xác nhận cách xử lý `keyword` của [GET /api/v1/internal/users](../api/internal-user-management.md#internal-user-list) (API 32). Các quy tắc này bổ sung cho [thiết kế ngày 2026-12-14](#admin-read-apis).

| Mã | Quyết định |
| --- | --- |
| P01 | Tìm theo chuỗi con. Tài khoản khớp khi ít nhất một trong ba trường `userName`, `email`, `fullName` chứa từ khóa. |
| P02 | Dùng `strip()` để bỏ khoảng trắng ở hai đầu, giữ khoảng trắng bên trong. Nếu thiếu `keyword` hoặc kết quả rỗng, bỏ qua bộ lọc từ khóa và vẫn áp dụng các điều kiện còn lại. |
| P03 | So sánh cả từ khóa và dữ liệu trên ba trường mà không phân biệt hoa thường hoặc dấu tiếng Việt. Ví dụ, `dang van` khớp `Đặng Văn An`. Giữ nguyên dữ liệu khi trả về. |
| P04 | Tìm ký tự đặc biệt theo nghĩa đen. Ký tự `%` và `_` trong từ khóa không có tác dụng đại diện cho ký tự khác. |

API 32 vẫn là `DESIGN_ONLY`. Quyết định này chỉ chốt hành vi tìm kiếm, chưa chọn cách triển khai trong PostgreSQL.

<a id="admin-read-apis"></a>

## Ba API GET nội bộ cho Admin Service — chốt ngày 2026-12-14

Chủ dự án chỉ duyệt ba API đọc trong đề xuất quản trị. [Bản đồ API](../api/README.md#admin-reads) có **34 operation theo thiết kế**, gồm 31 `IMPLEMENTED` và 3 `DESIGN_ONLY`. Đợt này cập nhật tài liệu. Backend, OpenAPI runtime và Flyway V1–V11 giữ nguyên.

| Thứ tự | Nội dung đã chốt |
| --- | --- |
| 32 · FR-14 / US-14 | [Danh sách tài khoản](../api/internal-user-management.md#internal-user-list) tìm theo tên đăng nhập, email, họ tên không phân biệt hoa thường, lọc hạng hiệu lực, sắp xếp `CreatedAt DESC, Id DESC`. Dùng `page` và `size` (0 và 20, tối đa 100), cùng snapshot `REPEATABLE_READ` chỉ đọc cho tổng và trang. |
| 33 · FR-16 / US-16 | [Thống kê người dùng và hội viên](../api/internal-statistics.md#internal-user-statistics) tách số liệu hiện tại khỏi số tài khoản mới theo `CreatedAt` trong kỳ. Một user có thể có nhiều vai trò. VIP hết hạn thuộc FREE hiệu lực. |
| 34 · FR-16 / US-16 | [Doanh thu VIP](../api/internal-statistics.md#internal-membership-revenue) cộng giá lưu trên đơn mua/gia hạn `SUCCEEDED` theo `AppliedAt`. Trả tiền VND dạng chuỗi, loại trừ ví cọc và chỉnh hạng thủ công. |

Hai báo cáo dùng chung [quy tắc thời gian](../api/internal-statistics.md#statistics-period) theo giờ Việt Nam. Giữ [lộ trình Service JWT](#deferred-service-auth) và [phạm vi truy cập nội bộ](../api/internal-integration.md#admin-read-access). Dùng bảng hiện có, chỉ cân nhắc index mới sau khi đo hiệu năng. Giữ nguyên chín User Story của User & Wallet trong hồ sơ LibHub.

**Loại `PATCH /api/v1/internal/users/{id}/role` khỏi phạm vi.** Không thêm API thay thế, không đổi mô hình nhiều role hay cơ chế thu hồi phiên. Quyết định này thay đề xuất bốn API trong hồ sơ nguồn. Tại thời điểm đó chưa duyệt xóa mềm. [Quyết định 21/12](#soft-delete-vip) bổ sung `DELETED`. Hai PATCH trạng thái và hội viên hiện có giữ nguyên hợp đồng. [Các quyết định bổ sung ngày 2026-12-16](open-decisions.md#admin-read-details)

<a id="book-service-reading"></a>

## Book Service phụ trách đọc sách điện tử — chốt ngày 2026-12-13

Chủ dự án xác nhận nhóm tích hợp chức năng đọc sách điện tử vào **Book Service**. Tên E-Reading trong [thiết kế hội viên ban đầu](#internal-membership-decision) chỉ chức năng này. Nhóm không triển khai một service riêng cho E-Reading.

Book Service gọi [GET /api/v1/internal/users/{id}](../api/internal-membership.md#internal-membership-get) để lấy trạng thái tài khoản và hạng hội viên hiệu lực, rồi đối chiếu với `AccessLevel` của sách để quyết định quyền đọc toàn bộ hoặc đọc thử. [Phạm vi tra cứu số dư ví](#internal-wallet-callers) vẫn chỉ gồm Admin Service và Borrow Service. [Quyền của Book Service khi triển khai Service JWT](open-decisions.md#internal-membership-pending) còn chờ xác nhận.

<a id="internal-wallet-callers"></a>

## Admin và Borrow dùng chung API tra cứu số dư ví — chốt ngày 2026-12-13

Chủ dự án xác nhận **Admin Service và Borrow Service** cùng sử dụng [GET /api/v1/internal/users/{id}/wallet](../api/internal-membership.md#internal-admin-wallet-get). Quyết định này mở rộng phạm vi bên gọi của [hợp đồng ngày 2026-12-05](#internal-admin-wallet-read). Giữ nguyên hai trường `availableBalance` và `heldBalance`, các mã phản hồi và tổng số 31 API.

[GET user nội bộ](../api/internal-membership.md#internal-membership-get) tiếp tục phục vụ Borrow, E-Reading và Admin, không kèm số dư ví. E-Reading nằm ngoài phạm vi đọc ví. Khi triển khai Service JWT, quyền đọc ví sẽ dành cho Admin và Borrow. [Tên quyền và cấu hình xác thực](open-decisions.md#internal-membership-pending) còn chờ chốt. Giai đoạn hiện tại vẫn [mặc định tin tưởng service gọi](#deferred-service-auth).

<a id="session-cleanup"></a>

## Dọn phiên và refresh token định kỳ — Q15 và P01–P09 chốt ngày 2026-12-12

**Đã xác nhận, chưa triển khai.** Chủ dự án chấp nhận P01–P09, giữ [chính sách refresh token ngày 2026-10-20](#refresh-retention) và chốt thời gian lưu `UserSessions` tại Q15.

Tính cả hai mốc từ cùng thời điểm kết thúc phiên `endedAt`. Nếu `RevokedAt` là null, dùng `ExpiresAt`. Nếu đã thu hồi, dùng `min(RevokedAt, ExpiresAt)`. Dữ liệu đủ điều kiện dọn ngay khi chạm mốc và được xóa trong lượt xử lý đủ điều kiện tiếp theo. Thời gian lưu sau khi kết thúc độc lập với [hạn phiên tuyệt đối 30 ngày kể từ khi đăng nhập](#session-lifetime).

| Mã | Quyết định |
| --- | --- |
| P01 | Giữ toàn bộ `RefreshTokens` và liên kết rotation của phiên đến `endedAt + 7 ngày`. Xóa cả chuỗi trong cùng transaction, kể cả token cũ đã hết hạn hoặc thu hồi. |
| P02 (Q15) | Giữ bản ghi `UserSessions` đến `endedAt + 30 ngày`. Chỉ xóa khi không còn refresh token tham chiếu. |
| P03 | Chạy hằng ngày lúc 03:00, múi giờ `Asia/Ho_Chi_Minh`. Nếu ứng dụng dừng vào giờ chạy, lượt kế tiếp xử lý cả dữ liệu tồn đọng. |
| P04 | Tối đa 100 **phiên** mỗi lô. Mỗi lô có transaction riêng. Xử lý tiếp đến khi không còn phiên đủ điều kiện có thể khóa. |
| P05 | Dùng Spring `@Scheduled` và PostgreSQL, isolation `READ_COMMITTED`, phối hợp khóa user và `FOR UPDATE SKIP LOCKED` giữa các instance. |
| P06 | Giữ Flyway V1–V11, chưa tạo V12. Đo hiệu năng truy vấn trên DB thử nghiệm trước khi cân nhắc thêm index. |
| P07 | Dọn token trước, rồi dọn phiên. Phiên còn hiệu lực luôn được giữ cùng toàn bộ lịch sử token. |
| P08 | Chỉ dọn `RefreshTokens` và `UserSessions`. Access token không lưu trong DB. Không thêm bảng, Redis, Quartz, JWT blacklist hay API dọn thủ công. |
| P09 | Lỗi thì rollback lô đang xử lý, giữ các lô đã commit, ghi log và thử lại ở lượt chạy theo lịch tiếp theo. Chỉ ghi số liệu tổng hợp và loại lỗi, không ghi token, hash hoặc dữ liệu cá nhân. |

Ví dụ, phiên tạo lúc 09:00 ngày 01/12/2026 và thu hồi lúc 09:00 ngày 10/12/2026 theo giờ Việt Nam. Token đủ điều kiện xóa lúc 09:00 ngày 17/12/2026, phiên lúc 09:00 ngày 09/01/2027. Nếu tác vụ chạy đều và khóa được dữ liệu, hai lượt xóa tương ứng diễn ra lúc 03:00 ngày 18/12/2026 và 10/01/2027.

[Transaction và thiết kế tác vụ](../design/requirements.md#session-cleanup) · [Hành vi API sau khi dọn](../api/sessions.md#lưu-giữ-refresh-token-đã-chốt) · [Kế hoạch kiểm thử](../guides/development.md#session-cleanup-tests)

<a id="project-db-v10-v11"></a>

## Xác nhận DB dự án đã áp dụng V10 và V11 — ngày 2026-12-09

Chủ dự án xác nhận đã áp dụng [V10](../design/data-model.md#wallet-topup-v10-design) và [V11](../design/data-model.md#membership-purchase-v11-design) vào DB dự án, đưa schema lên Flyway V1–V11 với 12 bảng nghiệp vụ. Ngày 2026-12-09 là ngày xác nhận. Tại thời điểm xác nhận, hai API VIP và chuyển đổi IPN chung còn ở giai đoạn thiết kế. Đợt triển khai API sau đó được ghi tại [changelog](../changelog.md#moc-trien-khai).

<a id="membership-purchase-v11-implementation"></a>

## Triển khai migration V11 — ngày 2026-12-08

Sau khi chốt P01–P05 và điều chỉnh IPN chung thay endpoint cũ, chủ dự án yêu cầu triển khai V11 theo thiết kế. Đã tạo [V11__extend_membership_purchases_for_sandbox.sql](../../backend/src/main/resources/db/migration/V11__extend_membership_purchases_for_sandbox.sql), thêm kiểm thử migration và đồng bộ docs. Không sửa V1–V10; phạm vi chỉ SQL/kiểm thử, không triển khai API VIP/IPN chung hoặc áp dụng DB dự án.

- Thêm IdempotencyKey UUID, ExpiresAt TIMESTAMPTZ, PaymentUrl TEXT: NOT NULL, không default. UNIQUE (UserId, IdempotencyKey), CHECK hạn sau CreatedAt/URL không trắng, năm trạng thái và index PENDING (ExpiresAt, Id).
- Giữ ràng buộc V9 về gói/giá/số ngày/nguồn/mã thanh toán/AppliedAt. Không đặt AppliedAt <= ExpiresAt; TTL 15 phút và xác minh thanh toán thuộc backend sau này.
- Khóa MembershipPurchases ACCESS EXCLUSIVE trước guard/DDL, dừng nếu có bất kỳ đơn nào; không xóa hoặc backfill giả. Chạy bằng transaction Flyway. Các bảng khác được phép có dữ liệu khi đã ở V10.
- Nhóm MembershipPurchaseMigrationTests đạt 3 ca; toàn bộ suite đạt **371 test**, 0 lỗi/0 bỏ qua trên PostgreSQL 18.4 tạm biệt lập với Flyway V1–V11: nâng từ V10 có dữ liệu user/ví/cọc/ledger/yêu cầu nạp/phiên/token, kiểm tra constraint và index; chặn đơn PENDING/SUCCEEDED, giữ dữ liệu/schema/Flyway history ở V10 khi rollback. [Kết quả kiểm thử](../guides/development.md#kết-quả-kiểm-thử-mới-nhất).

V11 có SQL trong repo, chưa áp dụng DB dự án; V10 cũng chưa được xác nhận áp dụng DB dự án. Vẫn 12 bảng nghiệp vụ, runtime 29 operation với IPN cũ và thiết kế đích 31 API. Các câu “chưa có SQL” trong mốc chốt trước bên dưới giữ lịch sử tại thời điểm tương ứng.

<a id="membership-purchase-contract-decision"></a>

## Hợp đồng mua/gia hạn VIP — chốt P01–P05 ngày 2026-12-08

**Điều chỉnh tiếp cùng ngày:** phần P02 giữ hai endpoint và tổng 32 API bên dưới đã được thay bằng [quyết định một endpoint IPN chung](#vnpay-single-ipn-decision). Giữ nguyên nội dung lần chấp nhận ban đầu để truy vết; hợp đồng hiện hành dùng endpoint chung thay path nạp ví, tổng đích 31 API.

Chủ dự án chấp nhận toàn bộ đề xuất sau khi đối chiếu docs với V9, code hội viên và nạp VNPAY. Giữ luồng lõi ngày 2026-11-29. Lần này ghi nhận quyết định và đồng bộ docs/OpenAPI thiết kế; chưa yêu cầu code nghiệp vụ, tạo/chạy V11, áp dụng migration vào DB dự án hoặc thử thanh toán VIP. [Hợp đồng đầy đủ](../api/user-membership-purchases.md)

| ID | Quyết định đã xác nhận |
| --- | --- |
| P01 | Admin cung cấp GET /api/v1/internal/membership-packages/{packageId}; packageId HTTP là string. Envelope chung, data có packageId, price (chuỗi số nguyên VND dương), durationDays (int32 dương), active (boolean), tất cả không null. User Service lưu giá/ngày vào đơn. Gói thiếu dùng 404 MEMBERSHIP_PACKAGE_NOT_FOUND; ngừng bán dùng 409 MEMBERSHIP_PACKAGE_UNAVAILABLE; Admin timeout/lỗi/dữ liệu sai dùng 503 SERVICE_UNAVAILABLE trước tạo đơn. Gọi Admin ngoài transaction ghi với timeout hữu hạn; IPN không gọi lại Admin. Hợp đồng đã chấp nhận không xác nhận phía Admin đã có implementation. |
| P02 | VIP dùng VNPAY Sandbox/thẻ test NCB, cùng merchant và cấu hình secret/Return URL hiện có. Tham chiếu MP + UUID bỏ gạch nối, nội dung Mua VIP <UUID bỏ gạch nối>; giữ WT/Nap vi cho nạp ví. Thêm GET /api/v1/payments/vnpay/ipn chung, xác minh chữ ký trước phân luồng WT/MP; giữ endpoint nạp hiện có chỉ xử lý WT. Khóa chung theo nguồn/mã giao dịch, kiểm tra cả hai luồng để không dùng cùng thanh toán cho ví và VIP. Tổng thiết kế tăng từ 31 lên 32 API; endpoint lấy gói thuộc Admin, không tính vào User Service. |
| P03 | Hai API VIP dùng Bearer/user ACTIVE/phiên hợp lệ; POST yêu cầu thêm READER, cho phép nhiều role, không dùng số dư ví cọc. POST chỉ nhận packageId, bắt buộc Idempotency-Key UUID theo user/luồng VIP. Tạo mới 201 MEMBERSHIP_PURCHASE_CREATE_SUCCESS, gửi lại cùng user/key/packageId trả 200 cùng mã/đơn hiện tại, khác packageId dùng 409 IDEMPOTENCY_CONFLICT. Replay không gọi Admin/lấy giá mới/sinh URL hoặc gia hạn. GET chỉ đọc, 200 MEMBERSHIP_PURCHASE_GET_SUCCESS; thiếu/khác chủ đều 404 MEMBERSHIP_PURCHASE_NOT_FOUND. Data chung đủ purchaseId/packageId/price/durationDays/status/payment/appliedAt; chỉ payment và appliedAt nhận null, payment có provider/paymentUrl/expiresAt khi còn chờ và còn hạn. Mọi response no-store. |
| P04 | Hạn thanh toán 15 phút, năm trạng thái PENDING/SUCCEEDED/FAILED/CANCELLED/EXPIRED. Kế thừa ký/xác minh, paidAt, mapping kết quả/RspCode và ngoại lệ của demo nạp cho mục đích VIP: chỉ áp dụng một lần từ thanh toán trong hạn, thành công đến muộn có thể áp dụng từ trạng thái đã kết thúc; không hạ SUCCEEDED. EXPIRED nhận thất bại/hủy hợp lệ giữ EXPIRED/trả 00. User BANNED hoặc phiên hết hiệu lực sau tạo đơn vẫn nhận VIP từ IPN hợp lệ, không mở khóa/phục hồi phiên. Admin chỉnh hạng và IPN theo thứ tự khóa user: IPN sau có thể nâng lại VIP, Admin sau có thể hạ hạng. Tác vụ hết hạn 60 giây/100 đơn mỗi lượt/SKIP LOCKED. Đối soát thủ công và giới hạn log như demo nạp, chưa thêm kho bằng chứng bền vững hoặc hoàn tiền tự động. |
| P05 | VIP hết hạn giữ nguyên hạng/hạn đã lưu, GET tính FREE hiệu lực, không thêm tác vụ tự hạ hạng. Cho phép thiết kế V11 mở rộng MembershipPurchases với IdempotencyKey/ExpiresAt/PaymentUrl, UNIQUE user/key, CHECK hạn/URL/năm trạng thái và index PENDING; giữ ràng buộc thanh toán/AppliedAt V9. V11 khóa bảng, chỉ nâng khi bảng hoàn toàn rỗng; có dữ liệu thì dừng, không xóa/backfill giả. Chưa tạo SQL hoặc chạy migration, không sửa V1–V10. |

Runtime vẫn **29 IMPLEMENTED**, **3 DESIGN_ONLY** (hai API VIP và IPN chung), tổng **32 API**, **12 bảng nghiệp vụ**. V1–V9 đã áp dụng theo xác nhận trước, V10 chưa áp dụng DB dự án, V11 chỉ ở thiết kế. Còn phối hợp triển khai API Admin/base URL và môi trường sandbox trước thử xuyên suốt; không cần mở lại P01–P05. [Theo dõi tích hợp](open-decisions.md#membership-purchase-pending)

<a id="vnpay-single-ipn-decision"></a>

## Một endpoint IPN chung thay endpoint nạp ví — điều chỉnh tiếp ngày 2026-12-08

Sau khi chấp nhận P01–P05 VIP, chủ dự án yêu cầu chỉnh docs theo phương án gọn hơn: **thay endpoint cũ bằng endpoint chung**. Quyết định này thay riêng lựa chọn giữ hai endpoint và cách đếm 32 API ở P02; các yêu cầu còn lại của P01–P05, ký/xác minh thanh toán và nghiệp vụ WT/MP giữ nguyên.

- Thiết kế đích chỉ có `GET /api/v1/payments/vnpay/ipn`, xác minh chữ ký rồi phân luồng WT (nạp ví) hoặc MP (mua/gia hạn VIP).
- Khi triển khai chuyển đổi, bỏ `GET /api/v1/payments/vnpay/top-ups/ipn`, không giữ path cũ làm endpoint/alias tương thích thứ hai. Cập nhật code/security, OpenAPI runtime và cấu hình merchant/Gateway/proxy nếu có sang path chung trong đợt triển khai tương ứng.
- Thiết kế đích giữ **31 API**: hai API VIP là operation mới, IPN chung là đổi đường dẫn và mở rộng mục đích của operation IPN hiện có, không cộng thêm một API. OpenAPI thiết kế có ba operation DESIGN_ONLY vì bao gồm một replacement; metadata x-replaces liên kết nó với operation runtime cũ.
- Runtime hiện vẫn **29 operation IMPLEMENTED**, IPN ở path cũ và chỉ hỗ trợ WT. Bản đồ đích có 28 operation giữ nguyên path đã triển khai, hai API VIP mới và một IPN đổi path chưa triển khai. Không báo path chung là đã triển khai hoặc hai bản spec gộp cơ học thành 32 API.
- Lần này chỉ sửa docs/OpenAPI thiết kế; chưa sửa code hoặc cấu hình thanh toán, không tạo/chạy V11, không kiểm chứng bên ngoài đang phụ thuộc URL cũ. Khi triển khai cần rà soát/cập nhật các cấu hình đang dùng URL đó; không suy ra việc chưa thử sandbox là bằng chứng chưa có cấu hình.

[Bản đồ đích](../api/README.md#user-wallet-design) · [Hợp đồng IPN chung](../api/user-membership-purchases.md#membership-payment-ipn) · [Endpoint runtime hiện tại](../api/user-wallet-topups.md#wallet-topup-ipn)

<a id="wallet-topup-implementation"></a>

## Triển khai backend nạp tiền VNPAY Sandbox — ngày 2026-12-07

Sau khi chốt P01–P06, chủ dự án yêu cầu lập kế hoạch rồi triển khai toàn bộ ba API nạp, adapter tạo URL/xác minh IPN, tác vụ hết hạn, kiểm thử hợp đồng/rollback/idempotency/cạnh tranh và đồng bộ OpenAPI/docs. Chỉ dùng cấu hình giả lập/PostgreSQL kiểm thử biệt lập; không áp dụng migration vào DB dự án hoặc thử giao dịch sandbox thật.

- Bổ sung đã xác nhận khi lập kế hoạch: yêu cầu đã `EXPIRED` nhận IPN thất bại/hủy hợp lệ thì giữ `EXPIRED`, không cộng tiền và trả `RspCode=00`. Bằng chứng mâu thuẫn/lỗi xử lý vẫn dùng `99`.
- Ba API, adapter và tác vụ hết hạn đã triển khai theo D01–D12/P01–P06; tạo mới/gửi lại trả 201/200 sau commit, GET chỉ đọc. Gửi lại dùng yêu cầu đã lưu trước khi xét cấu hình/hạn mức hiện tại.
- IPN chỉ mở đúng path, chặn method khác GET trước nghiệp vụ. Điều phối ngoài transaction xác nhận sau commit, lỗi ghi/COMMIT rollback và trả `99`. Giữ thứ tự khóa nguồn/mã giao dịch → yêu cầu → ví và bất biến số dư/ledger.
- Toàn bộ **368 test đạt**, 0 lỗi/0 bỏ qua trên PostgreSQL 18.4 tạm biệt lập với Flyway V1–V10, RSA/merchant/secret/URL giả. Runtime **29/31 IMPLEMENTED**, còn hai API VIP `DESIGN_ONLY`. V1–V10 và 12 bảng giữ nguyên, V10 chưa áp dụng DB dự án.

[Implementation và giới hạn](../api/user-wallet-topups.md#implementation-và-kiểm-thử) · [Kết quả kiểm thử](../guides/development.md#kết-quả-kiểm-thử-mới-nhất). Các xác nhận cùng ngày bên dưới giữ hiện trạng tại thời điểm chốt trước khi yêu cầu code.

<a id="wallet-topup-adapter-decision"></a>

## Adapter/IPN VNPAY Sandbox — chốt P01–P06 ngày 2026-12-07

Chủ dự án đồng ý toàn bộ đề xuất P01–P06 sau khi rà soát adapter/IPN, gồm giới hạn đối soát thủ công và lưu bằng chứng của bản demo. Giữ D01–D12 và schema V10 hiện có. Lần này ghi nhận quyết định và đồng bộ tài liệu; chưa triển khai code, áp dụng migration hoặc thử giao dịch sandbox. [Hợp đồng chi tiết](../api/user-wallet-topups.md#wallet-topup-adapter)

| ID | Quyết định đã xác nhận |
| --- | --- |
| P01 | PAY 2.1.0/HMAC-SHA512; `vnp_TxnRef` là `WT` + UUID bỏ dấu gạch nối, `vnp_OrderInfo` là `Nap vi <UUID bỏ dấu gạch nối>`. Dùng `pay`, `VND`, `other`, `vn`, `VNBANK` để người dùng chọn NCB tại cổng. Số tiền nhân 100 bằng số nguyên có kiểm tra, Return URL cố định theo môi trường. Từ chối tham số lặp/encoding hỏng; ký toàn bộ `vnp_*` trừ `vnp_SecureHash`/`vnp_SecureHashType`, sắp tên tăng dần và form URL-encode đúng một lần. Luôn xác minh HMAC-SHA512 trước nghiệp vụ, không chọn thuật toán theo query. IPN không bắt buộc có `vnp_CurrCode`; ràng buộc VND từ yêu cầu đã lưu. Mã giao dịch giữ dạng chuỗi, phải hợp lệ và khác `"0"` khi ghi có. |
| P02 | Dùng `vnp_PayDate` trong dữ liệu đã xác minh chữ ký làm bằng chứng thời điểm thanh toán; bắt buộc khi kết quả thành công. Parse nghiêm ngặt `yyyyMMddHHmmss` theo GMT+7 rồi chuyển UTC. `CreatedAt` chính xác tới giây, `ExpiresAt = CreatedAt + 15 phút`. Chỉ tự động ghi có khi `CreatedAt <= paidAt < ExpiresAt` và `paidAt` không sau thời điểm backend nhận IPN; không dùng dung sai JWT. Đến muộn vẫn áp dụng nếu thanh toán trong hạn; thiếu/sai ngày hoặc ngoài hạn chuyển đối soát. |
| P03 | Mapping đầy đủ tại [bảng kết quả](../api/user-wallet-topups.md#wallet-topup-result-mapping): chỉ `00/00` được xét ghi có, `24/02` hủy, `11/02` hết hạn và nhóm lỗi đã nêu với status `02` thất bại. Chưa hoàn tất cho phép retry; nghi ngờ, đảo/hoàn tiền, mã lạ hoặc mâu thuẫn chuyển đối soát. Thất bại/hủy chỉ chuyển yêu cầu còn `PENDING`; thành công hợp lệ có thể chuyển từ `FAILED`/`CANCELLED`/`EXPIRED` sang `SUCCEEDED`. Không hạ `SUCCEEDED` hoặc tự trừ lại ví. |
| P04 | GET IPN đã được ứng dụng xử lý trả HTTP 200/JSON riêng `RspCode`/`Message`, theo [bảng phản hồi](../api/user-wallet-topups.md#wallet-topup-ipn-responses). `00` xác nhận xử lý kết quả hợp lệ sau commit, không đồng nghĩa thanh toán thành công. Chỉ dùng `02` cho xác nhận thành công gửi lại khớp yêu cầu/nguồn/mã giao dịch/amount/ledger. Dùng `01` thiếu yêu cầu, `04` sai tiền, `97` thiếu/sai chữ ký, `99` cho dữ liệu thiếu/lặp, merchant sai, DB/commit lỗi, tràn số dư hoặc bằng chứng/xung đột cần đối soát. Không trả đã xử lý để che lỗi. |
| P05 | Giữ V10, chưa thêm bảng/cột lưu IPN hoặc `paidAt`. Ngoại lệ không cộng tiền, trả mã theo P04 và ghi cảnh báo có mã yêu cầu, nguồn/mã giao dịch, amount, hai mã kết quả, `paidAt`, thời điểm nhận và lý do; không ghi chữ ký/secret/URL thanh toán đầy đủ. Người vận hành tra merchant sandbox và DB, hoàn tiền thủ công qua cổng khi cần; không tự sửa ledger/cộng tiền để bỏ kiểm tra. Chủ dự án chấp nhận log không phải kho bằng chứng bền vững, demo cần người theo dõi. Nếu cần đối soát bền vững phải thiết kế migration mới trước phần đó. |
| P06 | Tên cấu hình đã chốt: `VNPAY_TMN_CODE`, `VNPAY_HASH_SECRET`, `VNPAY_RETURN_URL`; backend chỉ dùng URL thanh toán sandbox. Thiếu cấu hình vẫn khởi động, tạo yêu cầu mới trả 503 trước ghi DB, GET vẫn đọc được. IP lấy từ kết nối; cấu hình proxy tin cậy khi dựng demo qua proxy/tunnel. Tác vụ hết hạn mỗi 60 giây, tối đa 100 yêu cầu/lượt, transaction ngắn với `FOR UPDATE SKIP LOCKED`. Merchant/HTTPS IPN/Return URL/DB demo cần trước thử xuyên suốt, không chặn viết kiểm thử tự động. |

Ba API nạp vẫn `DESIGN_ONLY`; runtime **26/31 IMPLEMENTED**, 12 bảng nghiệp vụ, V10 chưa áp dụng DB dự án. Cấu hình/URL thực tế tiếp tục ở [phần môi trường còn mở](open-decisions.md#wallet-topup-pending). Chọn VNPAY cho nạp không chốt thanh toán VIP.

<a id="wallet-topup-v10-decision"></a>

## Migration V10 cho nạp tiền — chốt và yêu cầu tạo ngày 2026-12-06

Sau bước chốt D01–D12/cập nhật docs, chủ dự án chấp nhận cấu trúc V10 cụ thể và yêu cầu tạo migration:

- Mở rộng riêng WalletTopUps với IdempotencyKey UUID NOT NULL, ExpiresAt TIMESTAMPTZ NOT NULL và PaymentUrl TEXT NOT NULL, không đặt default; URL không trắng.
- UNIQUE theo UserId/IdempotencyKey; CHECK ExpiresAt > CreatedAt; backend sẽ đặt hạn 15 phút, không đưa TTL hoặc hạn mức cấu hình vào CHECK SQL.
- Mở rộng status nhận PENDING/SUCCEEDED/FAILED/CANCELLED/EXPIRED. Giữ CK_WalletTopUps_Credit, UNIQUE/FK thanh toán và các constraint V8 khác; PaymentTransactionId chỉ tham chiếu ledger đã ghi có.
- Index IDX_WalletTopUps_Pending_ExpiresAt trên ExpiresAt/Id, chỉ cho status PENDING. Không thêm bảng, trigger, endpoint hoặc scheduler trong đợt tạo migration.
- V10 khóa WalletTopUps ACCESS EXCLUSIVE, kiểm tra bảng hoàn toàn rỗng trước DDL. Có bất kỳ yêu cầu nào, kể cả SUCCEEDED, phải dừng/rollback; không tự xóa, thu hồi, sinh key/URL hoặc backfill giả. Các bảng khác vẫn được phép có dữ liệu; không yêu cầu RefreshTokens rỗng lại khi V6 đã áp dụng.
- Không đặt CreditedAt <= ExpiresAt vì backend có thể ghi có sau hạn từ IPN đến muộn, nếu thanh toán thực tế hợp lệ trong hạn. PaymentUrl giữ trong DB khi kết thúc, API sau này trả payment null theo hợp đồng.

[V10 đã có trong repo](../../backend/src/main/resources/db/migration/V10__extend_wallet_top_ups_for_sandbox.sql); chạy transaction của Flyway, không chạy từng statement thủ công. Không sửa V1–V9. Việc yêu cầu tạo migration không phải xác nhận đã áp dụng V10 vào database dự án; lần này chỉ kiểm thử trên PostgreSQL biệt lập. [Schema V10](../design/data-model.md#wallet-topup-v10-design) · [Kết quả kiểm thử](../guides/development.md#kết-quả-kiểm-thử-mới-nhất)

<a id="wallet-topup-sandbox-decision"></a>

## Nạp tiền demo VNPAY Sandbox — chốt ngày 2026-12-06

Chủ dự án chấp nhận đề xuất D01–D12, làm rõ demo dùng **thẻ test NCB trên VNPAY Sandbox**, không quét QR hoặc trả tiền thật trong đợt này, và yêu cầu cập nhật docs. Đây là xác nhận thiết kế/kế hoạch; **chưa yêu cầu triển khai code, tạo/chạy V10 hoặc giao dịch sandbox trong lần cập nhật này**. Giữ nguyên các xác nhận lịch sử bên dưới. [Hợp đồng nạp tiền](../api/user-wallet-topups.md) · [Thiết kế V10](../design/data-model.md#wallet-topup-v10-design) · [Kế hoạch](../guides/development.md#wallet-topup-plan)

| ID | Quyết định được chấp nhận |
| --- | --- |
| D01 | Một merchant VNPAY Sandbox cho đợt đầu, dùng trang thanh toán của cổng với thẻ test NCB. Production để bước cấu hình/nghiệm thu sau; không dùng tiền thật. |
| D02 | Hạn mức sandbox mặc định 5.000–5.000.000 VND/lần, cấu hình theo môi trường. Giữ amount dạng chuỗi số nguyên VND, lưu BIGINT. |
| D03 | POST bắt buộc `Idempotency-Key` UUID, phạm vi theo user. Cùng key/amount trả cùng yêu cầu và trạng thái hiện tại, không gia hạn; khác amount dùng 409 IDEMPOTENCY_CONFLICT. Lần nạp mới dùng key mới. |
| D04 | Hạn cố định 15 phút. Thêm FAILED, CANCELLED, EXPIRED bên cạnh PENDING/SUCCEEDED; tác vụ riêng chuyển PENDING quá hạn sang EXPIRED. Không suy ra hủy chỉ từ việc đóng trình duyệt. |
| D05 | Thêm GET `/api/v1/payments/vnpay/top-ups/ipn`. Chỉ IPN đã xác minh là nguồn tự động ghi có; Return URL phục vụ quay lại client và GET trạng thái. Xác minh thanh toán vẫn bắt buộc dù Service JWT đang hoãn. |
| D06 | POST data có topUpId/amount/status/payment. Payment có provider/paymentUrl/expiresAt khi còn chờ và còn hạn; đã kết thúc trả null. GET thêm creditedAt luôn xuất hiện, UTC hoặc null. |
| D07 | Không có ví trả 403 ACCESS_DENIED, không tự tạo ví. GET yêu cầu thiếu hoặc khác chủ đều dùng 404 WALLET_TOP_UP_NOT_FOUND. Tạo mới dùng 201 WALLET_TOP_UP_CREATE_SUCCESS, gửi lại cùng nội dung dùng 200 cùng mã; GET dùng 200 WALLET_TOP_UP_GET_SUCCESS. |
| D08 | Thành công hợp lệ đến muộn vẫn áp dụng một lần khi bằng chứng xác nhận thanh toán trong hạn, kể cả đã ghi thất bại/hủy/hết hạn. SUCCEEDED không bị thông báo thất bại đến sau ghi đè. Ngoài hạn hoặc bằng chứng mâu thuẫn cần đối soát. |
| D09 | Trùng đúng giao dịch dùng lại kết quả; mã khác cho yêu cầu đã thành công, mã đã dùng nơi khác hoặc sai thông tin không được cộng thêm. Cảnh báo theo tham chiếu, đối soát và hoàn tiền thủ công qua cổng; chưa thêm API hoàn tiền. |
| D10 | IPN thành công hợp lệ vẫn ghi có ví của user đã BANNED hoặc phiên hết hiệu lực sau khi bắt đầu thanh toán. Không mở khóa hay phục hồi phiên/token; hai API người dùng vẫn yêu cầu user/phiên hợp lệ. |
| D11 | Sandbox dùng retry IPN của cổng và đối soát thủ công khi chưa rõ kết quả. Chưa có QUERYDR tự động; GET chỉ đọc DB, không gọi cổng mỗi lần polling. |
| D12 | Cho phép thiết kế migration V10 cho key tạo yêu cầu, hạn, thông tin thanh toán cần trả lại và trạng thái mới. Không sửa V1–V9; kiểm tra dữ liệu hiện hữu trước khi chốt SQL/backfill. |

Định danh được chấp nhận: `PaymentSource = VNPAY:SANDBOX:<merchant-code>`, `OperationKey` là mã giao dịch VNPAY xác nhận. Tạo yêu cầu dùng khóa user/kiểm tra lại phiên. Ghi có dùng READ_COMMITTED, khóa thao tác theo nguồn/mã giao dịch → yêu cầu → ví, ghi số dư/lịch sử TOPUP/kết quả cùng transaction; chỉ trả thành công sau commit. HeldBalance giữ nguyên; lỗi phải rollback toàn bộ.

Phạm vi thiết kế tăng từ **30 lên 31 API**, gồm hai API nạp đã có và một IPN mới. Runtime vẫn **26 IMPLEMENTED**; **5 API DESIGN_ONLY** gồm ba API nạp và hai API VIP. V1–V9/12 bảng nghiệp vụ và kết quả kiểm thử lịch sử giữ nguyên. Merchant/secret/URL thực tế chưa được cấp; chi tiết adapter và SQL/backfill cần hoàn thiện, không tự coi đã chốt mọi trường hợp từ ví dụ. Chọn cổng cho nạp không tự chốt cổng/callback của VIP. [Phần còn mở](open-decisions.md#wallet-topup-pending)

## Phạm vi

<a id="user-wallet-expansion"></a>

**Mở rộng Wallet ngày 2026-11-29.** Chủ dự án xác nhận bổ sung hạng hội viên, mua và gia hạn VIP, ví tiền cọc và các thao tác giữ, hoàn, khấu trừ cọc cho Borrow Service. Phạm vi bao gồm hiển thị thông tin hội viên và ví trong hồ sơ, cùng dữ liệu hội viên phục vụ tích hợp. [Phạm vi Wallet](../design/user-wallet-scope.md)

<a id="user-wallet-schema-decision"></a>

**Thiết kế schema lõi Wallet đã chốt ngày 2026-11-29.** Thêm `MembershipTier` và `VipExpiredAt` vào `Users` cùng ba bảng `Wallets`, `DepositHolds` và `WalletTransactions`. Đợt đầu hỗ trợ `FREE` và `VIP`. Khởi tạo hạng `FREE`, hạn VIP `NULL` và ví số dư `0` cho `READER` hiện hữu và tài khoản `READER` mới từ Local UC01 hoặc Google UC08. Quyền lợi VIP có hiệu lực khi hạng là `VIP` và `VipExpiredAt` còn trong tương lai. Cấu hình `MembershipPackages` do Admin Service quản lý.

Mỗi cập nhật ví khóa dòng `Wallets` và ghi số dư, khoản giữ liên quan và lịch sử trong cùng transaction. `BorrowReference` do Borrow cấp trước khi giữ cọc. `(Source, OperationKey)` duy nhất để một thao tác chỉ thay đổi số dư một lần. [Thiết kế schema](../design/data-model.md#user-wallet-schema)

**Đơn vị tiền đã chốt ngày 2026-11-29.** Wallet chỉ dùng VND, lưu `BIGINT` theo đơn vị đồng. Schema lõi có trong Flyway V7 với tổng 10 bảng sau khi áp dụng. Hiện có 20 API đã triển khai. Luồng thanh toán, cách cấp hạn VIP và hợp đồng API còn chờ chốt. [Migration V7](../design/data-model.md#user-wallet-schema) · [Quyết định còn mở](open-decisions.md#user-wallet-pending)

<a id="user-wallet-read"></a>

**Hồ sơ và đọc ví đã chốt ngày 2026-11-29.** Mở rộng riêng response của `GET /api/v1/users/me` với `membershipTier`, `vipExpiredAt`, `wallet.availableBalance` và `wallet.heldBalance`. Trả hạng hiệu lực tại thời điểm đọc. VIP hết hạn trả `FREE` và vẫn trả ngày hết hạn đã lưu theo UTC. Tài khoản chưa có hạn VIP trả `vipExpiredAt: null`. Tài khoản không có ví trả `wallet: null`. Ví có số dư bằng 0 trả `"0"`. Số dư và số tiền thay đổi trả bằng chuỗi số nguyên VND. Giữ schema chung `UserProfile` cho PATCH hồ sơ và đăng ký Local/Google.

Thêm `GET /api/v1/users/me/wallet/transactions` để đọc lịch sử của ví thuộc user từ phiên đăng nhập. Mỗi mục trả `id`, `type`, `availableDelta`, `heldDelta` và `createdAt`. Dùng `page` và `size` mặc định 0 và 20, tối đa 100 mục mỗi trang. Sắp theo `createdAt DESC, id DESC`. Ví chưa có giao dịch hoặc trang vượt kết quả trả 200 với `items: []`. Tài khoản không có ví trả 403 `ACCESS_DENIED`. [Hợp đồng hồ sơ và đọc ví](../api/user-wallet-reads.md)

<a id="wallet-transaction-list-success"></a>

**Mã thành công lịch sử ví đã chốt ngày 2026-12-03.** `GET /api/v1/users/me/wallet/transactions` trả `WALLET_TRANSACTION_LIST_SUCCESS` với HTTP 200. [Hợp đồng lịch sử ví](../api/user-wallet-reads.md#wallet-transactions-get)

<a id="user-wallet-deposit"></a>

**Giữ, hoàn và khấu trừ cọc đã chốt ngày 2026-11-29.** Mỗi phiếu có tối đa một khoản giữ theo `borrowReference`. Borrow quyết định số tiền và thời điểm gọi ba API nội bộ dưới `/api/v1/internal/wallet/`. Cả ba nhận `userId`, `borrowReference` và `operationKey`. `hold` và `deduct` nhận thêm `amount` là chuỗi số nguyên VND dương. `hold` báo 409 `INSUFFICIENT_WALLET_BALANCE` khi số dư khả dụng thiếu. Borrow bỏ qua thao tác giữ nếu phiếu được miễn cọc. `release` hoàn toàn bộ phần còn giữ và đóng khoản cọc. `deduct` khấu trừ đúng số tiền được yêu cầu. Nếu vượt phần đang giữ, trả 409 kèm số tiền đang giữ và giữ nguyên số dư. Borrow có thể gửi yêu cầu điều chỉnh với key mới và chịu trách nhiệm xử lý phí còn thiếu.

Borrow lưu mã tham chiếu phiếu và key thao tác trước khi gọi. Gửi lại cùng key và nội dung của giao dịch đã commit trả lại ID và hai delta đã ghi. Cùng key với thao tác, user, phiếu hoặc số tiền khác trả 409 `IDEMPOTENCY_CONFLICT`. Wallet dùng ràng buộc `(Source, OperationKey)` hiện có và khóa hàng ví trong transaction cập nhật số dư, khoản giữ và lịch sử. Khi `hold` timeout, Borrow gửi lại cùng key để xác định kết quả. Nếu đã giữ thành công và hủy việc tạo phiếu, Borrow hoàn cọc bằng key riêng và dùng lại key đó khi gửi lại. Thiết kế này dựa trên V7. [Hợp đồng ví nội bộ](../api/user-wallet-deposits.md)

**Phản hồi `hold` đã chốt ngày 2026-12-04.** Giữ cọc mới và gửi lại cùng key, cùng nội dung trả 200 `WALLET_HOLD_SUCCESS`. Thiếu ví theo `userId`, kể cả khi user không tồn tại, trả 404 `WALLET_NOT_FOUND`. Phiếu đã có khoản giữ và yêu cầu dùng key khác trả 409 `DEPOSIT_HOLD_ALREADY_EXISTS`. Các lỗi nghiệp vụ trả `data: null`. [Hợp đồng `hold`](../api/user-wallet-deposits.md#deposit-hold)

<a id="wallet-release-response"></a>

**Phản hồi `release` đã chốt ngày 2026-12-04.** Hoàn cọc mới và gửi lại cùng key, cùng nội dung trả 200 `WALLET_RELEASE_SUCCESS` với ID giao dịch và hai delta đã ghi. Thiếu ví theo `userId`, kể cả khi user không tồn tại, trả 404 `WALLET_NOT_FOUND`. Phiếu chưa có khoản giữ hoặc khoản giữ thuộc ví khác trả 404 `DEPOSIT_HOLD_NOT_FOUND`. Khoản giữ đã đóng và yêu cầu dùng key mới trả 409 `DEPOSIT_HOLD_ALREADY_CLOSED`. Key đã dùng cho loại thao tác, user hoặc phiếu khác trả 409 `IDEMPOTENCY_CONFLICT`. Các lỗi nghiệp vụ trả `data: null`. [Hợp đồng `release`](../api/user-wallet-deposits.md#deposit-release)

<a id="wallet-deduct-response"></a>

**Phản hồi `deduct` đã chốt ngày 2026-12-04.** Khấu trừ mới và gửi lại cùng key, cùng nội dung trả 200 `WALLET_DEDUCT_SUCCESS` với ID giao dịch, `availableDelta: "0"` và delta đang giữ âm. Thiếu ví trả 404 `WALLET_NOT_FOUND`. Khoản giữ thiếu hoặc thuộc ví khác trả 404 `DEPOSIT_HOLD_NOT_FOUND`. Key đã dùng với nội dung khác trả 409 `IDEMPOTENCY_CONFLICT`. Key mới cho khoản đã đóng trả 409 `DEPOSIT_HOLD_ALREADY_CLOSED`. Vượt phần còn giữ trả 409 `INSUFFICIENT_HELD_AMOUNT` kèm `data.remainingAmount` là chuỗi số nguyên VND tại lúc kiểm tra dưới khóa. Các lỗi nghiệp vụ khác trả `data: null`. [Hợp đồng `deduct`](../api/user-wallet-deposits.md#deposit-deduct)

<a id="wallet-topup-ownership"></a>

**Chủ sở hữu yêu cầu nạp tiền đã chốt ngày 2026-11-29.** User Service tạo, lưu và quản lý vòng đời yêu cầu nạp tiền vào ví, từ khi khởi tạo đến khi ghi nhận kết quả.

<a id="wallet-topup-flow"></a>

**Thiết kế nạp tiền đã chốt ngày 2026-11-29.** Bổ sung `WalletTopUps` trong migration V8 để lưu mã yêu cầu, chủ ví, số tiền VND, trạng thái và mã tham chiếu giao dịch thanh toán. `POST /api/v1/users/me/wallet/top-ups` nhận `amount` là chuỗi số nguyên VND dương. User Service lấy chủ ví từ phiên đăng nhập, tạo yêu cầu `PENDING` và trả mã yêu cầu cùng thông tin thanh toán. `GET /api/v1/users/me/wallet/top-ups/{topUpId}` cho người gọi xem trạng thái yêu cầu của chính mình.

User Service chỉ cộng tiền sau khi xác minh kết quả thành công từ cổng và đối chiếu đúng mã yêu cầu, số tiền, đơn vị VND. Trong cùng transaction, khóa yêu cầu và dòng `Wallets`, kiểm tra yêu cầu chưa được cộng tiền, tăng `AvailableBalance`, ghi giao dịch `TOPUP` và chuyển yêu cầu sang `SUCCEEDED`. Mã giao dịch do cổng xác nhận xác định `(Source, OperationKey)`. Gửi lại cùng xác nhận dùng kết quả đã ghi. Mỗi yêu cầu chỉ được cộng tiền một lần, kể cả khi nhận xác nhận với mã giao dịch khác. [Hợp đồng nạp tiền](../api/user-wallet-topups.md) · [Mô hình dữ liệu](../design/data-model.md#wallet-topup-storage) · [Chi tiết còn mở](open-decisions.md#wallet-topup-pending)

**Triển khai migration V8 ngày 2026-11-30.** `WalletTopUps` dùng UUID do User Service cấp cho `topUpId`; lưu hai trạng thái `PENDING` và `SUCCEEDED`. Yêu cầu thành công gắn đúng một cặp `PaymentSource` và `PaymentTransactionId` với lịch sử ví. Chi tiết đặt `PaymentSource` phụ thuộc cổng thanh toán. `MembershipPurchases` thuộc migration V9 dự kiến. [Schema V8](../design/data-model.md#wallet-topup-storage)

<a id="membership-purchase-flow"></a>

**Mua và gia hạn VIP đã chốt ngày 2026-11-29.** Dùng cùng một luồng thanh toán riêng cho mua mới và gia hạn. User Service sở hữu đơn trong `MembershipPurchases`. Admin Service sở hữu cấu hình `MembershipPackages`. Khi tạo đơn `PENDING`, User Service lấy giá và thời hạn gói từ Admin rồi lưu các giá trị đó vào đơn. Thay đổi cấu hình gói áp dụng cho đơn tạo sau. Người dùng tạo và tra cứu đơn của mình qua `POST /api/v1/users/me/membership/purchases` và `GET /api/v1/users/me/membership/purchases/{purchaseId}`.

User Service xác minh thanh toán và đối chiếu mục đích, mã đơn, số tiền và đơn vị VND. Sau khi khóa đơn và user trong một transaction, nếu VIP còn hiệu lực thì cộng thời hạn gói vào `VipExpiredAt` hiện tại. Với tài khoản `FREE` hoặc VIP đã hết hạn, tính từ thời điểm áp dụng giao dịch. Cùng transaction, đặt `MembershipTier = VIP`, lưu hạn mới và chuyển đơn sang `SUCCEEDED`. Mỗi đơn chỉ áp dụng một lần dù nhận lại xác nhận thanh toán. Luồng mua/gia hạn tách khỏi số dư ví cọc. [Hợp đồng VIP](../api/user-membership-purchases.md) · [Mô hình dữ liệu](../design/data-model.md#membership-purchase-storage) · [Chi tiết còn mở](open-decisions.md#membership-purchase-pending)

**Triển khai migration V9 ngày 2026-11-30.** `MembershipPurchases` dùng UUID cho `purchaseId`, `TEXT` cho `PackageId` và `INTEGER` dương theo số ngày cố định cho `DurationDays`. Đơn `SUCCEEDED` có mã giao dịch và thời điểm áp dụng. Cặp `PaymentSource` và `PaymentTransactionId` là duy nhất trong bảng. [Schema V9](../design/data-model.md#membership-purchase-storage)

<a id="internal-admin-wallet-read"></a>

**GET ví Admin chốt ngày 2026-12-05.** `GET /api/v1/internal/users/{id}/wallet` mặc định tin tưởng service gọi trong giai đoạn chức năng, không yêu cầu User Bearer hoặc `X-Admin-Access-Token`. Chưa xác thực danh tính/quyền service; Service JWT tiếp tục hoãn. Thành công trả 200 `WALLET_GET_SUCCESS`, message `Lấy số dư ví thành công`, data chỉ gồm hai số dư VND dạng chuỗi bắt buộc không null. User thiếu trả 404 `USER_NOT_FOUND`; user có nhưng chưa có ví trả 404 `WALLET_NOT_FOUND`; cả hai có data null. Đọc được ví user BANNED theo quy tắc GET nội bộ. Implementation dùng READ_COMMITTED/readOnly, một truy vấn đọc số dư, không khóa hoặc ghi dữ liệu. [Hợp đồng](../api/internal-membership.md#internal-admin-wallet-get)

<a id="internal-membership-decision"></a>

**Tích hợp hội viên nội bộ đã chốt ngày 2026-11-29.** Mở rộng `GET /api/v1/internal/users/{id}` với `membershipTier` và `vipExpiredAt` cho Borrow, E-Reading và Admin. Dùng cùng quy tắc hạng hiệu lực với hồ sơ người dùng. Borrow dùng trạng thái user và hạng để áp dụng chính sách mượn/cọc. E-Reading quyết định quyền đọc theo `AccessLevel`. Admin dùng GET chung để xem hạng và hạn VIP.

Thiết kế hai API riêng cho Admin. `GET /api/v1/internal/users/{id}/wallet` trả số dư khả dụng và đang giữ. `PATCH /api/v1/internal/users/{id}/membership` phục vụ nâng/hạ hạng thủ công, yêu cầu `X-Admin-Access-Token`, lý do thay đổi và hạn VIP khi nâng hạng. User Service ghi audit sau commit. Thiết kế xác thực bằng Service JWT cho E-Reading và các API quản trị, cùng hợp đồng báo cáo, tiếp tục chờ chốt. [Hợp đồng hội viên nội bộ](../api/internal-membership.md) · [Chi tiết còn mở](open-decisions.md#internal-membership-pending)

**Bổ sung UC09 ngày 2026-11-23.** Triển khai hai API [thiết lập mật khẩu lần đầu](../features/user-password-setup.md) theo Q05, Q06 và Q13, dùng Flyway V1–V6. Tổng **20 IMPLEMENTED**.

**Bổ sung UC08 ngày 2026-11-22.** Chủ dự án duyệt hai API Google, giữ Flyway V1–V6. Tổng **18 IMPLEMENTED/2 DESIGN_ONLY**. [Triển khai UC08](../features/user-google-auth.md)

**Bổ sung ngày 2026-11-22.** Chủ dự án duyệt triển khai [UC05](../features/user-password-reset.md) với hai endpoint hiện có. Thiếu cấu hình SMTP cho tài khoản đủ điều kiện trả 503 trước khi cấp mã. SMTP lỗi hoặc timeout sau commit vẫn trả 200 với phản hồi chung theo Q06. Tổng **16 IMPLEMENTED/4 DESIGN_ONLY**.

**Bổ sung ngày 2026-11-20:** chủ dự án duyệt triển khai [đăng ký Local UC01](../features/user-registration.md) dùng HMAC với khóa riêng cho OTP và SMTP cấu hình theo môi trường. Tổng **14 IMPLEMENTED/6 DESIGN_ONLY**. Thông số SMTP thực tế thuộc Q06.

**Bổ sung ngày 2026-11-17:** chủ dự án duyệt và yêu cầu triển khai [PATCH trạng thái user nội bộ](#internal-user-status-implementation). Tại mốc này có **12 IMPLEMENTED/8 DESIGN_ONLY**.

**Bổ sung triển khai tiếp ngày 2026-11-15:** chủ dự án yêu cầu thực hiện kế hoạch [GET user nội bộ](#internal-user-get-implementation). Tại mốc GET user nội bộ có **11 IMPLEMENTED/9 DESIGN_ONLY**; các số liệu theo mốc bên dưới là lịch sử.

**Bổ sung triển khai ngày 2026-11-15:** chủ dự án duyệt kế hoạch và yêu cầu triển khai [introspection cho Gateway](#gateway-introspection-implementation). Tại mốc introspection có **10 IMPLEMENTED/10 DESIGN_ONLY**. Các số liệu theo ngày bên dưới là lịch sử.

**Bổ sung triển khai ngày 2026-11-14:** chủ dự án chốt hai mã lý do riêng, giữ LastSeenAt hiện tại, duyệt kế hoạch và yêu cầu triển khai [quản lý phiên UC10–UC12](#user-sessions-uc10-uc12). Tổng hiện tại 9 IMPLEMENTED/11 DESIGN_ONLY; các mốc bên dưới là lịch sử.

**Bổ sung triển khai ngày 2026-11-13:** chủ dự án duyệt kế hoạch và yêu cầu triển khai [đổi mật khẩu UC07](#user-password-uc07). Tổng hiện tại 6 IMPLEMENTED/14 DESIGN_ONLY; các số liệu theo ngày bên dưới là lịch sử.

**Bổ sung triển khai ngày 2026-11-12:** chủ dự án duyệt và yêu cầu triển khai [GET/PATCH hồ sơ UC06](#user-profile-uc06), gồm kiểm tra lại user/phiên sau khi lấy khóa user cho PATCH. Hiện có 5 IMPLEMENTED/15 DESIGN_ONLY; các số liệu trong quyết định theo ngày bên dưới là lịch sử.

**Bổ sung triển khai ngày 2026-11-11:** chủ dự án duyệt và yêu cầu code [refresh/logout UC03–UC04](#refresh-logout-uc03-uc04). Login/refresh/logout đã triển khai, tổng 3 IMPLEMENTED/17 DESIGN_ONLY; giữ nguyên các xác nhận lịch sử bên dưới.

**Bổ sung triển khai ngày 2026-11-10:** chủ dự án duyệt và yêu cầu code [nền tảng bảo mật người dùng và login UC02](#user-security-uc02). Login đã triển khai, 19 operation khác còn thiết kế. Các câu giới hạn phạm vi trong quyết định lịch sử bên dưới mô tả thời điểm xác nhận tương ứng.

**Bổ sung phạm vi ngày 2026-11-01:** chủ dự án yêu cầu bắt đầu xây dựng OpenAPI và Swagger UI. Cho phép đặc tả và hạ tầng tài liệu liên quan; 20 API nghiệp vụ vẫn ở mức thiết kế. Xem [hướng dẫn OpenAPI](../api/openapi.md). Các câu “chưa tạo OpenAPI” trong quyết định lịch sử bên dưới mô tả thời điểm xác nhận tương ứng.

Quyết định 2026-10-19 thay giới hạn 6 bảng/16 API trước đây: thêm UserSessions, 3 API quản lý phiên và introspection RFC 7662 dành cho Gateway. Tổng thiết kế 7 bảng/20 API. Giữ refresh token trong JSON cho Web/Android. **Chỉ thêm migration và docs, chưa code API.** Gateway dùng **Service JWT**. V6 **chỉ áp dụng khi RefreshTokens rỗng**, không tự thu hồi/xóa dữ liệu cũ. Không thêm Redis, JWT blacklist hoặc API quản lý role. [Danh mục nguồn](../api/source-catalog.md) giữ nguyên 16 API ban đầu.

<a id="internal-admin-membership-update"></a>

## PATCH hội viên Admin — chốt ngày 2026-12-05

Chủ dự án chốt hành vi và yêu cầu triển khai `PATCH /api/v1/internal/users/{id}/membership`, giữ V1–V9 và quyết định hoãn Service JWT. [Hợp đồng và implementation](../api/internal-membership.md#internal-admin-membership-patch)

- User đích phải có `READER`; cho phép nhiều role, `BANNED`, Admin tự chỉnh và chỉnh Admin khác có READER. Actor vẫn phải ACTIVE, phiên hợp lệ, ADMIN hiện tại qua X-Admin-Access-Token nguyên giá trị.
- VIP đặt đúng hạn tương lai được gửi, cho phép rút ngắn. FREE giữ hạn đã lưu; request chỉ bỏ hạn hoặc null, hạn khác null bị từ chối. Chuẩn hóa UTC/cắt xuống microsecond, kiểm tra hạn tương lai sau khóa. Reason bắt buộc, strip 1–500 ký tự, không có ký tự điều khiển/xuống dòng.
- HTTP 200 `USER_MEMBERSHIP_UPDATE_SUCCESS`, data có id/membershipTier/vipExpiredAt. User thiếu dùng USER_NOT_FOUND, thiếu READER dùng ACCESS_DENIED; lỗi theo trường dùng VALIDATION_ERROR và bộ mã hiện có. Cùng giá trị không cập nhật user/UpdatedAt, vẫn audit.
- READ_COMMITTED, khóa actor/đích tăng dần rồi kiểm tra lại actor/phiên/quyền và hạn. Cập nhật riêng hai cột hội viên trong cùng transaction, thành công sau commit. Không thu hồi phiên/token hoặc đổi ví/cọc.
- Audit sau commit ghi hạng/hạn trước–sau, reason đã chuẩn hóa/escape, actor, target, UTC và request ID server tạo, service chưa xác thực. Rollback không audit; lỗi log không đảo kết quả commit. Timeout cần GET đối soát trước khi gửi lệnh mới, không thêm idempotency key/bảng audit.

<a id="deferred-service-auth"></a>

## Thứ tự triển khai xác thực service — đã chốt ngày 2026-11-10

Chủ dự án yêu cầu hoàn tất tất cả chức năng trước, sau đó mới triển khai cơ chế xác thực giữa các service. Quyết định này điều chỉnh thời điểm áp dụng phần xác thực/quyền service của Q03/Q11a, giữ các xác nhận lịch sử bên dưới làm thiết kế đích.

- Trong giai đoạn code chức năng, các service **mặc định tin tưởng lẫn nhau**. Khi triển khai hai API nội bộ và introspection, tạm chưa yêu cầu Service JWT, chưa xác minh danh tính service hoặc thực thi các quyền `users:read`, `users:status:write`, `tokens:introspect` dựa trên danh tính service. Đây là cách xử lý mặc định của giai đoạn này, không yêu cầu bật riêng profile dev/test để bỏ qua xác thực service.
- Không thay Service JWT bằng HTTP Basic, API Key, token giả hoặc header tự khai danh tính service. Phân biệt trách nhiệm dự kiến của Admin/Borrow/Gateway với danh tính đã được xác thực; thông tin service ghi trong audit ở giai đoạn này không được coi là bằng chứng danh tính đã xác minh.
- Xác thực người dùng vẫn giữ nguyên: user JWT theo Q14, user ACTIVE, phiên hợp lệ, ownership và quyền nghiệp vụ. API trạng thái vẫn yêu cầu `X-Admin-Access-Token`, kiểm tra token/phiên và role ADMIN hiện tại; giữ quy tắc cấm khóa đối tượng ADMIN. Tin tưởng service không thay thế các kiểm tra này.
- Introspection vẫn phải xác minh user access token trong form `token`, trạng thái user/phiên và roles từ database; giữ quy tắc không cache active. Chỉ bỏ qua bước xác thực/quyền của service gọi.
- Sau khi hoàn tất tất cả chức năng, chốt cấu hình Q03/Q11a và triển khai Service JWT cùng kiểm tra quyền service, lỗi xác thực và kiểm thử tích hợp tương ứng. Không cần chốt cấu hình Service JWT để bắt đầu code nghiệp vụ hoặc introspection trong giai đoạn trước đó.
- Giữ Service JWT và quyền từng service trong hợp đồng đích/OpenAPI; các yêu cầu, ví dụ header và lỗi riêng của xác thực service chỉ áp dụng ở bước bổ sung bảo mật sau. Lỗi actor Admin, lỗi user/token/phiên, validation và lỗi hạ tầng vẫn áp dụng trong giai đoạn chức năng.
- Khi được yêu cầu code, tách xác thực service khỏi logic nghiệp vụ/transaction để bổ sung sau. Kiểm thử giai đoạn chức năng chứng minh luồng nội bộ không đòi Service JWT, đồng thời vẫn kiểm tra user/phiên/actor khi cần; chưa được coi là đã hoàn tất bảo mật service.

Lần xác nhận này **chỉ cập nhật tài liệu**: chưa mở API nội bộ trong cấu hình Spring Security hiện có, chưa triển khai endpoint hoặc JWT. Phạm vi vẫn 7 bảng/20 API; triển khai code theo yêu cầu tiếp theo của chủ dự án. Các quy tắc khác về migration, OTP, mật khẩu và thu hồi phiên giữ nguyên.

<a id="account-lifecycle"></a>

## Vòng đời tài khoản — Q01 đã chốt

Ban đầu có `ACTIVE` và `BANNED`. [Từ 21/12](#soft-delete-vip) có thêm `DELETED`. “Kích hoạt tài khoản” là mở khóa/kích hoạt lại, tức `BANNED → ACTIVE`; không có PENDING hoặc trạng thái chờ kích hoạt khác.

| Sự kiện | Kết quả đã chốt |
| --- | --- |
| Đăng ký Local | Xác minh OTP email thành công trước khi tạo user; user mới ACTIVE, role mặc định READER |
| Đăng ký Google | Xác minh Google hợp lệ và hoàn tất đăng ký trước khi tạo user; user mới ACTIVE, role mặc định READER |
| Khóa ACTIVE → BANNED | Theo thiết kế mở rộng 2026-10-19, thu hồi mọi phiên và refresh token còn hiệu lực liên quan; user BANNED không được đăng nhập hoặc refresh |
| Mở khóa/kích hoạt lại BANNED → ACTIVE | Người dùng phải đăng nhập lại; không khôi phục phiên hoặc refresh token đã thu hồi |

Admin Service điều phối và gọi `PATCH /api/v1/internal/users/{id}/status` của User Service. Không tạo API kích hoạt riêng. Thiết kế đã chọn Gateway introspection kiểm tra user/phiên: sau khi transaction khóa hoặc thu hồi phiên commit, access token của phiên mất hiệu lực bị từ chối ở lần kiểm tra tiếp theo, dù JWT còn hạn. Mở khóa không làm phiên cũ hợp lệ trở lại. Không cam kết hủy request đã vượt kiểm tra trước commit; cơ chế này chưa triển khai.

<a id="roles"></a>

## Role — Q02 đã chốt phạm vi

Roles và UserRoles hỗ trợ quan hệ nhiều–nhiều. Các role hiện có: READER, LIBRARIAN, ADMIN. Về thiết kế database, user có thể đồng thời có ADMIN và role khác. Đăng ký mới mặc định gán READER; người dùng không được tự nâng quyền.

V1 không triển khai API gán, thêm, gỡ hoặc thay thế role. Việc gán/thu hồi ADMIN chỉ được thực hiện bởi cơ chế quản trị có thẩm quyền; xác nhận này không lựa chọn một cơ chế cụ thể hoặc cho phép client trực tiếp sửa database. Quy tắc thay thế hay thêm/gỡ role và hiệu lực access token sau thay đổi role để dành cho phiên bản mở rộng, không phải điều kiện để bổ sung API vào V1.

<a id="user-tokens"></a>

## Token — Q03/Q04 đã chốt một phần

- User Service ký JWT Access Token bằng **RS256 với Private Key**. Các microservice xác minh bằng **Public Key**.
- Bổ sung ngày 2026-10-31: dùng [một cặp khóa cố định cho user access token](#access-token-key-pair), tái sử dụng qua các lần cấp token và khởi động lại; private key ký, public key xác minh chữ ký, không phải giải mã JWT.
- Ngày 2026-10-20 chốt TTL access token **1 giờ (3600 giây)** và refresh token **7 ngày (604800 giây)**. `1800` trong Excel là ví dụ cũ, không phải TTL đã chốt. Session có hạn cố định **30 ngày**, theo quy tắc bên dưới; chưa có cấu hình runtime.
- Refresh token là **opaque token**, lưu **hash trong PostgreSQL**, có **Refresh Token Rotation**.
- Khóa tài khoản thu hồi toàn bộ refresh token còn hiệu lực. BANNED không được đăng nhập/refresh; mở khóa không khôi phục token đã thu hồi.
- Đã cho phép session revocation; không triển khai JWT Blacklist hoặc Redis.

Thu hồi refresh token **không tự vô hiệu JWT đã phát**. Đã chọn Gateway introspection kiểm tra JWT và phiên, dùng Service JWT xác thực Gateway. Chưa có implementation. Thuật toán, issuer, audience, subject, TTL, bên phát và cách phân phối khóa của Service JWT còn PENDING DECISION, không suy ra từ RS256 của access token người dùng.

Q04 đã chốt introspection kiểm tra phiên và không cache active response ở giai đoạn đầu. Không mở lại lựa chọn cơ chế; cấu hình user access token đã chốt tại [Q14](#access-token-key-pair), cấu hình Service JWT còn [Q03](open-decisions.md#q03)/[Q11a](open-decisions.md#q11a).

Cơ chế xác thực Admin/Borrow → User Service đã được [chốt bổ sung ngày 2026-10-31](#internal-service-auth): Service JWT riêng và access token của actor Admin khi cập nhật trạng thái. Cụm “Service Token” trong Excel là nguồn lịch sử. Cấu hình JWT vẫn PENDING DECISION; RS256 của access token người dùng không quyết định thuật toán Service JWT.

<a id="access-token-key-pair"></a>

## Cặp khóa access token người dùng — Q14 đã chốt ngày 2026-10-31

Sau khi hoãn đề xuất cấu hình JWT để nghiên cứu, chủ dự án xác nhận dùng một cặp public key/private key cố định cho access token người dùng. User Service tái sử dụng cặp khóa qua các lần cấp token; không sinh cặp mới theo user, lần đăng nhập, từng token hoặc mỗi lần khởi động ứng dụng.

Private key dùng ký RS256; public key tương ứng dùng xác minh chữ ký. Access token được ký, chưa có thiết kế mã hóa JWT; thao tác đọc payload không phải giải mã bằng public key. Giữ nguyên TTL 1 giờ, sub/sid và kiểm tra phiên qua introspection đã chốt.

Bổ sung cùng ngày: chủ dự án chọn thư mục `backend/.secrets/` để chứa khóa cục bộ, được loại khỏi Git bằng `.gitignore`. Khi chạy từ backend/, đường dẫn tương đối bắt đầu bằng `.secrets/`. Theo yêu cầu chủ dự án, đã sinh một cặp RSA 3072 bit bằng JDK 25 vào `user-access-private.pem` (PKCS#8 PEM, chưa mã hóa bằng mật khẩu) và `user-access-public.pem` (X.509 SubjectPublicKeyInfo PEM). Đã nạp lại hai file để kiểm tra ký/xác minh SHA256withRSA tương ứng RS256, xác minh thành công dữ liệu gốc và từ chối dữ liệu sửa đổi. Không ghi nội dung khóa vào docs/log; chưa cấu hình ứng dụng đọc khóa hoặc triển khai JWT/API.

Bổ sung sau đó cùng ngày: chủ dự án chấp nhận phần cấu hình/vận hành user access token với một issuer chung, không chia issuer theo môi trường. Q14 đã chốt trong phạm vi dưới đây; không áp dụng sang Service JWT Q03/Q11a.

| Thành phần | Giá trị/quy tắc đã xác nhận |
| --- | --- |
| `iss` | `urn:library:user-service`, dùng chung, không thêm hậu tố dev/prod |
| `aud` | `["library-api"]`, xem toàn bộ Library API là một nhóm tài nguyên nhận user token |
| Header `kid` | `user-access-v1` cho cặp khóa hiện tại; dùng mã mới khi thay khóa, ví dụ user-access-v2 |
| Chữ ký và thời hạn | Giữ RS256, TTL 1 giờ và sub/sid theo quyết định trước đây |

Bên xác minh phải kiểm tra đúng issuer/audience đã cấu hình ngoài chữ ký và thời hạn. Audience chung không thay kiểm tra role/quyền nghiệp vụ. User Service kiểm tra token và phiên khi introspection; Gateway tiếp tục gọi introspection, không cache kết quả active, đồng thời đối chiếu audience với Library API.

**Cấp và phân phối khóa:** giữ hai file trong backend/.secrets/ cho việc chạy cục bộ. User Service đọc private key để ký và public key để xác minh khi introspection; service nào tự xác minh JWT chỉ được cấp public key. V1 phân phối public key bằng file/cấu hình triển khai, chưa thêm endpoint JWKS. Nhận diện public key theo kid trong danh sách khóa được tin cậy; kid không tự cấp độ tin cậy cho một khóa do client cung cấp.

Khi triển khai, cấp file khóa qua cấu hình triển khai, cấu hình đường dẫn theo nơi chạy và giới hạn quyền đọc private key cho User Service. Thiếu khóa hoặc khóa không hợp lệ thì báo lỗi khởi động, không âm thầm sinh cặp khóa mới. Không bổ sung issuer tách môi trường hoặc Service JWT vào quyết định này.

**Thay khóa có kiểm soát:** tiếp tục dùng ổn định cặp hiện tại, chưa cần tự động hóa hoặc ấn định lịch rotation. Khi chủ động thay: cấp public key mới cho bên xác minh trước; chuyển User Service sang private key/kid mới; giữ public key cũ đến khi toàn bộ token cũ hết hạn, tính cả dung sai đồng hồ nếu có; sau đó loại public key cũ. Nếu private key bị lộ thì ngừng chấp nhận khóa cũ ngay, không chờ token hết hạn. Các bước cấp/thay khóa là quy trình thiết kế đã chốt, chưa được triển khai trong ứng dụng; chưa chọn giá trị dung sai đồng hồ bằng quyết định này.

Chỉ cập nhật docs, không tạo/thay file khóa, cấu hình security, OpenAPI hoặc code API trong lần chốt Q14 này. Việc đã có hai file khóa không đồng nghĩa đã triển khai JWT hoặc hoàn tất cấu hình Service JWT.

<a id="session-lifetime"></a>

## Thời hạn session — đã chốt ngày 2026-10-20

- Khi đăng nhập thành công, tạo session với `ExpiresAt = CreatedAt + 30 ngày` (2592000 giây). Refresh/hoạt động người dùng không gia hạn mốc này; rotation giữ nguyên `sid`.
- Mỗi access token có `exp = thời điểm cấp + 1 giờ`; mỗi refresh token mới có `ExpiresAt = thời điểm cấp + 7 ngày`, kể cả token cấp khi rotation. Không cắt ngắn thời hạn riêng của token theo hạn session.
- Token chỉ được dùng để truy cập/refresh khi cả token và session còn hiệu lực. Khi `now >= UserSessions.ExpiresAt`, introspection trả `active: false` cho access token và refresh bị từ chối, dù thời hạn riêng của token chưa hết. Người dùng phải đăng nhập lại để tạo session mới.
- Ví dụ refresh vào ngày 28 tạo refresh token có hạn riêng đến ngày 35, nhưng chỉ dùng để refresh đến trước mốc hết hạn session ngày 30. Quy tắc này không thay đổi ngoại lệ xác định session để logout bằng token cũ ở UC04.
- Giai đoạn đầu không dùng `LastSeenAt` làm thời hạn không hoạt động; trường này phục vụ hiển thị hoạt động gần nhất. Refresh token 7 ngày không đồng nghĩa tự động đăng xuất sau 7 ngày không thao tác, vì client có thể refresh nền. Thu hồi phiên hoặc khóa tài khoản vẫn có thể kết thúc quyền sử dụng trước hạn.

Đây là chính sách thiết kế đã chốt, chưa triển khai API; TTL Service JWT vẫn chờ quyết định. TTL registration token được chốt riêng bên dưới.

<a id="google-linking"></a>

## Tự liên kết Google với tài khoản Local — Q07 chốt một phần ngày 2026-10-20

UC08 A1 tự liên kết Google identity chưa tồn tại với tài khoản Local có cùng email đã được Google xác minh, không yêu cầu nhập lại mật khẩu Local hoặc thêm bước xác thực chủ tài khoản Local.

Server phải xác minh Google ID Token hợp lệ trước khi sử dụng `sub`, email và trạng thái email đã xác minh; không coi email hoặc cờ xác minh do client tự khai là bằng chứng danh tính. Khi đủ điều kiện liên kết, thêm UserIdentities với `Provider = GOOGLE`, `ProviderUserId = Google sub`, `UserId` của tài khoản hiện có; không tạo Users mới, không thay mật khẩu hoặc role. User phải ACTIVE để đăng nhập, tạo session và nhận token; user BANNED không được cấp token.

**Bổ sung UC08 ngày 2026-11-22.** Tự liên kết yêu cầu email Gmail hoặc Google Workspace đã xác minh. Với Workspace, dùng claim `hd` do Google ký. Tài khoản Local phải có mật khẩu và chưa gắn identity Google khác. Email đã thuộc tài khoản hiện có nhưng không đủ điều kiện liên kết trả `401 GOOGLE_TOKEN_INVALID`. Email bên thứ ba đã xác minh vẫn dùng được để đăng ký mới nếu chưa trùng. Q07 chốt đọc danh sách client ID từ cấu hình từng môi trường. [Triển khai UC08](../features/user-google-auth.md)

<a id="google-registration-ttl"></a>

## Thời hạn registrationToken — đã chốt ngày 2026-10-20

`registrationToken` dùng để hoàn tất đăng ký Google có thời hạn **10 phút (600 giây) kể từ lúc cấp**, không gia hạn. Khi người dùng sửa username trùng hoặc dữ liệu không hợp lệ, có thể gửi lại trong thời hạn còn lại; thao tác này không kéo dài TTL. Khi token hết hạn, người dùng thực hiện lại bước xác minh Google để nhận token mới.

Token gắn với danh tính Google đã được server xác minh, chỉ dùng cho bước hoàn tất đăng ký, không thay thế access token hoặc refresh token. TTL 10 phút không tự bảo đảm dùng một lần; đã chốt chống đăng ký lặp dựa trên Google identity như bên dưới. Chính sách OTP và mật khẩu được chốt riêng bên dưới. [UC08 đã triển khai](../features/user-google-auth.md).

<a id="google-replay"></a>

## Chống đăng ký Google lặp — Q08 đã chốt ngày 2026-10-20

- Server xác minh registrationToken còn hạn, hợp lệ và đúng mục đích hoàn tất đăng ký; lấy Google sub và email từ danh tính đã được xác minh trong token, không nhận danh tính thay thế do client tự khai.
- Tra cứu UserIdentities theo `Provider = GOOGLE` và `ProviderUserId = Google sub`. Nếu identity đã tồn tại, từ chối hoàn tất đăng ký; không tạo user, không tạo session và không cấp token đăng nhập. Người dùng chuyển sang luồng đăng nhập Google.
- Nếu identity chưa tồn tại, tạo user, identity, role READER, session và refresh token trong cùng transaction. Chỉ trả token đăng nhập sau khi commit. Ràng buộc UNIQUE `(Provider, ProviderUserId)` ngăn request đồng thời tạo cùng identity; request gặp xung đột rollback toàn bộ phần đăng ký.
- Username trùng hoặc dữ liệu sai: cho sửa và gửi lại khi registrationToken còn hạn, không gia hạn TTL. Transaction đã rollback có thể thử lại khi token còn hạn.
- Bổ sung ngày 2026-10-26: email trong registrationToken đã được tài khoản khác sử dụng trước khi hoàn tất trả HTTP 409 EMAIL_ALREADY_EXISTS, rollback đăng ký; người dùng quay lại đăng nhập Google theo luồng đã xác nhận. Không tự liên kết hoặc cấp token ở request hoàn tất bị từ chối.
- Nếu đăng ký đã commit nhưng client không nhận được response, người dùng đăng nhập Google; không dùng registrationToken để lấy lại hoặc cấp thêm token đăng nhập. Token hết hạn phải xác minh Google lại.

Phạm vi vẫn 7 bảng, không thêm Redis hoặc kho lưu trạng thái tiêu thụ từng token. Đây là chống đăng ký lặp dựa trên sự tồn tại của identity, không phải bảo đảm dùng một lần tuyệt đối theo từng token. Nếu identity bị xóa khi token còn hạn, cơ chế này không chứng minh được token đã từng dùng; chủ dự án đã chấp nhận giới hạn này. Quyết định không cấp phép thêm chức năng xóa identity. Chưa triển khai API.

<a id="otp-password-policy"></a>

## OTP và mật khẩu — Q05 đã chốt ngày 2026-10-20

Áp dụng OTP email cho `REGISTER`, `PASSWORD_RESET`, `SET_PASSWORD`:

- Mã gồm 6 chữ số, hiệu lực 10 phút (600 giây) kể từ lúc cấp, chỉ dùng một lần.
- Mỗi mã cho phép tối đa 5 lần nhập sai. Sau lần sai thứ 5, mã không còn được chấp nhận kể cả khi nhập đúng; người dùng phải yêu cầu mã mới theo giới hạn gửi.
- Hai lần cấp mã cho cùng email và purpose cách nhau tối thiểu 60 giây; tối đa 5 lần trong cửa sổ trượt 1 giờ cho cùng email và purpose.
- Khi cấp mã mới, mã cũ cùng email và purpose mất hiệu lực. Gửi lại không xóa lịch sử giới hạn gửi trong giờ đó.
- Đánh dấu mã đã dùng và tạo tài khoản/đổi hoặc thiết lập mật khẩu phải nằm trong cùng transaction.
- Không chuyển tài khoản sang `BANNED` vì nhập sai OTP. Giới hạn này áp dụng cho việc xác minh mã.
- Chủ dự án bỏ yêu cầu bổ sung giới hạn request theo IP tại Gateway khỏi đề xuất này; không đặt ngưỡng IP chờ chốt.

Chính sách mật khẩu dùng chung khi đăng ký, đổi, reset và thiết lập mật khẩu lần đầu:

- Dài **6–128 ký tự**, cho phép khoảng trắng và Unicode.
- Không bắt buộc tổ hợp chữ hoa, chữ thường, chữ số hoặc ký tự đặc biệt.
- Không tự trim hoặc cắt ngắn mật khẩu.
- Không kiểm tra từ chối mật khẩu phổ biến/đã bị lộ theo danh sách.
- Không bắt đổi mật khẩu định kỳ nếu không có dấu hiệu lộ lọt.

Đây là chính sách thiết kế đã xác nhận, chưa triển khai kiểm tra hoặc cấu hình runtime. [Q06 được chốt bổ sung ngày 2026-10-31](#otp-email-delivery) về SMTP, lỗi gửi/retry; không giả định database và dịch vụ email commit nguyên tử. Q08 đã chốt cơ chế chống đăng ký Google lặp, quy tắc cấp mã mới làm mất hiệu lực mã cũ và ràng buộc mã REGISTER bên dưới.

<a id="password-otp-flow"></a>

## Xác minh OTP khi reset/thiết lập mật khẩu — Q13 đã chốt ngày 2026-10-25

Chủ dự án xác nhận UC05 và UC09 gửi OTP cùng mật khẩu mới và xác nhận mật khẩu trong một request hoàn tất. Server xác minh OTP và kiểm tra mật khẩu trong request này; chỉ lưu mật khẩu khi mọi điều kiện hợp lệ. Không thêm API xác minh OTP riêng trước bước nhập mật khẩu hoặc token/ticket xác minh. Phạm vi giữ nguyên 7 bảng/20 API.

- UC05 dùng `POST /api/v1/auth/reset-password` với `email`, `verificationCode`, `newPassword`, `confirmPassword`; không yêu cầu đăng nhập.
- UC09 dùng `POST /api/v1/users/me/password/set` với `verificationCode`, `newPassword`, `confirmPassword`; yêu cầu phiên đăng nhập hợp lệ, email lấy từ tài khoản đang xác thực.
- Đánh dấu OTP đã dùng, lưu mật khẩu và thu hồi mọi phiên/refresh token liên quan trong cùng transaction. Chính sách OTP/mật khẩu và yêu cầu đăng nhập lại giữ nguyên.

Quyết định này thay cách chia bước trong Word được đối chiếu ngày 2026-10-22; file Word chưa được cập nhật hoặc đối chiếu lại trong đợt này. Q13 chốt cách xác minh và nhóm trường gửi chung; schema JSON và HTTP/lỗi đã được chốt riêng ở các mục Q09 bên dưới. Các chi tiết chưa được nêu vẫn thuộc Q09 còn mở. UC05 và UC09 đã triển khai theo quyết định này.

<a id="json-schema-contract"></a>

## Schema JSON — Q09 chốt một phần ngày 2026-10-25

Chủ dự án xác nhận đề xuất giữ envelope hiện có, bổ sung quy tắc bắt buộc/null/validation và tái sử dụng schema. Hợp đồng HTTP chi tiết duy trì tại [quy tắc schema JSON](../api/json-schema.md), áp dụng cho 20 API hiện tại; chỉ cập nhật docs, chưa tạo OpenAPI hoặc code API.

- Envelope luôn có `success`, `messageCode`, `message`, `data`; `data` theo schema cụ thể hoặc null khi không trả dữ liệu. Introspection giữ form request và JSON RFC 7662 không bọc envelope.
- Chốt bảng trường request bắt buộc/không null; `phoneNumber` khi đăng ký được bỏ qua hoặc null. Request JSON từ chối trường ngoài danh sách, dùng `additionalProperties: false` khi mô tả schema.
- Chốt validation theo V3 và chính sách mật khẩu/OTP hiện hành; số điện thoại là chuỗi 8–15 chữ số, có thể bắt đầu bằng `+`, không cố định đầu số Việt Nam. User ID integer dương/int32, session ID UUID; thời gian dạng chuỗi có múi giờ, response UTC.
- PATCH hồ sơ: bỏ qua trường để giữ nguyên; `fullName` không null/trắng; `phoneNumber: null` để xóa, chuỗi rỗng bị từ chối; body phải có ít nhất một trường hợp lệ.
- Tái sử dụng schema hồ sơ/cặp token; response hồ sơ luôn có `phoneNumber` có thể null, `roles`/`linkedProviders` luôn là mảng. Giữ biến thể Google riêng và schema tối thiểu của API nội bộ.

Required/null response và biến thể Google được chốt bổ sung tại [schema response](#response-schema-contract), HTTP/lỗi tại mục bên dưới; [ba API phiên](#session-response-contract) và [introspection](#introspection-contract) chốt ngày 2026-10-26. Q09 chưa đóng: tình huống/mã/chi tiết ngoài danh mục vẫn cần xác nhận. Không coi việc chốt các schema này là đã chốt xác thực service hoặc mọi hành vi tích hợp.

<a id="response-schema-contract"></a>

## Schema response — Q09 chốt bổ sung ngày 2026-10-25

Chủ dự án xác nhận đề xuất schema response sau khi làm rõ required/null, tái sử dụng cấu trúc và các biến thể Google. Chi tiết trường/kiểu và phạm vi áp dụng duy trì tại [schema response](../api/json-schema.md#responses); chỉ cập nhật tài liệu, chưa tạo OpenAPI hoặc code API.

- Mọi trường liệt kê trong UserProfile, TokenPair, OtpRequestResult, InternalUserSummary, UserStatusResult và GoogleRegistrationResult đều bắt buộc xuất hiện. Chỉ UserProfile.phoneNumber nhận null; các trường khác của các schema này không null. Mảng rỗng trả `[]`. Giữ nguyên nhóm trường hiện hành, `data.user`/`data.token` khi hoàn tất đăng ký Google và `data: null` ở bốn thao tác không trả dữ liệu của 16 API gốc.
- Ba biến thể đăng nhập Google giữ hai cờ boolean bắt buộc: identity đã có false/false, tự liên kết false/true, cần đăng ký true/false theo thứ tự isNewUser/accountLinked. Nhánh đăng nhập có nhóm token và cờ; nhánh cần đăng ký có nhóm dữ liệu đăng ký và cờ.
- Nhánh cần đăng ký luôn có email, fullName, suggestedUserName, registrationToken và hai cờ. email/registrationToken không null; fullName nhận null khi không có tên phù hợp từ Google, suggestedUserName nhận null khi không tạo được gợi ý hợp lệ. Gợi ý username không giữ chỗ hoặc bảo đảm còn trống. Request hoàn tất đăng ký và hồ sơ sau đăng ký vẫn yêu cầu họ tên hợp lệ, không null.
- Client bỏ qua trường response mới chưa sử dụng; backend chỉ trả trường được đưa vào hợp đồng, dùng DTO response riêng. Giữ quy tắc request JSON từ chối trường lạ.

Schema phiên/phân trang, revokedCount và ba mã thành công API phiên đã được [chốt bổ sung ngày 2026-10-26](#session-response-contract); [danh mục mã phản hồi](#response-code-contract) và [introspection](#introspection-contract) chốt cùng ngày. Tình huống/mã ngoài danh mục vẫn thuộc Q09 còn mở. Xác nhận này không lựa chọn cơ chế xác thực nội bộ hoặc cấu hình JWT còn chờ quyết định.

<a id="session-response-contract"></a>

## Response API phiên — Q09 chốt bổ sung ngày 2026-10-26

Chủ dự án xác nhận đề xuất hoàn thiện ba API quản lý phiên UC10–UC12. Tổng phạm vi vẫn là 20 API; schema response của 16 API gốc và ba API phiên đã chốt, [introspection](#introspection-contract) được chốt bổ sung cùng ngày. Chỉ cập nhật docs, chưa tạo OpenAPI hoặc triển khai API. Chi tiết trường/kiểu duy trì tại [API phiên](../api/sessions.md#session-list), schema liên kết tại [schema JSON](../api/json-schema.md#session-responses).

- SessionItem luôn có id, deviceName, clientType, createdAt, lastSeenAt, expiresAt, isCurrent. Chỉ deviceName/clientType nhận null; deviceName tối đa 150 ký tự, clientType WEB/ANDROID nếu có. Session ID UUID, thời gian date-time UTC. lastSeenAt là hoạt động đã ghi nhận, không khẳng định online hoặc quyết định hết hạn.
- UC10 liệt kê phiên của mình chưa thu hồi/chưa hết hạn. page integer/int32 từ 0, mặc định 0; size integer/int32 1–100, mặc định 20. Sắp xếp cố định createdAt giảm dần rồi id tăng dần. Sai kiểu/giới hạn trả 400. Trang vượt kết quả trả 200/items rỗng, giữ page/size được yêu cầu; không tự đưa phiên hiện tại lên đầu, phiên này có thể ở trang khác. Danh sách có thể thay đổi giữa các lần tải.
- SessionPage luôn có items (array SessionItem, có thể rỗng), page, size, totalElements; không trường nào null. totalElements integer/int64 từ 0, đếm toàn bộ phiên phù hợp, không phải kích thước trang.
- UC11 thành công HTTP 200/data null. Phiên đích của mình đã thu hồi hoặc hết hạn vẫn trả kết quả chung nếu phiên gọi hợp lệ; không ghi đè thời điểm/lý do thu hồi cũ, không cập nhật lại phiên hết hạn. Giữ lỗi 404 cho phiên không tồn tại/thuộc người khác và 400 khi chọn phiên hiện tại.
- UC12 thành công HTTP 200, data chỉ có revokedCount bắt buộc/không null, integer/int64 từ 0. Chỉ đếm số phiên còn hiệu lực được chính thao tác này thu hồi thành công; không đếm phiên hiện tại, phiên đã thu hồi/hết hạn hoặc số refresh token. Không có phiên cần thu hồi/gọi lại khi chưa có phiên mới trả 0. Transaction thất bại trả lỗi, không trả số đếm một phần. Login mới sau thao tác vẫn được phép.
- Chốt ba mã thành công: SESSION_LIST_SUCCESS, SESSION_REVOKE_SUCCESS, OTHER_SESSIONS_REVOKED; nội dung message là minh họa, client không so sánh chuỗi message. [HTTP/lỗi](../api/http-errors.md#session-success-codes) duy trì ánh xạ.

Các mã thành công của 16 API gốc và bộ mã validation được [chốt bổ sung cùng ngày](#response-code-contract), [introspection](#introspection-contract) cũng đã chốt schema/lỗi/header. Tình huống/mã ngoài danh mục và xác thực nội bộ vẫn còn mở. Quyết định này không chốt mã lý do thu hồi nội bộ, lịch cập nhật LastSeenAt hoặc thời gian xóa UserSessions.

<a id="http-error-contract"></a>

## HTTP và lỗi — Q09 chốt một phần ngày 2026-10-25

Chủ dự án xác nhận đề xuất HTTP status, danh mục messageCode và envelope lỗi. Chi tiết và ánh xạ vào 20 operation duy trì tại [HTTP/lỗi](../api/http-errors.md); chỉ cập nhật tài liệu, chưa viết code hoặc OpenAPI.

- Thành công dùng 200; đăng ký Local và hoàn tất đăng ký Google dùng 201. V1 dùng 400 cho lỗi định dạng/validation, không dùng 422; giữ 401/403/404/409/429/500/503 theo nhóm nguyên nhân, method/media type sai dùng 405/415.
- Lỗi giữ envelope bốn trường với success false; validation dùng `VALIDATION_ERROR` và `data.errors` không rỗng, mỗi phần tử có `field`, `code`, `message`; `$` chỉ toàn bộ body. Lỗi nghiệp vụ/xác thực không cần chỉ ra trường dùng data null. Không trả lại dữ liệu xác thực đã nhập hoặc thông tin nội bộ.
- Chốt danh mục mã theo tình huống trong tài liệu HTTP/lỗi, dùng UPPER_SNAKE_CASE ổn định; client dựa HTTP status/messageCode, không so sánh message. Mã con xác nhận mật khẩu không khớp là `PASSWORD_MISMATCH`; [bộ mã validation bổ sung ngày 2026-10-26](#response-code-contract) thay phần còn chờ, không suy ra mã công khai từ framework.
- Giữ ngoại lệ đã chốt cho quên mật khẩu, logout, thu hồi phiên lặp và introspection; PATCH cùng giá trị vẫn trả 200. Introspection dùng JSON riêng, không bọc envelope chung.
- Vượt giới hạn gửi OTP dùng 429 kèm Retry-After tính bằng giây. Đạt giới hạn nhập sai OTP dùng 400 `OTP_ATTEMPTS_EXCEEDED`; 503 không tự làm client xóa token hoặc kết luận phiên bị thu hồi.

Q09 còn mở cho các trường hợp/mã ngoài [danh mục mã phản hồi](#response-code-contract) và [introspection chốt ngày 2026-10-26](#introspection-contract). Q03/Q06/Q10 được xác nhận riêng ngày 2026-10-31 ở các mục bổ sung bên dưới, không suy ra từ bảng HTTP cũ; cấu hình Service JWT Q03/Q11a vẫn mở, user access token Q14 đã chốt riêng.

<a id="response-code-contract"></a>

## Danh mục mã phản hồi — Q09 chốt bổ sung ngày 2026-10-26

Chủ dự án xác nhận đề xuất giữ các mã lỗi đã chốt, xác nhận mã thành công đang có trong ví dụ và bổ sung các mã còn thiếu. Danh mục/ánh xạ đầy đủ duy trì tại [HTTP/lỗi](../api/http-errors.md); chỉ cập nhật docs, chưa tạo OpenAPI hoặc code API.

- Chốt mã thành công của 16 API gốc theo đề xuất, gồm ba nhánh của POST /api/v1/auth/google; tên/HTTP status theo [bảng mã thành công](../api/http-errors.md#success-codes). Riêng thiết lập mật khẩu chốt PASSWORD_SET_SUCCESS, thay SET_PASSWORD_SUCCESS trong ví dụ cũ; danh mục nguồn giữ tên lịch sử. Cùng ba mã API phiên đã chốt, 19 API dùng envelope có danh mục thành công xác định. Introspection không dùng messageCode.
- Bổ sung AUTHENTICATION_REQUIRED (401) khi chưa cung cấp thông tin xác thực cho API được bảo vệ, METHOD_NOT_ALLOWED (405) và UNSUPPORTED_MEDIA_TYPE (415). Dùng envelope lỗi, success false, data null; không dùng mã thiếu xác thực thay validation trường password thiếu trong JSON login. Thông tin xác thực đã cung cấp nhưng sai dùng mã tương ứng; hợp đồng xác thực service còn Q03. Không tự áp ba mã này cho introspection.
- Chốt [10 mã con validation](../api/http-errors.md#validation-codes): REQUIRED, TYPE_MISMATCH, NOT_BLANK, INVALID_LENGTH, INVALID_FORMAT, INVALID_VALUE, OUT_OF_RANGE, UNKNOWN_FIELD, EMPTY_PATCH và PASSWORD_MISMATCH. Dùng HTTP 400/messageCode VALIDATION_ERROR, mã con nằm trong data.errors[].code. JSON hỏng/thiếu toàn bộ body bắt buộc giữ INVALID_REQUEST. Chỉ áp dụng quy tắc của trường; không tự cấm khoảng trắng hoặc trim mật khẩu/token.
- Giữ mã nghiệp vụ/token/OTP đã chốt. Bổ sung ánh xạ hoàn tất đăng ký Google: email trong registrationToken đã được tài khoản khác sử dụng trước khi hoàn tất trả 409 EMAIL_ALREADY_EXISTS, rollback đăng ký, hướng người dùng quay lại đăng nhập Google theo luồng đã xác nhận.
- Giữ ngoại lệ LOGOUT_SUCCESS với token không tìm thấy và thông báo chung PASSWORD_RESET_CODE_SENT khi email không tồn tại. Tên mã không tự chốt hành vi gửi email lỗi tại Q06 hoặc retry/quản trị tại Q10. Nội dung message chỉ để hiển thị, không dùng làm điều kiện xử lý của client.

Q09 vẫn mở cho tình huống/mã ngoài danh mục đã nêu; [introspection](#introspection-contract) đã chốt bổ sung cùng ngày. Tại thời điểm 2026-10-26, cơ chế/lỗi xác thực service, quản trị/gửi email và thứ tự kiểm tra nội bộ chưa chốt; các phần đó được [xác nhận bổ sung ngày 2026-10-31](#internal-service-auth), không suy ra từ danh mục mã cũ. Chưa đặt thứ tự ưu tiên chung cho mọi tổ hợp validation.

<a id="introspection-contract"></a>

## Introspection — Q09 và nguồn roles của Q14 chốt ngày 2026-10-26

Chủ dự án xác nhận bộ hợp đồng introspection: request form, hai biến thể response thành công, nguồn roles, body lỗi và header. Tất cả 20 API đã có schema request/response được xác nhận trong phạm vi được nêu; điều này không đồng nghĩa hoàn tất toàn bộ security/hành vi tích hợp hoặc đã triển khai. Chi tiết request/response duy trì tại [introspection](../api/sessions.md#introspect), bộ lỗi/header tại [HTTP/lỗi](../api/http-errors.md#introspection-errors).

- Request chỉ nhận token bắt buộc/string không rỗng và token_type_hint tùy chọn/string; giữ nguyên token, không trim. Thiếu/rỗng token, lặp tham số hoặc trường ngoài danh sách trả 400 invalid_request. Hint chỉ là gợi ý, không giới hạn bằng enum access_token và có thể bị bỏ qua để xác định loại token thực tế.
- Gateway chỉ được introspect user access token. Refresh token, registrationToken hoặc Service JWT gửi vào trường token trả 200/active false. Hint refresh_token với user access token hợp lệ vẫn kiểm tra access token. Kiểm tra danh tính/quyền Gateway trước khi xử lý token người dùng.
- Khi active true, bắt buộc đủ chín trường không null: active, sub, sid, token_type, iss, aud, exp, iat, roles. sub là string biểu diễn User ID; sid UUID; token_type Bearer; aud luôn là array string không rỗng; exp/iat integer/int64 theo giây Unix lấy từ user JWT. Giữ exp là hạn JWT, không cắt theo hạn phiên; phiên hết hạn thì active false dù JWT còn hạn.
- Q14 đã chốt nguồn roles: lấy role hiện tại qua UserRoles/Roles tại thời điểm introspection, không lấy role của Gateway hoặc chỉ dựa vào role trong JWT từ lúc đăng nhập. roles luôn là array string, không có role thì []. Không thêm API quản lý role hoặc chốt chính sách thay đổi role ngoài V1.
- Token sai/hết hạn/sai mục đích, user BANNED, phiên không hợp lệ hoặc token Gateway không được phép biết thông tin trả HTTP 200 chỉ có active false; không trả user/role/lý do hoặc các trường khác dưới dạng null.
- Chốt tám trường hợp lỗi theo bảng HTTP/lỗi: 401 thiếu xác thực body {}; 401 Service JWT sai/hết hạn với invalid_token; 401 thiếu quyền với insufficient_scope; 400 form sai, 405 method sai và 415 media type sai cùng invalid_request; 503 phụ thuộc tạm lỗi với temporarily_unavailable; 500 lỗi ngoài dự kiến với server_error. Body lỗi khác object rỗng chỉ có trường error string không null, không dùng envelope/messageCode chung.
- Mọi response dùng Content-Type application/json và Cache-Control no-store. 401 có WWW-Authenticate Bearer, thêm error tương ứng khi invalid_token/insufficient_scope; 405 có Allow POST. Không chuyển lỗi danh tính/quyền Gateway hoặc lỗi hạ tầng thành active false. Gateway tiếp tục không cache active response theo Q04.

Q11a vẫn mở cho bên phát Service JWT Gateway, thuật toán, issuer/audience/subject, TTL, tập claim/cách biểu diễn quyền và phân phối/rotation khóa. Quyền Gateway tokens:introspect được [chốt bổ sung trong Q03 ngày 2026-10-31](#internal-service-auth); không suy ra từ quyết định introspection 2026-10-26. [Q14](#access-token-key-pair) đã chốt riêng issuer/audience, kid và quy trình cấp/phân phối/thay khóa user access token ngày 2026-10-31; nguồn roles đã chốt từ database. Q03/Q06/Q10 được chốt riêng ở các mục bổ sung bên dưới; các tình huống/mã ngoài danh mục vẫn mở. Chỉ cập nhật tài liệu, chưa tạo OpenAPI, code API hoặc cấu hình JWT.

<a id="register-otp-binding"></a>

## Ràng buộc OTP đăng ký — Q08 đã chốt ngày 2026-10-20

OTP đăng ký chỉ gắn với **email và `Purpose = REGISTER`**, không gắn với username. Người dùng có thể đổi username giữa bước xin mã và hoàn tất đăng ký mà vẫn dùng mã cho cùng email nếu mã đáp ứng đầy đủ điều kiện hiệu lực đã chốt. Việc đổi username không gia hạn mã hoặc đặt lại số lần thử.

Đổi email phải xin mã cho email mới; không được dùng mã cấp cho email cũ. Mã REGISTER không dùng cho PASSWORD_RESET hoặc SET_PASSWORD. Username vẫn tuân theo quy tắc dữ liệu và ràng buộc duy nhất hiện có; việc API request-code nhận userName không có nghĩa mã bị ràng buộc với trường này. Đây là thiết kế, chưa triển khai; không cần thêm cột username vào VerificationCodes.

<a id="refresh-reuse"></a>

## UC03 — dùng lại refresh token đã rotation đã chốt ngày 2026-10-20

Khi UC03 nhận lại refresh token đã rotation, hệ thống từ chối cấp token mới; không thu hồi cả session chỉ vì request dùng lại token cũ. Token cũ tiếp tục bị thu hồi, không được rotation lần hai. Token thay thế và session không bị thu hồi do sự kiện này, nhưng vẫn phải đáp ứng các điều kiện hiệu lực thông thường khi sử dụng.

Quyết định này không thay đổi logout UC04: token cũ còn bản ghi vẫn có thể xác định session để thực hiện yêu cầu đăng xuất và thu hồi session. Chính sách lưu giữ lịch sử token đã chốt bên dưới; hợp đồng lỗi chi tiết còn chờ chốt. Đây là thiết kế, chưa triển khai API.

<a id="logout"></a>

## UC04 — xử lý logout đã chốt ngày 2026-10-20

Chủ dự án chấp nhận logout thu hồi cả session. Refresh token đã rotation, bị thu hồi hoặc hết hạn vẫn được dùng để xác định đúng session nếu server còn lưu bản ghi; không được dùng token đó để cấp token mới, chọn session khác hoặc thu hồi toàn bộ tài khoản.

- Nếu xác định được session còn hiệu lực: thu hồi session và các refresh token còn hiệu lực liên quan trong cùng transaction.
- Nếu session đã thu hồi/hết hạn: trả kết quả thành công, không ghi đè thời điểm/lý do thu hồi trước đó.
- Nếu token không tồn tại hoặc không còn xác định được session: trả kết quả đăng xuất chung, không tiết lộ token có tồn tại; chỉ xác nhận đăng xuất phía client, không khẳng định session đã thu hồi phía server.
- Nếu database lỗi hoặc transaction không hoàn tất: trả lỗi, không thông báo thu hồi thành công. Client có thể xóa token để thoát trên thiết bị nhưng phải thông báo chưa xác nhận được việc thu hồi phía server.

Client xóa access token và refresh token khi đăng xuất. Hậu điều kiện phân biệt thu hồi phía server thành công với chỉ xóa token phía client. Chủ dự án chấp nhận đánh đổi: người giữ refresh token cũ có thể buộc chính session gắn với token đó đăng xuất. Chính sách lưu giữ lịch sử token đã chốt bên dưới; hợp đồng HTTP chi tiết còn chờ chốt. Đây là yêu cầu thiết kế, chưa triển khai API; chủ dự án sẽ cập nhật bản DOCX.

<a id="refresh-retention"></a>

## Lưu giữ lịch sử refresh token — đã chốt ngày 2026-10-20

Giữ toàn bộ bản ghi RefreshTokens và liên kết rotation của một session đến khi session kết thúc, cộng thêm 7 ngày (604800 giây). Không xóa riêng token đã rotation, thu hồi hoặc hết hạn trong khi session còn hiệu lực.

- Session chưa bị thu hồi: thời điểm đủ điều kiện dọn là `UserSessions.ExpiresAt + 7 ngày`.
- Session đã bị thu hồi: thời điểm đủ điều kiện dọn là `min(UserSessions.RevokedAt, UserSessions.ExpiresAt) + 7 ngày`.
- Tác vụ dọn dự kiến chạy mỗi ngày một lần, theo lô; chỉ dọn phiên đã kết thúc và đến thời điểm đủ điều kiện. Xóa toàn bộ refresh token cùng phiên trong một transaction, không chọn xóa từng token chỉ theo RefreshTokens.ExpiresAt.
- Sau khi dọn, refresh bằng token cũ bị từ chối vì không tìm thấy; logout theo UC04 trả kết quả chung và client xóa token, không khẳng định vừa thu hồi được phiên phía server.

Thời gian giữ thêm 7 ngày không gia hạn hiệu lực token/session. Chính sách này không thêm bảng hoặc Redis, không quyết định thời gian lưu/xóa bản ghi UserSessions. Chưa triển khai tác vụ dọn hoặc chạy xóa dữ liệu; migration hiện có giữ nguyên.

<a id="session-revocation"></a>

## UC11 và phạm vi đặc tả — tổng hợp bàn giao 2026-10-22

UC11 chỉ đăng xuất một phiên khác của chính người dùng. UI đánh dấu phiên hiện tại và không cho chọn phiên đó; server vẫn kiểm tra sessionId khác sid đã xác minh. Request trực tiếp chọn phiên hiện tại bị từ chối, không thay đổi phiên/token. Đăng xuất bản thân dùng UC04; UC12 giữ phiên hiện tại khi thu hồi tất cả phiên khác. Quy tắc này thay đề xuất cũ trong API phiên cho phép chọn phiên hiện tại.

Chủ dự án không yêu cầu thêm luồng ngoại lệ riêng về đăng ký Local trùng trong lúc chờ OTP hoặc mô tả kiểm tra trùng lần hai; vẫn giữ ràng buộc UNIQUE hiện có, không hiểu quyết định này thành cho phép lưu dữ liệu trùng. Word tập trung chuỗi tương tác Actor–hệ thống; TTL, chính sách, transaction và rollback được lưu trong docs, không bắt buộc lặp trong Word.

Các vấn đề còn lại được theo dõi tại [quyết định còn mở](open-decisions.md).

<a id="internal-service-auth"></a>

## Xác thực service và actor Admin — Q03 chốt ngày 2026-10-31

**Cập nhật ngày 2026-11-10:** phần Service JWT/quyền service và thứ tự kiểm tra đầy đủ dưới đây là thiết kế đích sau khi hoàn tất chức năng, theo [quyết định hoãn xác thực service](#deferred-service-auth). Trong giai đoạn chức năng, mặc định tin tưởng service, bắt đầu từ kiểm tra actor Admin khi cần rồi đến nghiệp vụ; giữ nguyên kiểm tra actor.

Chủ dự án chấp nhận đề xuất Q03/Q06/Q10 và phần bổ sung Q09, ngoại trừ toàn bộ phần đề xuất cấu hình JWT Q11a/Q14 để nghiên cứu thêm. Chỉ cập nhật docs; chưa tạo OpenAPI, code API, dependency hoặc cấu hình security.

- Admin Service và Borrow Service dùng Service JWT riêng trong `Authorization: Bearer <service-jwt>`. Mỗi service tự ký bằng khóa riêng được User Service tin cậy; token này chứng minh service gọi, không thay access token người dùng.
- Phạm vi quyền được xác nhận: Borrow có `users:read`; Admin có `users:read` và `users:status:write`; Gateway có `tokens:introspect`. User Service giới hạn quyền theo service đã được tin cậy; service không được tự nâng quyền bằng cách thêm scope vào JWT. Cách biểu diễn claim quyền thuộc cấu hình JWT chưa chốt.
- API trạng thái yêu cầu thêm access token của quản trị viên trong header `X-Admin-Access-Token`. User Service xác minh user token, phiên, user ACTIVE và role ADMIN hiện tại từ database; không tin actorId/role do client tự khai. Header này không thay Service JWT trong Authorization.
- Kiểm tra API nội bộ theo thứ tự: danh tính service → quyền service → actor Admin khi cần → nghiệp vụ; trả lỗi của bước đầu tiên không đạt. Lỗi HTTP chi tiết tại [bổ sung Q09](#integration-error-contract).
- Cấu hình thuật toán, issuer/audience/subject, TTL, tập claim và phân phối/rotation khóa Service JWT vẫn **PENDING DECISION** tại Q03/Q11a, kể cả bên phát Service JWT Gateway. Không coi đề xuất RS256/5 phút, các định danh mẫu, kid hoặc phương án public key/JWKS dành cho Service JWT là đã chốt. Cấu hình [user access token Q14](#access-token-key-pair) đã được xác nhận riêng sau đó; không cache introspection giữ nguyên.

<a id="otp-email-delivery"></a>

## Gửi email OTP — Q06 chốt hành vi ngày 2026-10-31

Dùng SMTP của tài khoản email dự án, gửi đồng bộ với timeout hữu hạn. Nhà cung cấp/tài khoản, host/port, thông tin xác thực và giá trị timeout cụ thể cấu hình theo môi trường, chưa chọn nhà cung cấp cụ thể hoặc ghi secret trong docs/Git.

1. Kiểm tra giới hạn gửi; lưu hash OTP mới và vô hiệu mã cũ cùng email/purpose trong transaction, rồi commit.
2. Sau commit mới gửi email; không giữ transaction database trong lúc chờ SMTP. OTP gốc chỉ dùng để gửi, không lưu/log mã gốc.
3. Một lần cấp mã đã commit vẫn tính vào giới hạn gửi dù SMTP lỗi hoặc timeout. Không phục hồi mã cũ, không gia hạn mã mới, không tự tạo mã khác để retry; người dùng xin lại theo giới hạn Q05. Không có cơ chế tự gửi lại bền vững trong V1.

| API xin OTP | SMTP nhận thư thành công | SMTP lỗi hoặc timeout sau commit |
| --- | --- | --- |
| Đăng ký REGISTER | HTTP 200, REGISTER_CODE_SENT | HTTP 503, SERVICE_UNAVAILABLE |
| Thiết lập mật khẩu SET_PASSWORD | HTTP 200, SET_PASSWORD_CODE_SENT | HTTP 503, SERVICE_UNAVAILABLE |
| Quên mật khẩu PASSWORD_RESET | HTTP 200, PASSWORD_RESET_CODE_SENT với thông báo chung | Vẫn HTTP 200, cùng kết quả chung; ghi lỗi vận hành nội bộ |

Ngoại lệ quên mật khẩu tránh thêm dấu hiệu phân biệt email tồn tại qua lỗi gửi mail; email không tồn tại tiếp tục trả thông báo chung đã chốt. Không che lỗi database/hạ tầng ngoài bước gửi SMTP thành thành công; áp dụng HTTP/lỗi chung. Mã không bị tự vô hiệu chỉ vì SMTP lỗi/timeout, vì thư có thể đã được nhận để gửi.

SMTP nhận thư chưa bảo đảm thư đã vào Inbox. Nếu tiến trình dừng giữa commit và gửi, mã vẫn đã được cấp, người dùng phải xin lại theo giới hạn hiện hành. Chấp nhận giới hạn này trong V1; không thêm bảng outbox, hàng đợi hoặc cam kết database/email nguyên tử.

<a id="admin-status-contract"></a>

## Retry, cạnh tranh và audit trạng thái — Q10 chốt ngày 2026-10-31

- Request tiếp tục gửi trạng thái đích ACTIVE hoặc BANNED. Gửi lại trạng thái đang có trả HTTP 200 USER_STATUS_UPDATE_SUCCESS; không ghi đè thời điểm/lý do thu hồi cũ. Mở khóa không khôi phục phiên/token.
- Lệnh khóa/mở khóa cùng user khóa cùng bản ghi user và xử lý tuần tự. Trạng thái cuối theo thứ tự thực hiện trong database, không cam kết theo thời điểm client gửi. Các writer khác vẫn phải tuần tự hóa với thu hồi theo yêu cầu nhất quán; chưa chọn toàn bộ thứ tự khóa hoặc isolation level.
- Timeout không chứng minh transaction chưa commit. Admin đọc lại user bằng API tra cứu để đối soát, không tự gửi lại lệnh trạng thái cũ. Gửi lại sau đối soát là lệnh mới, không cam kết exactly-once. Ví dụ khóa đã commit nhưng mất response, rồi có lệnh mở khóa: retry lệnh khóa cũ có thể khóa lại tài khoản.
- V1 từ chối khóa đối tượng đang có role ADMIN, kể cả tự khóa, bằng HTTP 403 ACCESS_DENIED. Quy tắc không bổ sung API quản lý role hoặc cơ chế thay đổi ADMIN.
- Admin Service ghi audit yêu cầu và kết quả; User Service ghi sự kiện gồm service, actor, user đích, trạng thái trước/sau, thời gian và request ID. Không ghi token/OTP/hash/secret, không thêm bảng; không tuyên bố audit log ngoài database nguyên tử với transaction cập nhật trạng thái.

<a id="integration-error-contract"></a>

## Lỗi tích hợp bổ sung — Q09 chốt một phần ngày 2026-10-31

Bổ sung hai mã dùng envelope chung, success false và data null: HTTP 401 SERVICE_TOKEN_INVALID khi Service JWT đã cung cấp nhưng sai/hết hạn; HTTP 401 ADMIN_ACTOR_INVALID khi token quản trị viên đã cung cấp nhưng sai/hết hạn/phiên mất hiệu lực. Thiếu xác thực dùng AUTHENTICATION_REQUIRED; thiếu quyền hoặc khóa ADMIN bị cấm dùng ACCESS_DENIED. SMTP tạm lỗi dùng SERVICE_UNAVAILABLE với ngoại lệ PASSWORD_RESET ở [Q06](#otp-email-delivery).

Thứ tự kiểm tra API nội bộ theo [Q03](#internal-service-auth). Giữ nguyên body lỗi/header introspection riêng, không áp hai mã mới cho introspection và không đặt thứ tự ưu tiên cho mọi tổ hợp validation. Danh mục/ánh xạ duy trì tại [HTTP/lỗi](../api/http-errors.md). Q09 chỉ còn tình huống/mã/chi tiết ngoài phần đã xác nhận; cấu hình Service JWT Q03/Q11a tiếp tục PENDING DECISION, user access token Q14 đã chốt riêng.

<a id="user-security-uc02"></a>

## Nền tảng bảo mật người dùng và UC02 — chốt ngày 2026-11-10

- Chủ dự án chọn nền tảng đầy đủ: hash password, ký/xác minh JWT, xác thực user/phiên và principal dùng lại; chỉ thêm endpoint login UC02, chưa làm refresh/logout/introspection hoặc Service JWT. Giữ V1–V6 và 7 bảng/20 operation.
- Chọn Argon2id, không cần tương thích hash cũ; tham số memory 19 MiB, iterations 2, parallelism 1, salt 16 byte, hash 32 byte, prefix `{argon2id}`. Không tự tạo user dự án, đổi password/hash hoặc fallback plaintext.
- JWT không có claim roles; xác thực đọc role hiện tại từ database. Giữ Q14; thêm `typ=at+jwt` và dung sai JWT 30 giây: từ chối tại `now >= exp + 30 giây` hoặc `iat > now + 30 giây`. Hạn phiên vẫn tuyệt đối, không có dung sai.
- Login chỉ nhận identifier/password; DeviceName/ClientType/UserAgent null, LastSeenAt do default lúc insert, chưa cập nhật theo request. Refresh token opaque ngẫu nhiên 32 byte, lưu SHA-256 hex; token trả JSON sau commit.
- User Bearer đúng chữ ký nhưng user không tồn tại/BANNED hoặc phiên mất hiệu lực trả 401 SESSION_INACTIVE. Login vẫn 401 INVALID_CREDENTIALS khi không tìm thấy/sai password, 409 PASSWORD_NOT_CONFIGURED nếu hash null, 403 ACCOUNT_BANNED sau khi password đúng. Hash không hỗ trợ/hỏng không được xác thực. Đây là ánh xạ user Bearer, không thay lỗi actor Admin/introspection đã chốt.
- Login giữ khóa PESSIMISTIC_WRITE trên user đến commit; tạo phiên/refresh token và ký JWT trong cùng transaction. Lỗi ký/lưu/commit rollback; controller chỉ trả kết quả sau commit. Mỗi login thành công tạo phiên mới, không thu hồi phiên cũ. Các writer tiếp theo phải khóa cùng user để tuần tự hóa.
- Runtime stateless, tắt Basic/form login/logout mặc định/CSRF và default user tự sinh; chỉ GET tài liệu và path login công khai. Các đường còn lại giữ bảo vệ user Bearer cho đến khi endpoint tương ứng được yêu cầu triển khai. Không thêm CORS, rate limit login, JWKS, Redis hoặc blacklist.

Implementation, cấu hình và giới hạn hiện hành duy trì tại [bảo mật người dùng](../features/user-security.md); kết quả kiểm thử tại [hướng dẫn phát triển](../guides/development.md#kiểm-thử-hiện-có). Các quyết định lịch sử không đồng nghĩa các endpoint còn lại đã chạy.

<a id="refresh-logout-uc03-uc04"></a>

## Refresh/logout UC03–UC04 — chốt ngày 2026-11-11

Chủ dự án duyệt kế hoạch và yêu cầu triển khai hai endpoint hiện có, giữ 7 bảng/20 operation và V1–V6. Không triển khai thêm API khác, Service JWT, cleanup hoặc cơ chế grace period/cấp lại token sau khi mất response refresh.

- Chốt ưu tiên lỗi UC03: **token → user → phiên**. Token không tồn tại/hết hạn/đã thu hồi trả 401 REFRESH_TOKEN_INVALID, kể cả khi user BANNED hoặc phiên kết thúc. Token hợp lệ mới xét user: BANNED trả 403 ACCOUNT_BANNED; user không còn hoặc phiên thiếu/sai owner/hết hạn/thu hồi trả 401 SESSION_INACTIVE.
- UC03/UC04 dùng READ_COMMITTED, projection owner → khóa user PESSIMISTIC_WRITE → đọc lại token/phiên và lấy now. Cùng khóa với login; writer password/status/revoke sau này phải giữ quy ước này. Trả thành công sau commit, rollback lỗi lưu/ký/commit.
- Giữ rotation một lần, cùng sid, TTL access/refresh độc lập và hạn phiên tuyệt đối đã chốt. Không cập nhật LastSeenAt trong UC03–UC04; chính sách cập nhật chung vẫn chưa chốt.
- UC04 tiếp tục chấp nhận token cũ/hết hạn/đã rotation còn xác định được phiên, không yêu cầu user ACTIVE. Phiên còn hiệu lực ghi lý do LOGOUT và thu hồi refresh token còn hiệu lực cùng transaction; phiên đã kết thúc hoặc token không xác định được phiên trả kết quả chung, không ghi đè lịch sử. Lỗi database/commit không chuyển thành thành công.
- Hai endpoint dùng refresh token trong JSON, bỏ qua Bearer cũ/sai và không nhận token qua cookie/query/Authorization. Mọi response, gồm lỗi validation/nghiệp vụ, có Cache-Control no-store. Các path khác giữ bảo vệ hiện có.

Implementation tại [bảo mật UC03–UC04](../features/user-security.md#refresh-và-logout-uc03uc04); HTTP tại [refresh](../api/current-contract.md#refresh), [logout](../api/current-contract.md#logout) và [bộ lỗi](../api/http-errors.md#operations).

<a id="user-profile-uc06"></a>

## Hồ sơ UC06 — chốt ngày 2026-11-12

Chủ dự án duyệt kế hoạch và yêu cầu triển khai GET/PATCH hồ sơ theo hợp đồng hiện hành, giữ nguyên V1–V6, 7 bảng và 20 operation. Không mở rộng trường hồ sơ hoặc thêm endpoint nghiệp vụ khác.

- GET dùng READ_COMMITTED/readOnly; lấy user từ principal đã xác thực, user không còn tồn tại trả 401 SESSION_INACTIVE. Roles/providers đọc từ database, sắp xếp theo tên; hasPassword dựa trên hash khác null. Giữ đủ trường UserProfile hiện hành.
- PATCH dùng READ_COMMITTED và khóa user PESSIMISTIC_WRITE, cùng khóa với login/refresh/logout; sau khóa lấy now rồi đọc lại phiên. User không còn/không ACTIVE hoặc phiên thiếu, sai owner, hết hạn/thu hồi trả 401 SESSION_INACTIVE, không lưu. Đây là lựa chọn chủ dự án xác nhận khi lập kế hoạch.
- Chỉ cập nhật fullName/phoneNumber theo cờ presence; thiếu giữ nguyên, phoneNumber null để xóa. Hai PATCH cùng user tuần tự; khác trường không làm mất cập nhật của nhau, cùng trường theo thứ tự thực hiện trong database. Không cam kết thứ tự client gửi.
- Trigger V5 giữ UpdatedAt; cùng giá trị vẫn thành công và không đổi timestamp. Không sửa phiên/token, LastSeenAt, mật khẩu, role, trạng thái hoặc identity. Dựng DTO trong transaction, chỉ trả thành công sau commit; lỗi lưu/dựng DTO/commit rollback.
- Giữ filter Bearer và các lỗi đã chốt; không thêm Service JWT, dependency hoặc migration. Không mở lại các quyết định còn chờ ngoài UC06.

Implementation và cách kiểm thử duy trì tại [hồ sơ cá nhân](../features/user-profile.md); ranh giới transaction tại [requirements](../design/requirements.md#ranh-giới-transaction).

<a id="user-password-uc07"></a>

## Đổi mật khẩu UC07 — chốt ngày 2026-11-13

Chủ dự án duyệt kế hoạch và yêu cầu triển khai PUT /api/v1/users/me/password, giữ V1–V6, 7 bảng/20 operation và không mở endpoint khác.

- Chủ dự án chọn **chỉ thu hồi bản ghi còn hiệu lực**: phiên/token chưa thu hồi và chưa hết hạn tại now của thao tác. Giữ nguyên bản ghi đã hết hạn hoặc đã thu hồi, không ghi đè thời điểm/lý do cũ. Phiên do UC07 thu hồi ghi PASSWORD_CHANGED; token còn hiệu lực vẫn bị thu hồi dù phiên chứa nó đã kết thúc.
- READ_COMMITTED, khóa user PESSIMISTIC_WRITE cùng login/refresh/logout/PATCH; lấy now sau khóa và đọc lại phiên. User không tồn tại/không ACTIVE hoặc phiên thiếu/sai owner/thu hồi/hết hạn trả 401 SESSION_INACTIVE trước kiểm tra mật khẩu.
- PasswordHash null trả 409 PASSWORD_NOT_CONFIGURED; mật khẩu hiện tại sai hoặc hash hỏng/không hỗ trợ trả 400 CURRENT_PASSWORD_INCORRECT. Hash mới dùng Argon2id hiện có; không thêm quy tắc cấm mật khẩu mới trùng mật khẩu hiện tại.
- Đổi hash và thu hồi mọi phiên/token còn hiệu lực, kể cả phiên gọi, cùng transaction; chỉ trả 200 PASSWORD_CHANGE_SUCCESS/data null sau commit. Lỗi hash/lưu/thu hồi/commit rollback; không cấp token mới. Client xóa token và đăng nhập lại.
- Giữ identity Google, roles, hồ sơ, LastSeenAt, metadata và liên kết rotation. UpdatedAt do trigger V5 quản lý. Không thêm Service JWT, dependency hoặc cleanup.

Implementation và kiểm thử duy trì tại [mật khẩu](../features/user-password.md); hợp đồng HTTP tại [UC07](../api/current-contract.md#password-change). Các mục PENDING DECISION ngoài UC07 giữ nguyên.

<a id="user-sessions-uc10-uc12"></a>

## Quản lý phiên UC10–UC12 — chốt ngày 2026-11-14

Chủ dự án chọn hai mã RevocationReason riêng: UC11 SESSION_REVOKED, UC12 OTHER_SESSIONS_REVOKED; tiếp tục giữ LastSeenAt đã lưu, chưa cập nhật theo request. Sau đó duyệt kế hoạch và yêu cầu triển khai ba endpoint hiện hành; giữ 7 bảng, 20 operation và V1–V6.

- UC10 dùng REPEATABLE_READ/readOnly, kiểm tra lại user ACTIVE và phiên gọi trong snapshot; cùng now cho kiểm tra, đếm và lấy trang. Danh sách/tổng nhất quán trong một response; các lần tải khác nhau có thể thay đổi. Phân trang/sắp xếp/schema giữ hợp đồng đã chốt.
- UC11/UC12 dùng READ_COMMITTED, khóa user PESSIMISTIC_WRITE cùng login/refresh/logout/password/PATCH, lấy now sau khóa rồi đọc lại phiên gọi. User không còn/không ACTIVE hoặc phiên thiếu/sai owner/thu hồi/hết hạn trả SESSION_INACTIVE trước nghiệp vụ thu hồi.
- UC11 chỉ thu hồi phiên khác còn hiệu lực cùng token còn hiệu lực của phiên đó; phiên đích đã kết thúc trả kết quả chung và không sửa phiên/token. Giữ lỗi chọn phiên hiện tại và 404 không tồn tại/khác owner đã chốt.
- UC12 chỉ chọn các phiên khác còn hiệu lực; thu hồi token còn hiệu lực thuộc nhóm phiên đó trước, rồi thu hồi phiên, cùng transaction/now. Không xử lý lại token của phiên đã kết thúc. Giữ phiên hiện tại và token của nó. revokedCount đếm số phiên thực sự cập nhật, không đếm token.
- Chỉ trả thành công sau commit; lỗi ghi/dựng kết quả/commit rollback toàn bộ. Giữ lịch sử đã hết hạn/thu hồi, liên kết rotation, metadata, LastSeenAt và các dữ liệu ngoài phiên/token. Không thêm cleanup, Service JWT hoặc introspection.

Implementation tại [quản lý phiên](../features/user-sessions.md), HTTP tại [API phiên](../api/sessions.md), kiểm thử tại [development](../guides/development.md#kiểm-thử-hiện-có). Chính sách cập nhật LastSeenAt chung và mã lý do khóa tài khoản vẫn chưa chốt.

<a id="gateway-introspection-implementation"></a>

## Triển khai introspection cho Gateway — ngày 2026-11-15

Chủ dự án duyệt kế hoạch triển khai endpoint theo hợp đồng hiện hành, tái sử dụng nền tảng bảo mật, kiểm thử và đồng bộ docs/OpenAPI. Giữ 7 bảng, 20 operation và V1–V6; không mở rộng endpoint khác.

- Giữ [quyết định hoãn Service JWT](#deferred-service-auth): mặc định tin tưởng service gọi, xác minh user access token từ form cùng user/phiên/roles; Service JWT/quyền Gateway và các lỗi 401 riêng bổ sung sau khi hoàn tất chức năng.
- Tái sử dụng transaction readOnly của authenticator hiện hữu, không mở transaction bao ngoài hoặc khóa user; bắt lỗi inactive sau khi transaction xác thực kết thúc. Không ghi LastSeenAt hoặc cache kết quả.
- Giữ request form/JSON riêng, schema, lỗi/header đã xác nhận; query/cookie/Authorization không thay token trong form. Không chuyển lỗi hạ tầng thành active false.
- Đây là endpoint User Service, không phải triển khai Gateway hoặc hoàn tất bảo mật service. Chi tiết implementation tại [API phiên/introspection](../api/sessions.md#introspect); các quyết định còn mở giữ nguyên.

<a id="internal-user-get-implementation"></a>

## Triển khai GET user nội bộ — ngày 2026-11-15

Chủ dự án yêu cầu thực hiện kế hoạch GET /api/v1/internal/users/{id} theo hợp đồng hiện hành, tái sử dụng nền tảng, kiểm thử trên database riêng và cập nhật docs/OpenAPI.

- Áp dụng quyết định hoãn Service JWT ngày 2026-11-10. Chain riêng cho đúng mẫu path tra cứu mặc định tin tưởng service gọi, bỏ qua Authorization; đặt Cache-Control no-store cho cả thành công/lỗi. Service JWT/users:read và lỗi 401/403 giữ trong hợp đồng đích cho bước sau.
- Service dùng READ_COMMITTED/readOnly, đọc user và roles hiện tại bằng repository hiện hữu, dựng InternalUserSummary trong transaction. Roles sắp xếp theo tên từ truy vấn; mảng rỗng trả []. Trả cả ACTIVE/BANNED, không yêu cầu phiên người dùng để tra cứu.
- ID integer dương/int32, validation theo bộ mã hiện hữu; user không tồn tại trả 404 USER_NOT_FOUND. Lỗi hạ tầng giữ 503/500 theo nền tảng.
- Phạm vi đợt này là operation đọc trên 7 bảng/V1–V6. Chi tiết implementation duy trì tại [tích hợp nội bộ](../api/internal-integration.md#tra-cứu-user), kết quả test tại [development](../guides/development.md#kiểm-thử-hiện-có).

<a id="internal-user-status-implementation"></a>

## Triển khai PATCH trạng thái user nội bộ — ngày 2026-11-17

Chủ dự án chọn ACCOUNT_BANNED làm RevocationReason khi khóa; X-Admin-Access-Token chứa JWT nguyên giá trị, không có tiền tố Bearer; yêu cầu khóa cả actor và user đích theo ID tăng dần, kiểm tra lại JWT/actor/phiên/ADMIN sau khóa. Sau đó duyệt kế hoạch và yêu cầu triển khai, kiểm thử, đồng bộ docs/OpenAPI; giữ 7 bảng/20 operation và V1–V6.

- READ_COMMITTED, khóa mỗi ID duy nhất một lần, lấy now sau đủ khóa; kiểm tra lại thời hạn JWT theo dung sai hiện có, actor/phiên/ADMIN hiện tại trước nghiệp vụ user đích. Thiếu actor token dùng AUTHENTICATION_REQUIRED; JWT hoặc phiên không hợp lệ dùng ADMIN_ACTOR_INVALID; actor có token/phiên hợp lệ nhưng không ACTIVE hoặc thiếu ADMIN dùng ACCESS_DENIED.
- Chuyển ACTIVE sang BANNED cập nhật status và thu hồi mọi phiên/token chưa thu hồi, chưa hết hạn cùng transaction/now. Token còn hiệu lực vẫn được thu hồi khi phiên chứa nó đã kết thúc. Giữ lịch sử đã kết thúc, LastSeenAt, metadata và liên kết rotation; phiên do thao tác thu hồi ghi ACCOUNT_BANNED.
- Cấm yêu cầu BANNED cho đối tượng ADMIN, kể cả tự khóa hoặc đối tượng đã BANNED. Trạng thái trùng trả 200 nhưng không ghi lại user/phiên/token; mở khóa không phục hồi phiên/token. Chỉ trả thành công sau commit; lỗi ghi/thu hồi/commit rollback.
- Audit log sau commit, kể cả cùng trạng thái: actor, user đích, trạng thái trước/sau, thời gian UTC và request ID UUID server tạo. Service là UNVERIFIED_INTERNAL_CALLER, serviceAuthenticated=false; không thêm header bắt buộc/bảng audit. Lỗi log sau commit không đảo kết quả thành công; log không nguyên tử/bền vững cùng database, có thể mất khi tiến trình dừng.
- Giữ hoãn Service JWT: Authorization bị bỏ qua trên đúng path trạng thái, không xác minh danh tính/quyền service. Actor vẫn bắt buộc; không mở rộng API khác. Implementation tại [tích hợp nội bộ](../api/internal-integration.md#cap-nhat-trang-thai-implementation).
