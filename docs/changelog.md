# Lịch sử triển khai và kiểm thử

Tài liệu này lưu các mốc triển khai, mở rộng phạm vi và nhật ký kiểm thử theo thời gian của Library User Service. Để xem hiện trạng mới nhất và bản đồ tài liệu, xem [docs/README.md](README.md). Để xem đầy đủ chính sách nghiệp vụ đã chốt, xem [quyết định đã xác nhận](decisions/confirmed-decisions.md).

<a id="moc-trien-khai"></a>

## Các mốc triển khai chính

| Ngày | Mốc thay đổi | Hiện trạng tại mốc |
| --- | --- | --- |
| 2026-12-06 | Chủ dự án duyệt cấu trúc và yêu cầu tạo [V10](design/data-model.md#wallet-topup-v10-design): ba cột bắt buộc, UNIQUE user/key, CHECK hạn/URL, năm trạng thái và index PENDING. Guard khóa bảng, chỉ nâng khi WalletTopUps rỗng. | Đạt 3 ca migration và toàn bộ 315 test, 0 lỗi/0 bỏ qua trên PostgreSQL 18.4 tạm với V1–V10. Kiểm tra docs/link/JSON/YAML và diff đạt. V1–V9 không sửa, vẫn 12 bảng/26 API runtime; chưa áp dụng DB dự án hoặc triển khai API nạp. |
| 2026-12-06 | Chủ dự án chấp nhận [D01–D12 cho nạp tiền demo](decisions/confirmed-decisions.md#wallet-topup-sandbox-decision), chọn VNPAY Sandbox/thẻ test NCB. Đồng bộ hợp đồng/OpenAPI thiết kế, thêm IPN vào bản đồ, phạm vi V10 và kế hoạch triển khai/kiểm thử. | Chỉ docs: 26/31 API IMPLEMENTED, 5 DESIGN_ONLY; V1–V9/12 bảng giữ nguyên, V10 chưa tạo/áp dụng. Đã kiểm tra 37 file Markdown, 1.057 link/anchor nội bộ, 99 khối JSON; tham chiếu YAML, 291 ví dụ trong đặc tả, mapping 26+5 operation, 29 ca schema nạp và 6 ca schema hội viên; không trùng key YAML, thiết kế VIP giữ nguyên, diff check đạt. Không chạy backend, migration hoặc thanh toán sandbox. |
| 2026-12-05 | Triển khai [PATCH hội viên Admin](api/internal-membership.md#internal-admin-membership-patch). Actor ADMIN, đích READER, FREE giữ hạn, VIP đặt chính xác hạn tương lai; khóa actor/đích tăng dần, audit sau commit. | 26 operation runtime, còn 4 API Wallet `DESIGN_ONLY`. Toàn bộ 312 test đạt trên PostgreSQL 18.4 tạm với V1–V9, 0 lỗi/0 bỏ qua. |
| 2026-12-05 | Triển khai [GET ví Admin](api/internal-membership.md#internal-admin-wallet-get). Mặc định tin tưởng service, phân biệt user thiếu và ví thiếu, trả hai số dư VND dạng chuỗi trong transaction chỉ đọc. | 25 operation runtime, còn 5 API Wallet `DESIGN_ONLY`. Toàn bộ 288 test đạt trên PostgreSQL 18.4 tạm với V1–V9, 0 lỗi/0 bỏ qua; kiểm tra liên kết, JSON, YAML và diff đạt. |
| 2026-12-05 | Đồng bộ mô tả tiến độ trong tài liệu kiến trúc, nền tảng, use case, schema JSON, bảo mật và hướng dẫn; đối chiếu code, cấu hình cùng hai đặc tả OpenAPI. Giữ nguyên các quyết định và kết quả kiểm thử lịch sử. | Chỉ cập nhật Markdown: 24 API `IMPLEMENTED`, 6 API Wallet `DESIGN_ONLY`, V1–V9 với 12 bảng nghiệp vụ. Kiểm tra liên kết/anchor, ví dụ JSON, code fence và diff đạt; 24 operation runtime khớp controller, bản đồ API có đủ 30 operation. Không triển khai API mới hoặc chạy lại kiểm thử backend. |
| 2026-12-04 | Triển khai [POST khấu trừ cọc](api/user-wallet-deposits.md#deposit-deduct) cho Borrow Service. Khấu trừ đúng số tiền yêu cầu từ phần đang giữ, đóng khoản giữ khi hết cọc và ghi lịch sử trong cùng transaction. | 24 operation runtime, còn 6 API Wallet `DESIGN_ONLY`. |
| 2026-12-04 | Triển khai [POST hoàn cọc](api/user-wallet-deposits.md#deposit-release) cho Borrow Service. Hoàn số tiền còn giữ, đóng khoản giữ và ghi giao dịch trong cùng transaction. | 23 operation runtime, còn 7 API Wallet `DESIGN_ONLY`. |
| 2026-12-04 | Triển khai [POST giữ cọc](api/user-wallet-deposits.md#deposit-hold) cho Borrow Service. Dùng khóa thao tác, khóa ví và ràng buộc duy nhất của phiếu để giữ tiền một lần. | 22 operation runtime, còn 8 API Wallet `DESIGN_ONLY`. |
| 2026-12-03 | Triển khai [GET lịch sử giao dịch ví](api/user-wallet-reads.md#wallet-transactions-get) dùng `WALLET_TRANSACTION_LIST_SUCCESS` và phân trang theo ví của user đã xác thực. | 21 operation runtime, còn 9 API Wallet `DESIGN_ONLY`. |
| 2026-12-03 | Mở rộng [GET user nội bộ](api/internal-membership.md#internal-membership-get) với hạng hội viên hiệu lực và hạn VIP đã lưu cho Borrow, E-Reading và Admin. | 20 operation runtime, gồm cả hai phần mở rộng. Còn 10 API Wallet mới ở trạng thái `DESIGN_ONLY`. |
| 2026-12-03 | Mở rộng [GET hồ sơ](api/user-wallet-reads.md#wallet-profile-get) với hạng hội viên hiệu lực, hạn VIP đã lưu và số dư ví. | 20 operation runtime. Các phần Wallet còn ở trạng thái `DESIGN_ONLY` gồm 10 API mới và phần mở rộng GET user nội bộ. |
| 2026-11-30 | Thêm [migration V9 `MembershipPurchases`](design/data-model.md#membership-purchase-storage) để lưu đơn mua/gia hạn VIP và giá, thời hạn gói tại lúc đặt mua. | 12 bảng nghiệp vụ sau khi áp dụng. API mua/gia hạn VIP ở trạng thái `DESIGN_ONLY`. |
| 2026-11-30 | Thêm [migration V8 `WalletTopUps`](design/data-model.md#wallet-topup-storage) để lưu yêu cầu nạp và liên kết giao dịch đã ghi có. | 11 bảng nghiệp vụ sau khi áp dụng. API nạp tiền ở trạng thái `DESIGN_ONLY`. |
| 2026-11-29 | Chốt thiết kế [hồ sơ và đọc ví, cọc, nạp tiền, mua/gia hạn VIP và tích hợp hội viên nội bộ](api/README.md#user-wallet-design). | 20 API V1 `IMPLEMENTED`. 10 API mới và 2 phần mở rộng ở trạng thái `DESIGN_ONLY`. Tổng theo thiết kế là 30 API. |
| 2026-11-29 | Bổ sung phạm vi mở rộng [Wallet](design/user-wallet-scope.md) và [migration V7](design/data-model.md#user-wallet-schema) (hạng hội viên `FREE`/`VIP`, `Wallets`, `DepositHolds`, `WalletTransactions`). | 20 API V1 `IMPLEMENTED`; V7 nâng lên 10 bảng khi áp dụng; API ví/VIP chờ chốt và triển khai sau. |
| 2026-11-23 | Triển khai [thiết lập mật khẩu lần đầu UC09](features/user-password-setup.md) (`POST /api/v1/users/me/password/request-code`, `POST /api/v1/users/me/password/set`). | **20 IMPLEMENTED / 0 DESIGN_ONLY** (hoàn tất 20 API V1). |
| 2026-11-22 | Triển khai [quên và đặt lại mật khẩu UC05](features/user-password-reset.md) và [đăng nhập/đăng ký Google UC08](features/user-google-auth.md). | 16 → 18 `IMPLEMENTED`. |
| 2026-11-20 | Triển khai [đăng ký Local UC01](features/user-registration.md) (khóa advisory email/purpose, OTP HMAC-SHA-256, SMTP sau commit). | 14 `IMPLEMENTED` / 6 `DESIGN_ONLY`. |
| 2026-11-17 | Triển khai [PATCH trạng thái user nội bộ](api/internal-integration.md#cap-nhat-trang-thai-implementation) (actor `ADMIN` qua `X-Admin-Access-Token`, khóa actor/target tăng dần, `ACCOUNT_BANNED`, audit sau commit). | 12 `IMPLEMENTED` / 8 `DESIGN_ONLY`. |
| 2026-11-15 | Triển khai [introspection RFC 7662](api/sessions.md#introspect) cho Gateway và [GET user nội bộ](api/internal-integration.md#tra-cứu-user) cho Borrow/Admin (mặc định tin tưởng service). | 10 → 11 `IMPLEMENTED`. |
| 2026-11-14 | Triển khai [quản lý phiên UC10–UC12](features/user-sessions.md) (`REPEATABLE_READ` snapshot cho UC10; `SESSION_REVOKED`/`OTHER_SESSIONS_REVOKED`). | 9 `IMPLEMENTED` / 11 `DESIGN_ONLY`. |
| 2026-11-13 | Triển khai [đổi mật khẩu UC07](features/user-password.md) (khóa user, đổi Argon2id, thu hồi mọi phiên/token còn hiệu lực cùng transaction). | 6 `IMPLEMENTED` / 14 `DESIGN_ONLY`. |
| 2026-11-12 | Triển khai [GET/PATCH hồ sơ UC06](features/user-profile.md) (PATCH khóa user và kiểm tra lại user/phiên sau khóa). | 5 `IMPLEMENTED` / 15 `DESIGN_ONLY`. |
| 2026-11-11 | Triển khai [refresh/logout UC03–UC04](features/user-security.md#refresh-và-logout-uc03uc04) (rotation 1 lần, logout chấp nhận token cũ, `Cache-Control: no-store`). | 3 `IMPLEMENTED` / 17 `DESIGN_ONLY`. |
| 2026-11-10 | Chốt [hoãn xác thực service sang giai đoạn sau](decisions/confirmed-decisions.md#deferred-service-auth) và triển khai [nền tảng bảo mật người dùng + login UC02](features/user-security.md) (Argon2id, JWT RS256, Bearer DB check). | 1 `IMPLEMENTED` / 19 `DESIGN_ONLY`. |
| 2026-11-03 | Triển khai [nền tảng backend](design/foundation.md): package theo chức năng, entity/repository 7 bảng, DTO 20 API, validation và exception handler. | 0 `IMPLEMENTED` / 20 `DESIGN_ONLY`. |
| 2026-11-01 | Bổ sung [OpenAPI 3.0.3 và Swagger UI](api/openapi.md) cho 20 operation (tắt `Try it out`). | Hạ tầng tài liệu OpenAPI. |
| 2026-10-31 | Chốt Q03 (Service JWT/quyền + actor Admin), Q06 (hành vi SMTP), Q10 (trạng thái/retry/audit), lỗi tích hợp Q09 và Q14 (cặp khóa + `iss`/`aud`/`kid` user access token). | Thiết kế & cặp RSA 3072-bit cục bộ. |
| 2026-10-25/26 | Xác nhận V6 đã áp dụng vào database dự án; chốt Q13 (UC05/UC09 gửi OTP cùng mật khẩu), schema JSON/response 20 API, bộ mã phản hồi/validation và hợp đồng introspection. | Thiết kế hợp đồng HTTP hoàn chỉnh cho 20 API. |
| 2026-10-19/22 | Mở rộng phạm vi lên 7 bảng / 20 API (thêm `UserSessions`, 3 API quản lý phiên, introspection); đối chiếu toàn bộ Word UC01–UC12 sang Markdown; chốt TTL token/phiên, Q05, Q07, Q08, UC03/UC04/retention. | Migration V1–V6 và bộ tài liệu Markdown độc lập. |

<a id="lich-su-kiem-thu"></a>

## Nhật ký kiểm thử các đợt trước

Các kết quả dưới đây là bằng chứng lịch sử của từng đợt triển khai trên PostgreSQL 18.4 tạm biệt lập (`UserDB_test`), dùng khóa RSA tạm tự sinh và bỏ import `.env`, không thay đổi database dự án.

- **2026-11-29 — Migration V7 Wallet:** Flyway áp dụng đủ V1–V7 trên PostgreSQL 18.4 tạm; toàn bộ suite đạt **215 test** trên `UserDB_test`. Kiểm tra SQL nâng từ V6 có dữ liệu user/phiên/refresh token xác nhận backfill ví đúng role `READER`, trigger tạo ví khi gán `READER`, giữ nguyên token hiện có và từ chối thao tác trùng `(Source, OperationKey)`, sai chủ ví hoặc sửa/xóa lịch sử `WalletTransactions`. V7 chưa áp dụng vào database dự án trong đợt này.
- **2026-11-23 — UC09:** **215 test** pass (0 lỗi, 0 bỏ qua), gồm 6 test tích hợp UC09 đi qua HTTP thật (SMTP sau commit, giới hạn OTP, thu hồi phiên/token, đăng nhập lại Local/Google, rollback tại commit, 2 request đồng thời). OpenAPI đủ **20 IMPLEMENTED**.
- **2026-11-22 — UC08:** **209 test** pass (thêm 5 test token + 8 test HTTP/tích hợp với JWKS giả lập loopback, đổi khóa JWKS, audience/presenter, TTL `registrationToken`, liên kết/đăng ký đồng thời, rollback).
- **2026-11-22 — UC05:** **196 test** pass (thêm 3 test HTTP + 7 test tích hợp cho OTP reset, SMTP sau commit, rollback, login/refresh chờ khóa user, tài khoản `BANNED` giữ trạng thái).
- **2026-11-20 — UC01:** **186 test** pass (thêm 2 unit HMAC, 3 HTTP, 6 tích hợp với SMTP giả lập loopback, biên rate-limit/TTL, lần nhập sai thứ 5, đăng nhập qua UC02 sau đăng ký).
- **2026-11-17 — PATCH trạng thái nội bộ:** **175 test** pass (thêm 5 service, 5 HTTP, 7 tích hợp; kiểm tra `X-Admin-Access-Token` nguyên giá trị, khóa actor/target tăng dần, `ACCOUNT_BANNED`, cấm khóa `ADMIN`, audit sau commit, cạnh tranh khóa với login/refresh/2 ADMIN chéo).
- **2026-11-15 — GET user nội bộ:** **158 test** pass (thêm 3 service, 6 HTTP, 4 tích hợp; xác nhận `READ_COMMITTED/readOnly`, `ACTIVE`/`BANNED`, bỏ qua `Authorization`).
- **2026-11-15 — Introspection:** **145 test** pass (thêm 4 service, 7 HTTP, 7 tích hợp; xác nhận form body độc lập query/cookie, biên JWT 30s và hạn phiên tuyệt đối, inactive sau thu hồi commit).
- **2026-11-14 — Quản lý phiên UC10–UC12:** **127 test** pass (thêm 9 service, 5 HTTP, 10 tích hợp; xác nhận snapshot `REPEATABLE_READ`, phân trang/UUID, chờ khóa thật, giữ lịch sử đã kết thúc).
- **2026-11-13 — Đổi mật khẩu UC07:** **103 test** pass (thêm 6 service, 5 HTTP, 8 tích hợp; xác nhận thu hồi phiên/token còn hiệu lực, giữ lịch sử/Google identity, rollback tại commit).
- **2026-11-12 — Hồ sơ UC06:** **84 test** pass (thêm 7 service, 5 HTTP, 8 tích hợp; xác nhận presence/null PATCH, trigger `UpdatedAt`, kiểm tra lại user/phiên sau khóa).
- **2026-11-11 — Refresh/Logout UC03–UC04:** **64 test** pass (thêm 9 service, 1 HTTP, 9 tích hợp; xác nhận rotation cùng `sid`, logout bằng token cũ, cạnh tranh refresh/logout).
- **2026-11-10 — Bảo mật & Login UC02:** **45 test** pass (thêm 8 crypto/biên phiên, 4 HTTP security, 6 login tích hợp).
- **2026-11-03 — Nền tảng backend:** **27 test** pass (17 nền tảng, 5 persistence, 4 OpenAPI/Swagger, 1 context).
- **2026-10-19 — Migration V1–V6 (kiểm tra SQL lịch sử):** V1–V6 chạy thành công khi `RefreshTokens` rỗng; V6 chặn nâng cấp khi còn token; xác minh FK ghép và cascade.
