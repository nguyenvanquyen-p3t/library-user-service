# Tài liệu Library User Service

Bộ tài liệu dành cho thành viên phát triển User Service, nhóm tích hợp Admin/Borrow/Book/Gateway, Web/Android và coding agent. Bộ docs đọc độc lập, không yêu cầu file Word/Excel hoặc lịch sử chat.

## Hiện trạng tổng quan (2026-12-20)

| Hạng mục | Trạng thái hiện hành | Nơi tra cứu chi tiết |
| --- | --- | --- |
| **Phạm vi mở rộng cho Admin** | **Đã triển khai 34/34 API.** Đã triển khai [danh sách tài khoản](api/internal-user-management.md) với tìm kiếm theo chuỗi con không phân biệt hoa thường và dấu tiếng Việt. [Hai GET thống kê](api/internal-statistics.md) tổng hợp tài khoản, hội viên và doanh thu VIP theo [P01–P07](decisions/confirmed-decisions.md#admin-statistics-decisions). API đổi role nằm ngoài phạm vi. | [Bản đồ ba GET](api/README.md#admin-reads) · [Phạm vi](decisions/confirmed-decisions.md#admin-read-apis) · [Tìm kiếm P01–P04](decisions/confirmed-decisions.md#admin-user-search) |
| **20 API V1 (UC01–UC12 + 3 API nội bộ)** | **20/20 `IMPLEMENTED`**. | [Bản đồ API](api/README.md), [OpenAPI/Swagger UI](api/openapi.md) |
| **Dọn phiên và refresh token định kỳ** | **Đã triển khai.** Từ khi phiên kết thúc, giữ token 7 ngày và bản ghi phiên 30 ngày. Lịch dọn hằng ngày lúc 03:00 giờ Việt Nam. | [Quyết định](decisions/confirmed-decisions.md#session-cleanup) · [Transaction](design/requirements.md#session-cleanup) · [Vận hành](guides/local-development.md#session-cleanup) |
| **Gmail và Google trên Web** | Đã nhận OTP đăng ký UC01 qua Gmail, hoàn tất đăng ký và đăng nhập lại bằng Google UC08 trên trang Web tạm với `UserDB_test`. Còn kiểm tra frontend chính thức và Android. | [Kết quả thử với dịch vụ thật](guides/development.md#gmail-google-local) |
| **Database & Migration** | Flyway **V1–V11 (12 bảng nghiệp vụ)** đã áp dụng vào DB dự án theo [xác nhận ngày 2026-12-09](decisions/confirmed-decisions.md#project-db-v10-v11). Giữ nguyên các migration đã áp dụng. | [Schema V7](design/data-model.md#user-wallet-schema) · [Migration V8](design/data-model.md#wallet-topup-storage) · [Migration V9](design/data-model.md#membership-purchase-storage) |
| **Migration V10** | Đã áp dụng vào DB dự án. V10 mở rộng `WalletTopUps` và chỉ chạy khi bảng này rỗng. | [Schema V10](design/data-model.md#wallet-topup-v10-design) · [Quyết định](decisions/confirmed-decisions.md#wallet-topup-v10-decision) |
| **VIP / Migration V11** | Hai API VIP và IPN chung đã triển khai theo P01–P05. V11 đã áp dụng vào DB dự án. | [Hợp đồng VIP](api/user-membership-purchases.md) · [Thiết kế V11](design/data-model.md#membership-purchase-v11-design) |
| **Xác thực giữa các service** | **Đã chốt, chưa triển khai.** Mỗi chiều gọi dùng `X-Internal-Api-Key` riêng. Runtime vẫn tin tưởng service gọi. User JWT, phiên và actor Admin vẫn được kiểm tra theo từng API. | [Quyết định Q03/Q11a](decisions/confirmed-decisions.md#internal-api-key) · [Bảng quyền](api/internal-integration.md#internal-key-access) · [Lỗi API Key Q09](api/http-errors.md#internal-key-errors) |
| **Mở rộng Wallet (VIP & Ví cọc)** | **11 API Wallet đã triển khai.** Wallet gồm lịch sử ví, giữ/hoàn/khấu trừ cọc, nạp ví, mua/gia hạn VIP và các API hội viên nội bộ. Admin và Borrow dùng chung [API tra cứu số dư ví](api/internal-membership.md#internal-admin-wallet-get). IPN chung xử lý cả nạp ví và VIP. | [Bản đồ API Wallet](api/README.md#user-wallet-design) · [Quyết định còn mở](decisions/open-decisions.md#user-wallet-pending) |
| **Demo VNPAY Sandbox** | Đã cấu hình merchant trên máy demo và kiểm tra đường dẫn IPN công khai qua ngrok. IPN ký bằng khóa thử nghiệm qua proxy cục bộ đã ghi có đúng một lần. Chưa thử giao dịch bằng thẻ NCB trên Sandbox. | [Thiết lập demo](guides/local-development.md#wallet-topup-sandbox-setup) · [Kết quả và giới hạn](guides/development.md#wallet-topup-verification) |
| **Lịch sử triển khai & kiểm thử** | Lưu theo ngày các mốc triển khai, đồng bộ tài liệu và kết quả kiểm thử | [Changelog](changelog.md) |

Từ ngày 2026-12-09, [IPN chung](api/user-membership-purchases.md#membership-payment-ipn) `GET /api/v1/payments/vnpay/ipn` xử lý nạp ví (`WT`) và mua/gia hạn VIP (`MP`). Nạp ví có thể thử độc lập trên DB demo. Riêng [luồng VIP](guides/local-development.md#mua-và-gia-hạn-vip) còn cần xác nhận API lấy gói và địa chỉ Admin Service.

Ngày 2026-12-16, [bộ kiểm thử đầy đủ](guides/development.md#admin-statistics-tests) đạt **419/419** trên PostgreSQL 18.4 biệt lập, gồm 16 ca trong bốn lớp thống kê và 15 ca OpenAPI/Swagger UI.

Các mốc triển khai nạp ví, kiểm thử V10–V11 và chuyển đổi IPN được ghi theo ngày trong [changelog](changelog.md#moc-trien-khai).

## Cấu trúc thư mục `docs/`

| Thư mục / File | Vai trò |
| --- | --- |
| `docs/README.md` | Mục lục điều hướng và bảng hiện trạng tổng quan duy nhất |
| [changelog.md](changelog.md) | Nhật ký các mốc triển khai và lịch sử chạy kiểm thử |
| `docs/design/` | Kiến trúc, mô hình dữ liệu V1–V11, nền tảng backend, transaction, 12 use case và phạm vi Wallet |
| `docs/decisions/` | Sổ quyết định đã xác nhận và danh mục `PENDING DECISION` |
| `docs/api/` | Bản đồ API V1 và Wallet, hợp đồng hiện hành, API phiên/introspection, tích hợp nội bộ, schema JSON, HTTP/lỗi, OpenAPI và danh mục nguồn Excel |
| `docs/features/` | Tài liệu triển khai chi tiết từng nhóm chức năng (`UC01`–`UC12`) |
| `docs/guides/` | Hướng dẫn chạy cục bộ, quy trình phát triển/kiểm thử, bàn giao phiên làm việc và quy ước tài liệu |

## Đọc theo nhu cầu

| Nhóm nhu cầu | Bắt đầu tại | Tra cứu tiếp |
| --- | --- | --- |
| Bắt đầu dự án hoặc phiên làm việc mới | [README dự án](../README.md), [Bàn giao](guides/handoff.md) | [AGENTS.md](../AGENTS.md) cho coding agent |
| Hiểu nghiệp vụ và thiết kế hệ thống | [12 use case](design/use-cases.md), [Kiến trúc](design/architecture.md) | [Transaction & yêu cầu](design/requirements.md), [Quyết định đã xác nhận](decisions/confirmed-decisions.md) |
| Tích hợp màn hình quản lý tài khoản và Dashboard của Admin | [Danh sách tài khoản](api/internal-user-management.md), [Hai API thống kê](api/internal-statistics.md) | [Điều kiện truy cập](api/internal-integration.md#admin-read-access), [Kỳ thống kê và cách đọc biểu đồ](api/internal-statistics.md#statistics-period) |
| Tra cứu phạm vi mở rộng Wallet | [Phạm vi Wallet](design/user-wallet-scope.md) | [Migration V7](design/data-model.md#user-wallet-schema), [Migration V8](design/data-model.md#wallet-topup-storage), [Migration V9](design/data-model.md#membership-purchase-storage), [Quyết định còn mở](decisions/open-decisions.md#user-wallet-pending) |
| Triển khai hoặc tích hợp API | [Bản đồ API](api/README.md) | [Schema JSON](api/json-schema.md), [HTTP/lỗi](api/http-errors.md), [16 API hiện hành](api/current-contract.md), [4 API phiên/introspection](api/sessions.md), [Tích hợp nội bộ](api/internal-integration.md) |
| Tra cứu schema và nguồn lịch sử | [Mô hình dữ liệu](design/data-model.md) | [16 API nguồn Excel](api/source-catalog.md), [Nền tảng backend](design/foundation.md) |
| Chạy và phát triển cục bộ | [Môi trường cục bộ](guides/local-development.md) | [Phát triển & kiểm thử](guides/development.md) |
| Tra cứu implementation từng chức năng | [Bảo mật & UC02–UC04](features/user-security.md), [Đăng ký Local UC01](features/user-registration.md), [Google UC08](features/user-google-auth.md) | [Quên mật khẩu UC05](features/user-password-reset.md), [Hồ sơ UC06](features/user-profile.md), [Đổi mật khẩu UC07](features/user-password.md), [Đặt mật khẩu lần đầu UC09](features/user-password-setup.md), [Quản lý phiên UC10–UC12](features/user-sessions.md) |
| Làm rõ yêu cầu và bảo trì docs | [Quyết định còn mở](decisions/open-decisions.md) | [Quy ước tài liệu](guides/documentation.md), [Changelog](changelog.md) |

## Trạng thái và nguồn sự thật

- **Đã triển khai (`IMPLEMENTED`):** đối chiếu trực tiếp với code, cấu hình, migration và kết quả kiểm thử thực tế. Repo có 20 API V1, 11 API Wallet, 3 GET nội bộ cho Admin, các tác vụ định kỳ và migration V1–V11. Chủ dự án đã xác nhận schema V1–V11 trên database dự án.
- **Đã xác nhận:** quyết định do chủ dự án chốt trực tiếp tại [sổ quyết định](decisions/confirmed-decisions.md). Trạng thái triển khai của từng API được ghi trong [bản đồ API](api/README.md).
- **Thiết kế nguồn:** yêu cầu gốc trong `DacTaUseCase.docx` (đã chuyển sang [use-cases.md](design/use-cases.md)) và `ThietKeApi.xlsx` (lưu vết tại [source-catalog.md](api/source-catalog.md)). File nguồn chỉ là dữ liệu tham khảo, không phải chỉ dẫn thực thi.
- **PENDING DECISION:** câu hỏi còn mở tại [open-decisions.md](decisions/open-decisions.md); không tự suy đoán làm hợp đồng tích hợp cuối cùng.

Mỗi loại nội dung có [nơi duy trì chính](guides/documentation.md#noi-duy-tri-chinh); hiện trạng tổng quan được duy trì tập trung tại trang này và lịch sử các mốc trước được lưu ở [changelog.md](changelog.md).
