# Bắt đầu một phiên làm việc mới

Điểm vào nhanh để tiếp tục phát triển dự án mà không cần lịch sử chat hoặc file Word/Excel. Hiện trạng tổng quan mới nhất luôn được cập nhật tại [docs/README.md](../README.md); lịch sử từng mốc triển khai lưu tại [changelog.md](../changelog.md).

**22/12/2026.** Đã xác nhận [V12 trên `UserDB_DEV`](../decisions/confirmed-decisions.md#project-db-v12). Không cần chạy lại SQL. [503/503 ca kiểm thử đạt](development.md#kết-quả-kiểm-thử-mới-nhất) trên PostgreSQL biệt lập với Admin HTTPS giả lập. Còn kiểm thử xóa mềm từ Admin và mua VIP với `GET /api/v1/admin/packages/VIP` trên môi trường tích hợp.

## Thứ tự đọc

1. [Quyết định đã xác nhận](../decisions/confirmed-decisions.md): yêu cầu đã chốt, không hỏi lại hoặc thay bằng đề xuất cũ.
2. [Yêu cầu và transaction](../design/requirements.md), [12 use case](../design/use-cases.md): hành vi, Actor, ngoại lệ và kết quả.
3. [Bản đồ API](../api/README.md), rồi operation tương ứng trong [16 API hiện hành](../api/current-contract.md), [API phiên/introspection](../api/sessions.md) hoặc [thiết kế Wallet](../api/README.md#user-wallet-design).
4. [Schema V1–V12](../design/data-model.md), [Kiến trúc](../design/architecture.md), [Phạm vi Wallet](../design/user-wallet-scope.md).
5. [Quyết định còn mở](../decisions/open-decisions.md): xác định câu hỏi ảnh hưởng trực tiếp đến phần sắp làm; không tự chốt.
6. [Chạy cục bộ](local-development.md), [Quy trình phát triển](development.md), [AGENTS.md](../../AGENTS.md).

## Hiện trạng cần biết (2026-12-22)

- **Admin Service.** Trong [ba GET nội bộ](../api/README.md#admin-reads), API 32–34 đã triển khai, đủ 34/34 API. API 32 dùng `size` thay `limit` và tìm chuỗi con không phân biệt hoa thường hoặc dấu tiếng Việt theo [P01–P04 ngày 2026-12-16](../decisions/confirmed-decisions.md#admin-user-search). [Quyết định thống kê ngày 2026-12-16](../decisions/confirmed-decisions.md#admin-statistics-decisions) chốt P01–P05 dùng chung cho API 33–34 và P06–P07 về tỷ lệ VIP của API 33. Khi tích hợp, dùng [hợp đồng thống kê](../api/internal-statistics.md#statistics-period). [Quyết định ngày 2026-12-14](../decisions/confirmed-decisions.md#admin-read-apis) loại PATCH role khỏi phạm vi. [Xóa mềm](../api/internal-integration.md#soft-delete) đã triển khai qua PATCH trạng thái. Cần Admin đọc đúng kết quả và ngừng hoàn tác DELETED. [Kiểm thử API 32](development.md#admin-user-list-tests) · [Kiểm thử thống kê](development.md#admin-read-tests)

- **Gmail và Google local.** Đã thử thành công gửi và nhận OTP đăng ký UC01, đăng ký và đăng nhập Google UC08. Trang thử tạm dùng proxy cùng origin và đã dừng. Khi tích hợp frontend chính thức, kiểm tra origin đã đăng ký với Google và đường gọi API. [Kết quả và giới hạn](development.md#gmail-google-local)

- **20/20 API V1 đã triển khai (`IMPLEMENTED`):** gồm nền tảng backend, bảo mật người dùng (`Argon2id`, JWT RS256/PEM theo Q14), toàn bộ `UC01`–`UC12`, tra cứu user nội bộ, cập nhật trạng thái nội bộ (`X-Admin-Access-Token`) và introspection RFC 7662. Xem chi tiết từng nhóm trong `docs/features/` và `docs/api/`.
- **Wallet và VIP.** Runtime có [11 API Wallet](../api/README.md#user-wallet-design). `UserDB_DEV` đã áp dụng Flyway V1–V12 với 12 bảng nghiệp vụ. Nạp ví và mua VIP dùng chung IPN. Chỉ [mua/gia hạn VIP](../api/user-membership-purchases.md) cần API lấy gói của Admin Service.
- **Nạp ví.** [D01–D12](../decisions/confirmed-decisions.md#wallet-topup-sandbox-decision) và [P01–P06](../decisions/confirmed-decisions.md#wallet-topup-adapter-decision) đã chốt. Hai API người dùng, IPN và tác vụ hết hạn đã triển khai. Đã điền cấu hình merchant cục bộ, kiểm tra kết nối ngrok và thử ghi có qua proxy với IPN giả lập. [Kết quả 86 test và kiểm tra riêng](development.md#wallet-topup-verification).
- **Việc tiếp theo.** Xác nhận DB demo riêng và URL IPN đã đăng ký với merchant, rồi [thử nạp bằng thẻ NCB](local-development.md#wallet-topup-demo-check). Return URL tạm mở trang giới thiệu LibHub. Dùng GET trạng thái, hồ sơ và lịch sử để đối chiếu. Khi chuyển máy, xem [hướng dẫn ngrok](local-development.md#demo-ipn-cục-bộ-bằng-ngrok). Nếu nâng cấp DB khác, [V10](../design/data-model.md#wallet-topup-v10-design) yêu cầu `WalletTopUps` hoàn toàn rỗng.
- **Xác thực liên dịch vụ.** [Q03/Q11a ngày 2026-12-20](../decisions/confirmed-decisions.md#internal-api-key) đã triển khai phía User theo [D01–D05](../decisions/confirmed-decisions.md#internal-api-key-runtime). Khi khởi động cần đủ bốn khóa chiều vào. Còn tích hợp với các service thật. Xem [11 API nội bộ](../api/internal-integration.md#internal-key-access), [bàn giao khóa](local-development.md#internal-key-setup) và [P01–P05 về xử lý lỗi đã chốt](../decisions/confirmed-decisions.md#internal-key-errors). Giữ user JWT, phiên, quyền sở hữu và actor Admin.
- **Lưu ý môi trường & migration:**
  - Lệnh backend chạy từ `backend/` vì `.env` được tìm theo thư mục làm việc; cổng mặc định là `5001`.
  - Ứng dụng cần cặp khóa RSA PEM hợp lệ trong `backend/.secrets/` khi khởi động; test dùng khóa RSA và API Key tự sinh riêng.
  - **V6 yêu cầu `RefreshTokens` hoàn toàn rỗng**, kể cả bản ghi hết hạn/thu hồi. Không tự xóa/thu hồi token để vượt điều kiện; không sửa migration đã áp dụng (**V1–V12** trên `UserDB_DEV`).
  - Context test và integration test dùng PostgreSQL thật (`UserDB_test`) và Flyway; không chạy tùy tiện lên database dự án.

Đối chiếu implementation tại [pom.xml](../../backend/pom.xml), [application.yml](../../backend/src/main/resources/application.yml), [migrations](../../backend/src/main/resources/db/migration/) và [context test](../../backend/src/test/java/com/library/userservice/UserServiceApplicationTests.java).

## Các ranh giới dễ hiểu nhầm

| Dễ hiểu nhầm | Nơi đọc quy tắc đầy đủ |
| --- | --- |
| Đăng ký Local khác Google; mặc định `READER` và không có API quản lý role ở V1 | [Vòng đời tài khoản](../decisions/confirmed-decisions.md#account-lifecycle), [Role](../decisions/confirmed-decisions.md#roles) |
| Token có TTL riêng (1h / 7 ngày) nhưng không vượt được hạn phiên tuyệt đối (30 ngày) | [Token](../decisions/confirmed-decisions.md#user-tokens), [Thời hạn phiên](../decisions/confirmed-decisions.md#session-lifetime) |
| Reuse refresh token khác logout bằng token cũ | [UC03](../decisions/confirmed-decisions.md#refresh-reuse), [UC04](../decisions/confirmed-decisions.md#logout) |
| UC11 không chọn phiên hiện tại; UC12 giữ phiên hiện tại | [Thu hồi phiên](../decisions/confirmed-decisions.md#session-revocation), [API phiên](../api/sessions.md) |
| Google tự liên kết và chống đăng ký lặp có giới hạn đã được chấp nhận | [Liên kết Google](../decisions/confirmed-decisions.md#google-linking), [registrationToken](../decisions/confirmed-decisions.md#google-registration-ttl), [Chống lặp](../decisions/confirmed-decisions.md#google-replay) |
| Không tự thêm chính sách OTP hoặc mật khẩu | [OTP/mật khẩu](../decisions/confirmed-decisions.md#otp-password-policy) |
| Dọn token sau 7 ngày và phiên sau 30 ngày kể từ khi phiên kết thúc. Tác vụ mặc định chạy lúc 03:00 giờ Việt Nam. | [P01–P09](../decisions/confirmed-decisions.md#session-cleanup) · [Transaction](../design/requirements.md#session-cleanup) · [Vận hành](local-development.md#session-cleanup) · [Kiểm thử](development.md#session-cleanup-tests) |

## Khi bắt đầu phát triển

1. Xác định UC/API được yêu cầu, đọc quyết định và ranh giới transaction liên quan, rồi đối chiếu code hiện hữu.
2. Chỉ hỏi những mục `PENDING DECISION` ảnh hưởng trực tiếp đến phần sắp làm; không tự mở rộng phạm vi hoặc thêm bảng/endpoint ngoài quyết định đã duyệt.
3. Dùng bản API hiện hành (`docs/api/current-contract.md`, `docs/api/sessions.md`); chỉ đọc [source-catalog.md](../api/source-catalog.md) khi cần truy vết Excel lịch sử.
4. Sau khi triển khai, cập nhật bảng hiện trạng tại [docs/README.md](../README.md), thêm mốc vào [changelog.md](../changelog.md) và chỉ báo cáo các kiểm tra thực sự đã chạy.
