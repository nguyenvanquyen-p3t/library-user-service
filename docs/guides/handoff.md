# Bắt đầu một phiên làm việc mới

Điểm vào nhanh để tiếp tục phát triển dự án mà không cần lịch sử chat hoặc file Word/Excel. Hiện trạng tổng quan mới nhất luôn được cập nhật tại [docs/README.md](../README.md); lịch sử từng mốc triển khai lưu tại [changelog.md](../changelog.md).

## Thứ tự đọc

1. [Quyết định đã xác nhận](../decisions/confirmed-decisions.md): yêu cầu đã chốt, không hỏi lại hoặc thay bằng đề xuất cũ.
2. [Yêu cầu và transaction](../design/requirements.md), [12 use case](../design/use-cases.md): hành vi, Actor, ngoại lệ và kết quả.
3. [Bản đồ API](../api/README.md), rồi operation tương ứng trong [15 API hiện hành](../api/current-contract.md), [API phiên/introspection](../api/sessions.md) hoặc [thiết kế Wallet](../api/README.md#user-wallet-design).
4. [Schema V1–V9](../design/data-model.md), [Kiến trúc](../design/architecture.md), [Phạm vi Wallet](../design/user-wallet-scope.md).
5. [Quyết định còn mở](../decisions/open-decisions.md): xác định câu hỏi ảnh hưởng trực tiếp đến phần sắp làm; không tự chốt.
6. [Chạy cục bộ](local-development.md), [Quy trình phát triển](development.md), [AGENTS.md](../../AGENTS.md).

## Hiện trạng cần biết (2026-12-08)

- **20/20 API V1 đã triển khai (`IMPLEMENTED`):** gồm nền tảng backend, bảo mật người dùng (`Argon2id`, JWT RS256/PEM theo Q14), toàn bộ `UC01`–`UC12`, tra cứu user nội bộ, cập nhật trạng thái nội bộ (`X-Admin-Access-Token`) và introspection RFC 7662. Xem chi tiết từng nhóm trong `docs/features/` và `docs/api/`.
- **Mở rộng Wallet.** Flyway V7–V9 đã áp dụng vào DB dự án ngày 2026-11-30 (**12 bảng nghiệp vụ**). GET hồ sơ và GET user nội bộ đã trả hạng hội viên, hạn VIP. GET hồ sơ còn trả số dư ví. GET lịch sử ví, GET ví Admin, PATCH hội viên và các API giữ, hoàn, khấu trừ cọc đã triển khai, ba API nạp và tác vụ hết hạn đã triển khai; runtime hiện có 29 operation; thiết kế đích 31 API, còn hai API VIP mới và chuyển đổi IPN chung thay endpoint nạp ví chưa triển khai. Không giữ alias cũ theo [điều chỉnh tiếp](../decisions/confirmed-decisions.md#vnpay-single-ipn-decision). [P01–P05 VIP](../decisions/confirmed-decisions.md#membership-purchase-contract-decision) đã chốt ngày 2026-12-08; V11 đã có SQL/kiểm thử migration, chưa áp dụng DB dự án; chưa code nghiệp vụ VIP. [Schema V7–V9](../design/data-model.md#user-wallet-schema) · [Bản đồ API Wallet](../api/README.md#user-wallet-design) · [Quyết định còn mở](../decisions/open-decisions.md#user-wallet-pending)
- **Nạp tiền demo đã chốt ngày 2026-12-06:** [D01–D12](../decisions/confirmed-decisions.md#wallet-topup-sandbox-decision) chọn VNPAY Sandbox/thẻ test NCB; ba API nạp đã triển khai ngày 2026-12-07, chưa thử giao dịch sandbox thật. [V10](../design/data-model.md#wallet-topup-v10-design) đã có SQL, chưa áp dụng DB dự án; guard yêu cầu WalletTopUps rỗng hoàn toàn, không xóa yêu cầu để vượt guard. Đọc [hợp đồng](../api/user-wallet-topups.md), [kế hoạch](development.md#wallet-topup-plan) và [phần còn lại](../decisions/open-decisions.md#wallet-topup-pending) trước khi code. Việc chấp nhận thiết kế/cập nhật docs không phải bằng chứng đã chạy sandbox hoặc áp dụng V10.
- **Adapter/IPN đã chốt ngày 2026-12-07:** [P01–P06](../decisions/confirmed-decisions.md#wallet-topup-adapter-decision) giải quyết cách ký/tham chiếu, bằng chứng `vnp_PayDate`, mapping kết quả/`RspCode`, đối soát thủ công và giới hạn log, tên cấu hình cùng tác vụ hết hạn. Không mở lại các lựa chọn này. Code, ba API và tác vụ hết hạn đã triển khai theo yêu cầu tiếp theo; merchant/HTTPS IPN/Return URL/proxy tin cậy nếu có/DB demo cần trước thử xuyên suốt, không chặn kiểm thử tự động.
- **Hoãn xác thực service (quyết định 2026-11-10):** các service mặc định tin tưởng nhau trong giai đoạn code chức năng; chưa yêu cầu Service JWT ở 3 API nội bộ/introspection. Service JWT (`Q03`/`Q11a`) bổ sung sau khi hoàn tất chức năng. User JWT, phiên, ownership và actor `ADMIN` vẫn bắt buộc.
- **Lưu ý môi trường & migration:**
  - Lệnh backend chạy từ `backend/` vì `.env` được tìm theo thư mục làm việc; cổng mặc định là `5001`.
  - Ứng dụng cần cặp khóa RSA PEM hợp lệ trong `backend/.secrets/` khi khởi động; test dùng khóa RSA tạm tự sinh.
  - **V6 yêu cầu `RefreshTokens` hoàn toàn rỗng**, kể cả bản ghi hết hạn/thu hồi. Không tự xóa/thu hồi token để vượt điều kiện; không sửa migration đã áp dụng (**V1–V9** đã áp dụng vào database dự án theo xác nhận ngày 2026-11-30).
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
| Không tự thêm chính sách OTP, mật khẩu hoặc thời gian dọn dữ liệu | [OTP/mật khẩu](../decisions/confirmed-decisions.md#otp-password-policy), [Retention](../decisions/confirmed-decisions.md#refresh-retention) |

## Khi bắt đầu phát triển

1. Xác định UC/API được yêu cầu, đọc quyết định và ranh giới transaction liên quan, rồi đối chiếu code hiện hữu.
2. Chỉ hỏi những mục `PENDING DECISION` ảnh hưởng trực tiếp đến phần sắp làm; không tự mở rộng phạm vi hoặc thêm bảng/endpoint ngoài quyết định đã duyệt.
3. Dùng bản API hiện hành (`docs/api/current-contract.md`, `docs/api/sessions.md`); chỉ đọc [source-catalog.md](../api/source-catalog.md) khi cần truy vết Excel lịch sử.
4. Sau khi triển khai, cập nhật bảng hiện trạng tại [docs/README.md](../README.md), thêm mốc vào [changelog.md](../changelog.md) và chỉ báo cáo các kiểm tra thực sự đã chạy.
