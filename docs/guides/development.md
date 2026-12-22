# Hướng dẫn phát triển và kiểm thử

Hướng dẫn quy trình thay đổi code, chạy kiểm thử và bảo trì tài liệu cho Library User Service. Để xem cấu hình môi trường cục bộ, đọc [local-development.md](local-development.md). Nhật ký chi tiết các đợt chạy test cũ được lưu tại [changelog.md](../changelog.md#lich-su-kiem-thu).

## Bắt đầu

Cần JDK 25, PostgreSQL 15+ và `backend/.env`. Mọi lệnh Maven phải chạy từ `backend/` để import `.env` đúng vị trí. Không lưu mật khẩu thực vào docs hoặc commit `.env`.

## Quy trình thay đổi

1. Đọc [kiến trúc](../design/architecture.md), [quyết định đã xác nhận](../decisions/confirmed-decisions.md) và use case liên quan. Hiện 20/20 API V1 đã triển khai, gồm hai phần mở rộng GET hồ sơ và GET user nội bộ. Xem [trạng thái các API Wallet](../api/README.md#user-wallet-design) và [schema V7–V9](../design/data-model.md#user-wallet-schema). Hỏi chủ dự án trước khi giải quyết yêu cầu chưa rõ.
2. Tra cứu operation tại [bản đồ API](../api/README.md) và bản hiện hành được liên kết; [source-catalog.md](../api/source-catalog.md) chỉ để truy vết Excel. Chốt các mục `PENDING DECISION` liên quan trước khi tích hợp. Xem [phương án xác thực đã chốt](../decisions/confirmed-decisions.md#internal-api-key).
3. Khi được yêu cầu triển khai, viết code và kiểm thử hành vi; thêm migration mới nếu cần thay schema đã chia sẻ (không sửa migration đã áp dụng). Giữ transaction tách khỏi HTTP, không trả entity chứa hash và khóa cùng bản ghi user để tuần tự với các writer hiện có (xem [foundation.md](../design/foundation.md) và [requirements.md](../design/requirements.md#ranh-giới-transaction)).
4. Với yêu cầu docs-only, chỉ sửa và kiểm tra tài liệu (link, anchor, JSON, OpenAPI). Không chạy migration hay đụng database không cần thiết.
5. Cập nhật hiện trạng tại [docs/README.md](../README.md), bổ sung mốc mới vào [changelog.md](../changelog.md) và ghi rõ các kiểm tra thực sự đã chạy.

## Kiểm thử hiện có

### Kết quả kiểm thử mới nhất

**2026-12-21 — Xóa mềm và gói VIP.** Maven Wrapper chạy trên Java 25, PostgreSQL 18.4 biệt lập (`UserDB_test`, Flyway V1–V12, tắt import `.env`). Đạt **503/503 test**, không lỗi, không bỏ qua. Đã kiểm tra nâng từ V11 có dữ liệu, điều kiện xóa, thu hồi phiên, rollback, cạnh tranh với đăng nhập, giữ cọc, cập nhật hội viên và mua VIP. Các ca thanh toán dùng Admin HTTPS giả lập, kiểm tra cả đơn cũ và IPN đến muộn. Chưa chạy xuyên suốt với Admin và VNPAY thật. Sau lượt kiểm thử, [V12 đã áp dụng trên `UserDB_DEV` ngày 22/12/2026](../decisions/confirmed-decisions.md#project-db-v12).

**2026-12-21 — Điều chỉnh D01 sang Hex.** 491/491 test đạt, không lỗi hoặc bỏ qua trên Java 25 và PostgreSQL 18.4 biệt lập (`UserDB_test`, V1–V11, tắt import `.env`). Kiểm tra khóa Hex với cả chữ hoa và chữ thường, phát hiện trùng sau giải mã, từ chối Base64 cũ, sai độ dài và ký tự ngoài bảng Hex. Các test HTTP, OpenAPI và Admin HTTPS giả lập dùng khóa Hex tạm.

**2026-12-21 — Internal API Key.** Trước thay đổi đạt 420/420. Sau thay đổi đạt 490/490, 0 lỗi, 0 bỏ qua. Maven Wrapper ngoại tuyến, Java 25, PostgreSQL 18.4 tạm trên loopback, `UserDB_test`, Flyway V1–V11, tắt import `.env`. Lượt nền đầu chạm giới hạn kết nối PostgreSQL. Chạy lại với `-Dspring.datasource.hikari.minimum-idle=0` cho test để các context không giữ nhiều kết nối chờ. [Phạm vi kiểm tra](#internal-key-tests)

**2026-12-20 — Hợp đồng lỗi API Key.** `ApiDocumentationTests` đạt 16/16, không lỗi hoặc bỏ qua. Chạy riêng bằng Maven Wrapper ngoại tuyến, Java 25, không dùng DB. Đã kiểm tra OpenAPI cho [P01–P03](../api/http-errors.md#internal-key-errors), gồm challenge của khóa và JWT actor cùng JSON riêng của introspection. Các ca [kiểm thử xử lý request và Gateway](#internal-key-tests) vẫn là kế hoạch.

<a id="admin-statistics-tests"></a>

**Thống kê tài khoản và doanh thu VIP cho Admin**

**2026-12-16 — 419/419 test đạt** trong 58 lớp, 0 lỗi, 0 bỏ qua. Bốn lớp [thống kê](#admin-read-tests) đạt 16/16, `MembershipPurchaseIntegrationTests` đạt 10/10 và `ApiDocumentationTests` đạt 15/15. Lượt đầu gặp lỗi quyền truy cập khi JUnit dọn thư mục tạm Windows. Lượt đạt dùng `-DargLine=-Djava.io.tmpdir=<thư mục tạm trong backend/target>` cho JVM kiểm thử. Chạy Maven Wrapper ngoại tuyến, Java 25, bỏ import `.env`, pool tối đa 5 kết nối mỗi context, PostgreSQL 18.4 UTF-8 biệt lập trên loopback với `UserDB_test` và Flyway V1–V11. Dùng IPN giả lập.

Đã chạy `EXPLAIN (ANALYZE, BUFFERS)` cho ba truy vấn với bảng tạm chứa 10.000 tài khoản, 11.000 liên kết vai trò và 20.000 đơn giả lập. Lần đo với `WEEK` tháng 12/2026 ghi nhận 25,72 ms cho tổng quan, 2,49 ms cho đăng ký mới và 2,98 ms cho doanh thu. Các truy vấn quét tuần tự trên bảng tạm, transaction đã rollback. Đây là số đo cục bộ trên dữ liệu giả lập, không dùng làm cam kết độ trễ. Không thêm index hoặc migration.

<a id="admin-user-list-tests"></a>

**Danh sách tài khoản cho Admin**

**2026-12-16 — 401/401 test đạt**, 0 lỗi, 0 bỏ qua trong 54 lớp. Chạy Maven Wrapper ngoại tuyến với Java 25 và PostgreSQL 18.4 UTF-8 tạm trên loopback, `UserDB_test`, Flyway V1–V11. Ba lớp cho API 32 đạt 10/10 và `ApiDocumentationTests` đạt 14/14.

Lượt hồi quy đầu hết kết nối do nhiều Spring context giữ pool và một test OpenAPI so sánh thứ tự trường trong `required`. Đã kiểm tra tập trường độc lập với thứ tự. Lượt chạy lại đặt `max_connections=350` trên PostgreSQL tạm và `SPRING_DATASOURCE_HIKARI_MINIMUMIDLE=1` cho tiến trình test. Cấu hình ứng dụng và DB dự án giữ nguyên.

Ba lớp `InternalUserListServiceTests`, `InternalUserListHttpTests`, `InternalUserListIntegrationTests` kiểm tra [API 32](../api/internal-user-management.md#internal-user-list). Nhóm tích hợp dùng HTTP và PostgreSQL thật, cố định `Clock`, tạo dữ liệu riêng và dọn theo ID. Một transaction khác thêm tài khoản sau bước đếm để kiểm tra snapshot của trang. Request tiếp theo phải thấy tài khoản vừa thêm.

| Nhóm | Trường hợp kiểm tra |
| --- | --- |
| Tìm kiếm | [P01–P04](../decisions/confirmed-decisions.md#admin-user-search), khớp từng trường, Unicode dạng tổ hợp, hoa thường, dấu tiếng Việt, `đ`/`d`, khoảng trắng và ký tự đặc biệt theo nghĩa đen. |
| Hạng và phân trang | VIP tại biên hết hạn, hạn trống, hạ thủ công, nhiều role, trùng thời điểm tạo, offset lớn, trang rỗng và tổng số tài khoản. |
| HTTP và OpenAPI | Tham số sai, lỗi hạ tầng, `no-store`, tập trường trả về, quyền `users:list` và cách ly các đường dẫn khác. |

<a id="session-cleanup-tests"></a>

**Dọn phiên và refresh token định kỳ**

**2026-12-12 — 390/390 test đạt**, 0 lỗi và 0 bỏ qua. Maven Wrapper chạy ở chế độ offline với Java 25 và PostgreSQL 18.4 biệt lập trên `UserDB_test`, Flyway V1–V11. Trong đó có 4 ca `SessionCleanupJobTests` và 6 ca `SessionCleanupIntegrationTests` mới cho [P01–P09](../decisions/confirmed-decisions.md#session-cleanup).

Các test dùng `UserSecurityTestKeys` tắt lịch dọn tự động. Nhóm tích hợp dùng schema ngẫu nhiên riêng vì [tác vụ](../design/requirements.md#session-cleanup) quét toàn bộ bảng. Test chủ động gọi job với `Clock` cố định. Kiểm tra lịch bằng biểu thức cron và múi giờ trong cấu hình. Kiểm tra cạnh tranh bằng các transaction độc lập trên PostgreSQL, với hai luồng xử lý và request HTTP thật.

| Tình huống | Hành vi đã kiểm tra |
| --- | --- |
| Phiên còn hiệu lực, có token hết hạn, đã thu hồi hoặc đã rotation | Giữ toàn bộ chuỗi và liên kết thay thế. Token cũ vẫn xác định được phiên cho UC04. |
| Phiên hết hạn tự nhiên hoặc bị thu hồi sớm | Tính từ thời điểm kết thúc sớm hơn. Ngay trước mốc 7 ngày giữ toàn bộ dữ liệu, đúng mốc xóa cả chuỗi token trong cùng transaction. |
| Phiên đã kết thúc 15 ngày, ngay trước và đúng mốc 30 ngày | Giữ phiên trước mốc. Từ đúng mốc, chỉ xóa khi không còn token tham chiếu. |
| Lỡ lịch, tồn đọng quá cả hai mốc, hơn 100 phiên hoặc một phiên có hơn 100 token | Lượt tiếp theo xử lý hết các lô có thể khóa, token trước phiên. Không chia chuỗi token của một phiên giữa các lô. |
| Chạy lại, hai luồng dọn chạy đồng thời, refresh/logout cạnh tranh | Không xóa trùng, không xóa phiên đang hoạt động. Phiên bị bỏ qua do khóa vẫn được xét lại. Kiểm tra [UC03, UC04, UC10–UC12 và introspection](../api/sessions.md#lưu-giữ-refresh-token-đã-chốt) trước và sau khi dọn. |
| Lỗi lúc xóa hoặc commit | Rollback toàn bộ lô lỗi, giữ các lô đã commit, thử lại ở lượt sau. Kiểm tra log chỉ cộng số liệu đã commit và bỏ qua nội dung thông báo lỗi. |

<a id="wallet-topup-verification"></a>

**2026-12-12 — Nạp ví và IPN VNPAY.** Cả **86/86 test** được chọn từ bộ 380 test đều đạt, 0 lỗi, 0 bỏ qua. Lượt chạy dùng Java 25, Maven Wrapper offline và PostgreSQL tạm biệt lập (`UserDB_test`, Flyway V1–V11).

| Nhóm kiểm thử | Số ca đạt |
| --- | ---: |
| `VnpaySandboxAdapterTests` | 27 |
| `WalletTopUpServiceTests` | 6 |
| `WalletTopUpIntegrationTests` | 19 |
| `WalletTopUpMigrationTests` | 3 |
| `WalletTransactionIntegrationTests` | 9 |
| `MembershipPurchaseIntegrationTests` | 9 |
| `ApiDocumentationTests` | 13 |

**Kiểm tra riêng qua [proxy demo](local-development.md#demo-ipn-cục-bộ-bằng-ngrok)** với backend và PostgreSQL tạm, ngoài 86 test trên.

| Đường đi | Kết quả quan sát |
| --- | --- |
| GET IPN không kèm chữ ký qua HTTPS công khai → ngrok → proxy → backend | HTTP 200, `RspCode=97`. Backend nhận được request và từ chối chữ ký thiếu. Số dư không đổi. |
| Gửi hai lần cùng IPN thành công ký bằng khóa thử nghiệm qua proxy cục bộ | Lần đầu trả `00`, lần sau trả `02`. Yêu cầu chuyển từ `PENDING` sang `SUCCEEDED`. GET hồ sơ trả số dư khả dụng 50.000 đồng, đang giữ 0 đồng. GET lịch sử trả đúng một giao dịch `TOPUP` tăng 50.000 đồng. |

Backend và DB tạm đã dừng. Còn [thử bằng thẻ NCB trên Sandbox](local-development.md#wallet-topup-demo-check) để xác nhận VNPAY chấp nhận URL thanh toán, chữ ký của merchant và gửi IPN về đúng địa chỉ.

- **2026-12-12 — Gmail SMTP và Google local.** Đạt **380/380 test**, 0 lỗi và 0 bỏ qua với Java 25, Maven Wrapper offline, PostgreSQL 18.4 tạm (`UserDB_test`, Flyway V1–V11). Lần đầu 6 ca `RegistrationIntegrationTests` trả 503 vì SMTP giả lập nhận thuộc tính Gmail. Đã đặt riêng username/password trống và tắt auth/STARTTLS trong lớp test dùng máy chủ loopback. Không dựa vào `spring.config.import=` để cô lập các thuộc tính SMTP từ `.env`. Các ca UC05/UC09 dùng `JavaMailSender` giả lập, UC08 dùng JWKS giả lập.
- Đã chạy lại riêng nhóm OTP và Google sau khi điền cấu hình local. Cả 34 ca đều đạt. Nhóm này nằm trong bộ 380 test trên.

<a id="gmail-google-local"></a>

**Kiểm tra với dịch vụ thật ngày 2026-12-12** dùng PostgreSQL biệt lập (`UserDB_test`). Chủ dự án xác nhận đã nhận email và đăng nhập Google thành công. [Hướng dẫn cấu hình](local-development.md#cau-hinh-otp-smtp)

- **UC01** — Spring xác thực Gmail SMTP qua STARTTLS. API xin mã trả `200 REGISTER_CODE_SENT`, tạo đúng một OTP đăng ký có hạn 600 giây. Lượt thử dừng ở bước nhận thư. UC05 và UC09 mới kiểm thử với dịch vụ thư giả lập.
- **UC08** — Backend tải JWKS Google qua HTTPS. Trên trang thử tại `http://localhost:5173`, lần đầu nhận `200 GOOGLE_REGISTRATION_REQUIRED`, hoàn tất đăng ký nhận `201 GOOGLE_REGISTER_SUCCESS`, đăng nhập lại nhận `200 GOOGLE_LOGIN_SUCCESS`.
- **Phạm vi Web** — Trang tạm trong `backend/target/` dùng proxy cùng origin và đã dừng. Khi gọi trực tiếp từ origin trên sang backend khác cổng, preflight của hai API xin OTP và đăng nhập Google thiếu `Access-Control-Allow-Origin`. Cần kiểm tra đường kết nối của frontend chính thức và thử riêng Android.

- **2026-12-09 — Mua/gia hạn VIP và IPN VNPAY chung.** Toàn bộ **380 test** đạt, 0 lỗi và 0 bỏ qua với Java 25 và PostgreSQL 18.4 biệt lập (`UserDB_test`, Flyway V1–V11). Chín ca tích hợp mới dùng HTTP Admin giả lập và callback ký bằng secret test để kiểm tra tạo/đọc/gửi lại đơn, gia hạn đồng thời, tranh mã thanh toán giữa WT/MP, rollback ở COMMIT, cạnh tranh với Admin và giới hạn tác vụ hết hạn. Các ca nạp ví chạy qua IPN chung. Đối chiếu đủ 31 mapping với OpenAPI runtime. Lượt test dùng cache Maven cục bộ, bỏ import `.env` và đặt thư mục tạm JVM trong `backend/target/vip-jvm-tmp`. [Hợp đồng VIP](../api/user-membership-purchases.md)

- **2026-12-08 — Migration V11 chuẩn bị mua/gia hạn VIP.** Nhóm `MembershipPurchaseMigrationTests` đạt **3 ca**; toàn bộ suite đạt **371 test**, 0 lỗi/0 bỏ qua trên `UserDB_test` thuộc PostgreSQL 18.4 tạm biệt lập. Flyway V1–V11 trên DB trống và nâng từ V10 trên schema riêng có user/ví/cọc/ledger/yêu cầu nạp/phiên/token. Kiểm tra ba cột NOT NULL/không default, UNIQUE user/key, CHECK hạn/URL/năm trạng thái, index PENDING, ràng buộc V9 còn giữ và AppliedAt sau ExpiresAt. Guard PENDING/SUCCEEDED rollback giữ dữ liệu/schema/Flyway history V10. Dùng Java 25/Maven Wrapper offline, cache `backend/target/uc05-maven-cache`, bỏ import `.env`, pool tối đa 5 kết nối/context, lịch hết hạn tắt và JVM tmp trong `backend/target/v11-jvm-tmp`. Không áp dụng DB dự án, không sửa V1–V10 hoặc triển khai API VIP/IPN chung. [Schema V11](../design/data-model.md#membership-purchase-v11-design)

- **2026-12-07 — Backend nạp tiền VNPAY Sandbox.** Toàn bộ **368 test** đạt, 0 lỗi/0 bỏ qua trên `UserDB_test` thuộc PostgreSQL 18.4 tạm biệt lập, Flyway V1–V10. Bổ sung 27 adapter test (vector HMAC tính độc lập bằng Python, query/encoding, mapping), 6 service/job test (cấu hình thiếu, gửi lại, biên phiên, lỗi transaction và log an toàn), 19 ca HTTP/tích hợp trên PostgreSQL thật và 1 test OpenAPI. Kiểm tra rollback cả COMMIT, cạnh tranh POST/IPN/cọc, user/phiên mất hiệu lực khi chờ khóa, EXPIRED nhận thất bại/hủy trả 00, SKIP LOCKED và giới hạn 100 dòng/lượt. Chạy bằng Java 25/Maven Wrapper offline, cache `backend/target/uc05-maven-cache`, bỏ import `.env`, pool tối đa 5 kết nối/context, tắt lịch tự động và dùng thư mục JVM tạm trong `backend/target/v10-jvm-tmp`. Cấu hình VNPAY/RSA dùng dữ liệu giả; không gọi VNPAY thật. Runtime có 29 operation `IMPLEMENTED`, hai API VIP còn `DESIGN_ONLY`. Không sửa migration hoặc áp dụng vào DB dự án. [Hợp đồng và implementation](../api/user-wallet-topups.md).

- **2026-12-06 — Migration V10 chuẩn bị nạp tiền sandbox.** Nhóm `WalletTopUpMigrationTests` đạt 3 ca; toàn bộ suite đạt **315 test**, 0 lỗi, 0 bỏ qua trên `UserDB_test` thuộc PostgreSQL 18.4 tạm biệt lập với Flyway V1–V10. Kiểm tra nâng từ V9 có dữ liệu user/ví/cọc/ledger/phiên/token/đơn VIP nhưng không có yêu cầu nạp; xác minh ba cột NOT NULL/không default, UNIQUE theo user/key, CHECK hạn/URL/status, index PENDING, credit/FK/ledger append-only và ghi có sau hạn. Hai ca từ chối V10 với yêu cầu PENDING/SUCCEEDED xác nhận rollback giữ dữ liệu, schema và Flyway history ở V9. Dùng Java 25/Maven Wrapper offline, cache `backend/target/uc05-maven-cache`, bỏ import `.env`, pool tối đa 5 kết nối/context và JVM tmp `backend/target/v10-jvm-tmp`. V1–V9 không sửa; không áp dụng vào DB dự án hoặc triển khai API nạp. [Schema V10](../design/data-model.md#wallet-topup-v10-design)

- **2026-12-05 — PATCH hội viên Admin.** Toàn bộ **312 test** đạt, 0 lỗi, 0 bỏ qua trên `UserDB_test` thuộc PostgreSQL 18.4 tạm biệt lập với Flyway V1–V9. Bổ sung 6 service test, 7 HTTP test, 10 integration test và 1 test OpenAPI: kiểm tra actor/READER, hạ FREE giữ hạn, đặt lại hạn VIP, validation sau khóa, rollback cả COMMIT, audit sau commit, giữ ví/cọc/phiên/token và cạnh tranh membership/status. Lượt đạt dùng Java 25/Maven Wrapper, cache Maven cục bộ `backend/target/uc05-maven-cache`, pool tối đa 5 kết nối/context, bỏ import `.env` và thư mục JVM tạm `backend/target/internal-membership-jvm-tmp`. OpenAPI runtime có 26 operation `IMPLEMENTED`, còn 4 API thanh toán `DESIGN_ONLY`. [Hợp đồng PATCH hội viên](../api/internal-membership.md#internal-admin-membership-patch)

- **2026-12-05 — GET ví Admin.** Toàn bộ **288 test** đạt, 0 lỗi, 0 bỏ qua trên `UserDB_test` thuộc PostgreSQL 18.4 tạm biệt lập với Flyway V1–V9. Bổ sung 3 service test, 6 HTTP test, 4 integration test và 1 test OpenAPI: kiểm tra không cần xác thực service/actor, hai lỗi 404, số dư chuỗi đến giới hạn BIGINT, user BANNED, transaction READ_COMMITTED/readOnly và không ghi dữ liệu. Cập nhật các kỳ vọng số lượng operation trong test hồi quy. Lượt đạt dùng pool tối đa 5 kết nối mỗi context và `-DargLine=-Djava.io.tmpdir=<thư mục backend/target/admin-wallet-jvm-tmp>` để JVM kiểm thử dùng thư mục tạm trong workspace. OpenAPI runtime có 25 operation `IMPLEMENTED`, đặc tả Wallet còn 5 operation `DESIGN_ONLY`. Đã kiểm tra liên kết/anchor, JSON, tham chiếu YAML và diff. [Hợp đồng GET ví Admin](../api/internal-membership.md#internal-admin-wallet-get)
- **2026-12-04 — POST khấu trừ cọc cho Borrow.** Toàn bộ **274 test** đạt, 0 lỗi, 0 bỏ qua trên `UserDB_test` thuộc PostgreSQL 18.4 tạm biệt lập với Flyway V1–V9. Nhóm cọc có 39 ca tích hợp qua MockMvc, gồm khấu trừ một phần hoặc toàn bộ, lỗi vượt cọc, gửi lại, rollback và cạnh tranh giữa khấu trừ với hoàn cọc. OpenAPI runtime có 24 operation `IMPLEMENTED`, đặc tả Wallet còn 6 operation `DESIGN_ONLY`. [Hợp đồng khấu trừ cọc](../api/user-wallet-deposits.md#deposit-deduct)
- **2026-12-04 — POST hoàn cọc cho Borrow.** Toàn bộ **266 test** đạt, 0 lỗi, 0 bỏ qua trên `UserDB_test` thuộc PostgreSQL 18.4 tạm biệt lập với Flyway V1–V9. Nhóm cọc có 32 ca tích hợp qua MockMvc, gồm hoàn toàn bộ hoặc phần còn lại, khoản đã đóng, lỗi nghiệp vụ, gửi lại, rollback và cạnh tranh theo key hoặc ví. OpenAPI runtime có 23 operation `IMPLEMENTED`, đặc tả Wallet còn 7 operation `DESIGN_ONLY`. [Hợp đồng hoàn cọc](../api/user-wallet-deposits.md#deposit-release)
- **2026-12-04 — POST giữ cọc cho Borrow.** Toàn bộ **252 test** đạt, 0 lỗi, 0 bỏ qua trên `UserDB_test` thuộc PostgreSQL 18.4 tạm biệt lập với Flyway V1–V9. 19 ca tích hợp qua MockMvc kiểm tra hợp đồng lỗi, gửi lại, rollback, giới hạn số tiền và ba tình huống chờ khóa thật. Các ca ghi dữ liệu đã commit cần tài khoản sở hữu bảng để dọn đúng fixture trong một transaction trên DB kiểm thử. Đã kiểm tra tham chiếu, anchor và ví dụ `hold` của OpenAPI. Runtime có 22 operation `IMPLEMENTED`, đặc tả Wallet có 8 operation `DESIGN_ONLY`. [Hợp đồng giữ cọc](../api/user-wallet-deposits.md#deposit-hold)
- **2026-12-03 — GET lịch sử giao dịch ví.** Toàn bộ **232 test** đạt, 0 lỗi, 0 bỏ qua trên `UserDB_test` thuộc PostgreSQL 18.4 tạm biệt lập với Flyway V1–V9. 9 ca kiểm thử tích hợp xác nhận quyền sở hữu, xác thực phiên, ví thiếu hoặc trống, phân trang, thứ tự khi trùng thời điểm, chuỗi số tiền và thời điểm UTC. OpenAPI runtime có 21 operation `IMPLEMENTED`, đặc tả Wallet có 9 operation `DESIGN_ONLY`. Đã kiểm tra tham chiếu hai đặc tả và đối chiếu ví dụ lịch sử ví với schema runtime.
- **2026-12-03 — GET user nội bộ mở rộng.** Toàn bộ 222 test đạt trên `UserDB_test` thuộc PostgreSQL 18.4 biệt lập với Flyway V1–V9, 0 lỗi và 0 bỏ qua. Kiểm thử bao gồm `FREE`, `VIP` còn hạn, đúng mốc hết hạn, đã hết hạn, hạn `null`, định dạng UTC và giữ dữ liệu sau GET. OpenAPI runtime có 20 operation và đặc tả Wallet có 10 operation `DESIGN_ONLY`.
- **2026-12-03 — GET hồ sơ mở rộng:** 219 test đạt, 0 lỗi, 0 bỏ qua trên `UserDB_test` thuộc PostgreSQL 18.4 tạm với Flyway V1–V9. Kiểm thử GET bao gồm VIP còn hạn, đúng mốc hết hạn, đã hết hạn, ví thiếu và hai số dư `"0"`. Kiểm thử hồi quy xác nhận response PATCH và đăng ký Local/Google. OpenAPI runtime có 20 operation. Lượt chạy đạt dùng pool tối đa 5 kết nối cho mỗi context và thư mục tạm của JVM kiểm thử trong `backend/target`.
- **2026-11-30 — Migration V9 `MembershipPurchases`:** Flyway áp dụng đủ V1–V9 trên database trống `UserDB_test` thuộc PostgreSQL 18.4 tạm. Maven Wrapper dùng cache cục bộ và thư mục tạm JVM trong `backend/target`. Toàn bộ **215 test** đạt, 0 lỗi và 0 bỏ qua. Kiểm tra SQL nâng từ V8 có dữ liệu đã commit xác nhận 12 bảng nghiệp vụ, bảng đơn mua ban đầu rỗng, dữ liệu user, ví, cọc, lịch sử và yêu cầu nạp giữ nguyên. Kiểm tra thêm FK đến user, mã gói, giá, thời hạn, trạng thái, dữ liệu xác nhận thanh toán, thời điểm áp dụng và mã thanh toán trùng. Mọi lần áp dụng trong đợt này dùng database kiểm thử.
- **2026-11-30 — Migration V8 `WalletTopUps`:** Flyway áp dụng đủ V1–V8 trên database trống `UserDB_test` thuộc PostgreSQL 18.4 tạm. Lượt chạy lại bằng Maven Wrapper và cache cục bộ đạt **215 test**, 0 lỗi và 0 bỏ qua, với thư mục tạm JVM cho JUnit trong `backend/target`. Kiểm tra SQL riêng nâng từ V7 giữ nguyên ví, khoản cọc và lịch sử, xác nhận 11 bảng nghiệp vụ và bảng yêu cầu nạp ban đầu rỗng. Các ca SQL kiểm tra ví không tồn tại, số tiền không hợp lệ, nguồn rỗng, trạng thái, thời điểm ghi có, liên kết lịch sử và mã thanh toán trùng. Mọi lần áp dụng trong đợt này dùng database kiểm thử.
- **2026-11-29 — Migration V7 Wallet:** Flyway áp dụng đủ V1–V7 trên PostgreSQL 18.4 tạm; toàn bộ suite đạt **215 test** trên `UserDB_test`. Kiểm tra SQL nâng từ V6 có dữ liệu user, phiên và refresh token xác nhận backfill ví đúng role `READER`, trigger tạo ví khi gán `READER`, giữ token hiện có và từ chối thao tác trùng, sai chủ ví hoặc sửa/xóa lịch sử giao dịch. V7 chưa được áp dụng vào database dự án trong đợt này.
- **2026-11-23 — Hoàn tất 20/20 API V1 (UC09):** Toàn bộ suite **215 test** (0 lỗi, 0 bỏ qua) trên PostgreSQL 18.4 tạm (`UserDB_test`), SMTP và JWKS giả lập, khóa RSA tạm. OpenAPI xác nhận đủ **20 IMPLEMENTED**.

Các kết quả kiểm thử lịch sử từ 2026-11-03 đến 2026-11-22 xem tại [nhật ký kiểm thử](../changelog.md#lich-su-kiem-thu).

### Cách chạy kiểm thử từ `backend/`

- **Kiểm tra nhanh hạ tầng OpenAPI/Swagger** (không cần `.env` hoặc database):

```powershell
.\mvnw.cmd -Dtest=ApiDocumentationTests test
```

- **Kiểm tra nhóm unit/HTTP không dùng database** (không đọc `.env`, dùng repository/service giả lập và khóa RSA tạm):

```powershell
.\mvnw.cmd "-Dtest=FoundationTests,ApiDocumentationTests,UserSecurityTests,UserSecurityHttpTests,RefreshLogoutServiceTests,UserProfileServiceTests,UserProfileHttpTests,ChangePasswordServiceTests,ChangePasswordHttpTests,UserSessionServiceTests,UserSessionHttpTests,SessionCleanupJobTests,IntrospectionServiceTests,IntrospectionHttpTests,InternalUserServiceTests,InternalUserHttpTests,InternalUserListServiceTests,InternalUserListHttpTests,InternalUserStatusServiceTests,InternalUserStatusHttpTests,InternalUserWalletServiceTests,InternalUserWalletHttpTests,InternalUserMembershipServiceTests,InternalUserMembershipHttpTests" test
```

- **Chạy toàn bộ suite (gồm integration tests trên PostgreSQL thật):** database `UserDB_test` và credentials phải được chuẩn bị trước; **V6 yêu cầu `RefreshTokens` rỗng, không dùng database dự án**:

```powershell
.\mvnw.cmd "-Dspring.datasource.url=jdbc:postgresql://localhost:5432/UserDB_test" test
```

> Lưu ý: Các lớp `*IntegrationTests` và `PersistenceFoundationTests` chỉ kích hoạt khi system property `spring.datasource.url` chỉ rõ database `UserDB_test`. Test persistence rollback fixture; các test integration có commit thật và tự dọn fixture theo ID user. Test dùng khóa RSA ngẫu nhiên trong thư mục tạm, không đọc private key dự án.

## Kế hoạch kiểm thử các phần chưa triển khai

<a id="admin-read-tests"></a>

### Hai GET thống kê cho Admin

`StatisticsPeriodTests`, `InternalStatisticsServiceTests`, `InternalStatisticsHttpTests` và `InternalStatisticsIntegrationTests` kiểm tra [API 33–34](../api/README.md#admin-reads). Dùng PostgreSQL biệt lập với `UserDB_test`, không có dữ liệu khác trong kỳ thử. Kiểm tra snapshot bằng cách commit một user mới giữa hai truy vấn. `MembershipPurchaseIntegrationTests` đối chiếu doanh thu sau IPN lặp và IPN đến muộn qua nửa đêm Việt Nam.

Theo [P01–P07](../decisions/confirmed-decisions.md#admin-statistics-decisions), kiểm tra các trường hợp sau với thời điểm đọc cố định.

| Phạm vi | Trường hợp cần kiểm tra |
| --- | --- |
| API 33–34 · P01–P03 | Thiếu từng tham số hoặc cả ba (`REQUIRED`), sai định dạng ngày, `from > to`, sai `granularity`, khoảng không khớp kỳ (`INVALID_VALUE`), kỳ hoàn toàn ở tương lai (`OUT_OF_RANGE` tại `from`). Chấp nhận kỳ hiện tại có `to` ở tương lai. |
| API 33–34 · P04 | Kiểm tra đủ 24 giờ, 7 ngày, 4–6 khoảng tuần hoặc 12 tháng. Thử nửa đêm Việt Nam, tuần giao tháng và tháng 2 năm nhuận. Với `HOUR`, kiểm tra mốc UTC và bản ghi đúng cuối giờ chỉ được đếm ở giờ tiếp theo. Các mức khác tính cả ngày đầu và ngày cuối. |
| API 33–34 · P05 | Kiểm tra thứ tự và đủ số khoảng. Khoảng hiện tại giữ nguyên mốc, chỉ tính đến lúc đọc. Khoảng đã bắt đầu nhưng trống trả `false` và 0 (tiền là `"0"`). Khoảng chưa bắt đầu trả `isFuture: true` và các chỉ số `null`. Đối chiếu tổng với các giá trị khác `null`. Phân biệt không có dữ liệu với lỗi phụ thuộc. |
| API 33 · Tài khoản và hội viên | Đếm user độc lập với số role, kiểm tra `free + vipActive = totalReaders` và `vipExpired` nằm trong `free`. Đổi kỳ chỉ tác động tài khoản mới và chuỗi thời gian khi dữ liệu hiện tại giữ nguyên. |
| API 33 · P06–P07 | Kiểm tra `vipPercentage` là số JSON. Không có độc giả trả `0`. Với 2/3 VIP trả `66.67`, 1/32 trả `3.13` theo `HALF_UP`, tất cả là VIP trả `100`. |
| API 34 · Doanh thu VIP | Chỉ cộng một lần giá đã lưu của đơn thành công. Thử IPN lặp, đến muộn qua ranh giới kỳ, đổi giá gói, chỉnh hạng thủ công, nạp ví và giao dịch cọc. |

### Tích hợp và hồi quy

**Tích hợp thanh toán Sandbox xuyên suốt.** Kiểm tra [nạp ví bằng thẻ NCB](local-development.md#wallet-topup-demo-check) độc lập với Admin. Khi [thử mua/gia hạn VIP](local-development.md#mua-và-gia-hạn-vip), cần thêm API lấy gói từ Admin Service.

<a id="internal-key-tests"></a>

### Kiểm thử Internal API Key và Gateway

**Đã kiểm thử phía User ngày 2026-12-21.** `InternalApiKeyTests` kiểm tra cấu hình, khóa sai, thiếu, trùng và URL Admin. `InternalApiKeyHttpTests` chạy 44 tổ hợp quyền của 4 service với 11 operation, gồm 17 được phép qua lớp service và 27 bị chặn. Các ca có quyền dùng request sai dữ liệu hoặc thiếu actor để kiểm tra thứ tự. Các test nghiệp vụ hiện hữu gửi khóa riêng theo chiều gọi.

`MembershipPurchaseIntegrationTests` dùng `keytool` của JDK để tạo chứng thư tạm cho Admin HTTPS giả lập. Kiểm tra header chiều đi, TLS không tin cậy, redirect, 401/403, timeout và việc giữ nguyên đơn đã commit. `WalletDepositIntegrationTests` kiểm tra từ chối sai service giữ nguyên hai số dư, khoản giữ và lịch sử.

**Danh sách hồi quy và tích hợp.** Phần Gateway, Borrow, Book và Admin thật bên dưới chưa chạy xuyên suốt.

- Đối chiếu [P01–P04](../api/http-errors.md#internal-key-errors) trên [11 API nội bộ](../api/internal-integration.md#internal-key-access). Kiểm tra thiếu khóa, khóa sai, rỗng, lặp và khóa ngoài phạm vi. Xác nhận mã lỗi, JSON, `Cache-Control` và đúng challenge. Thử đồng thời khóa sai, actor sai và body sai để xác nhận ưu tiên lỗi.
- Kiểm tra cả hai PATCH với khóa Admin và JWT actor. Thử thiếu actor, phiên bị thu hồi, mất role ADMIN và mất hiệu lực trong lúc chờ khóa. Kiểm tra User lấy gói VIP bằng đúng khóa chiều User → Admin.
- Kiểm tra Gateway và ba service xác minh JWT, gọi introspection độc lập và không cache active. Theo [P05](../api/sessions.md#introspection-caller-errors), kiểm tra 401/403 do service, 500/503 và timeout đều dẫn đến 503 cho frontend, không refresh hoặc đăng xuất. Kiểm tra riêng `active: false` dẫn đến 401 và user hợp lệ thiếu quyền nhận 403. Thử quyền theo tuyến, ownership, chặn route nội bộ và loại header do client tự khai.
- Hồi quy các API công khai, refresh/logout khi access token hết hạn và IPN VNPAY có chữ ký. Kiểm tra log không chứa token hoặc khóa.

### Hồi quy ví và VIP

GET lịch sử ví và ba API giữ/hoàn/khấu trừ cọc đã có kiểm thử tích hợp trên PostgreSQL thật, gồm snapshot danh sách, ownership, khóa ví, idempotency, rollback và cạnh tranh. Hai phần mở rộng GET đã kiểm tra hạng VIP hiệu lực tại biên hết hạn. Các kết quả đã chạy nằm ở [mục kiểm thử hiện có](#kiểm-thử-hiện-có).

Các nhóm kiểm thử ví và VIP duy trì các bất biến sau:
- Khóa dòng `Wallets` khi nhiều giao dịch ví đồng thời trên cùng user.
- Idempotency của xác nhận thanh toán, bảo đảm mỗi yêu cầu nạp hoặc đơn VIP chỉ áp dụng một lần.
- Bảo toàn bất biến `HeldBalance = SUM(DepositHolds.RemainingAmount)` và từ chối `UPDATE`/`DELETE` trên `WalletTransactions`.
- Kiểm tra quyền lợi VIP theo `MembershipTier = VIP` và `VipExpiredAt > now`.

<a id="wallet-topup-plan"></a>

## Kế hoạch nạp tiền demo đã duyệt ngày 2026-12-06

**Ba API/adapter/tác vụ hết hạn đã triển khai ngày 2026-12-07; chưa thử giao dịch sandbox thật.** V10 sau đó đã có SQL và kiểm thử migration riêng; xem kết quả mới nhất phía trên. Ngày 2026-12-07 chủ dự án chốt [P01–P06 cho adapter/IPN](../decisions/confirmed-decisions.md#wallet-topup-adapter-decision), gồm giới hạn bằng chứng và đối soát thủ công; sau đó yêu cầu triển khai kế hoạch. EXPIRED nhận thất bại/hủy hợp lệ giữ trạng thái và trả 00 theo xác nhận bổ sung. [D01–D12 đã chốt](../decisions/confirmed-decisions.md#wallet-topup-sandbox-decision) · [Hợp đồng](../api/user-wallet-topups.md) · [V10](../design/data-model.md#wallet-topup-v10-design). Luồng dùng VNPAY Sandbox/thẻ test NCB, không dùng tiền thật. Giữ kết quả kiểm thử trước đó như bằng chứng lịch sử.

| Bước | Công việc triển khai theo kế hoạch đã duyệt | Điều kiện hoàn thành |
| --- | --- | --- |
| 1 | P01–P06 đã chốt thiết kế adapter IPN; chuẩn bị cấu hình sandbox qua kênh phù hợp trước thử xuyên suốt | Hiện thực đúng hợp đồng đã chốt; dùng cấu hình giả lập để viết/chạy test tự động, không chờ merchant thật |
| 2 | V10 đã áp dụng vào DB dự án theo xác nhận ngày 2026-12-09 | Chỉ nâng khi WalletTopUps rỗng; giữ dữ liệu nghiệp vụ khác, dừng/rollback khi có yêu cầu cũ; giữ nguyên migration đã áp dụng |
| 3 | Repository JDBC, service, DTO/controller cho POST/GET | Bearer/ownership, kiểm tra lại phiên sau khóa user, UNIQUE user/key, chỉ trả sau commit |
| 4 | Adapter URL/IPN, chain đúng path, transaction ghi có và tác vụ hết hạn | P01–P06: chữ ký/tham chiếu/amount/paidAt đúng; mapping kết quả/RspCode và đối soát; một lần ghi có, rollback toàn bộ; tác vụ 60 giây/100 yêu cầu với SKIP LOCKED |
| 5 | Test tự động rồi giao dịch sandbox khi có môi trường | Báo cáo riêng kết quả tự động và kiểm tra xuyên suốt với cổng |
| 6 | Chuyển ba operation đã triển khai sang OpenAPI runtime, cập nhật docs/changelog | Ngày 2026-12-07 có 29 operation đã triển khai. Từ 2026-12-09 có [31 operation](../api/README.md) sau khi thêm hai API VIP và chuyển sang IPN chung. |

| Nhóm kiểm thử dự kiến | Ca cần kiểm chứng |
| --- | --- |
| Hợp đồng/xác thực | Amount sai kiểu/định dạng/hạn mức; key UUID thiếu/sai/lặp; trường lạ; token/phiên mất hiệu lực; ví thiếu; yêu cầu khác chủ |
| Gửi lại POST | Cùng key/amount, khác amount, hai user cùng key; POST đồng thời; mất response sau commit; gửi lại khi thành công/hết hạn, không đổi URL/hạn |
| Adapter | Canonicalization/form URL-encoding đúng một lần, khoảng trắng/dấu cộng; không chọn thuật toán theo query; chữ ký sai, merchant sai, query lặp/thiếu/encoding hỏng; WT + UUID và nội dung; amount nhân 100 chính xác; không yêu cầu CurrCode trong IPN; Return không tự ghi có |
| Ghi có/cạnh tranh | IPN trùng hoặc đồng thời; mã giao dịch dùng cho hai yêu cầu; mã khác cho yêu cầu thành công; nạp đồng thời HOLD/RELEASE; số dư gần BIGINT; HeldBalance và tổng cọc giữ nguyên |
| Rollback | Lỗi ghi ví, ledger, yêu cầu hoặc COMMIT không cập nhật một phần và không xác nhận thành công |
| Vòng đời | Mapping từng cặp mã P03; chưa hoàn tất/nghi ngờ/đảo giao dịch/mã lạ; tác vụ hết hạn cạnh tranh IPN; paidAt thiếu/sai/tương lai, CreatedAt chính xác giây, biên CreatedAt <= paidAt < ExpiresAt; thành công trong hạn/IPN đến muộn; user BANNED sau lúc bắt đầu |
| Phản hồi/đối soát/cấu hình | Mapping RspCode P04, 00 không đồng nghĩa đã ghi có, 02 chỉ trùng thành công khớp ledger, DB/COMMIT lỗi không xác nhận đã xử lý; log không lộ chữ ký/secret/URL/raw query và không cam kết bền vững; thiếu cấu hình vẫn khởi động, tạo mới 503 trước ghi DB, GET vẫn đọc |
| Hồi quy/migration | V10 trên DB mới/nâng từ V9 có dữ liệu; giữ ledger append-only/FK; chạy toàn bộ suite trên UserDB_test, khóa RSA/SMTP/JWKS giả lập như hiện có |
| Sandbox xuyên suốt | NCB test thành công và lỗi/hủy; HTTPS IPN tới được backend; GET/ledger/số dư khớp, Return trước IPN không báo đã cộng |

Nhóm nạp tiền không cần database: `VnpaySandboxAdapterTests,WalletTopUpServiceTests`. Nhóm tích hợp: `WalletTopUpIntegrationTests`, chỉ bật khi system property chọn `UserDB_test`; đặt `app.wallet.top-up.expiration-enabled=false` để test chủ động gọi tác vụ với Clock kiểm soát. `ApiDocumentationTests` kiểm tra ba operation nạp. Fixture có commit được dọn theo ID, xóa yêu cầu nạp trước ledger; chỉ tạm tắt trigger append-only trong transaction cleanup trên DB kiểm thử như các test cọc hiện có.

Dùng Java 25/Maven Wrapper từ backend/. Test dữ liệu chỉ trên UserDB_test riêng có credentials đã chuẩn bị; không dùng DB dự án hoặc dọn token để vượt V6. Không chạy suite/migration chỉ vì cập nhật docs. Tác vụ hết hạn yêu cầu nạp đã triển khai, tách khỏi [tác vụ dọn phiên và token](#session-cleanup-tests). [Điều kiện môi trường demo](local-development.md#wallet-topup-sandbox-setup)

## Khi sửa tài liệu

Theo [nơi duy trì chính và quy ước bảo trì](documentation.md#noi-duy-tri-chinh), kiểm tra toàn bộ link tương đối/anchor, khối JSON, đường dẫn tham chiếu trong `user-service.yaml`, mapping UC/API và nhãn trạng thái sau mỗi lần chỉnh sửa. Không chạy ứng dụng hay chạm database chỉ để sửa Markdown (chỉ chạy `ApiDocumentationTests` nếu có cập nhật `user-service.yaml`).
