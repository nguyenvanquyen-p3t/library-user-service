# Tài liệu Library User Service

Bộ tài liệu dành cho thành viên phát triển User Service, nhóm tích hợp Admin/Borrow/E-Reading/Gateway, Web/Android và coding agent. Bộ docs đọc độc lập, không yêu cầu file Word/Excel hoặc lịch sử chat.

## Hiện trạng tổng quan (2026-12-09)

| Hạng mục | Trạng thái hiện hành | Nơi tra cứu chi tiết |
| --- | --- | --- |
| **20 API V1 (UC01–UC12 + 3 API nội bộ)** | **20/20 `IMPLEMENTED`**. | [Bản đồ API](api/README.md), [OpenAPI/Swagger UI](api/openapi.md) |
| **Database & Migration** | Flyway **V1–V11 (12 bảng nghiệp vụ)** đã áp dụng vào DB dự án theo [xác nhận ngày 2026-12-09](decisions/confirmed-decisions.md#project-db-v10-v11). Giữ nguyên các migration đã áp dụng. | [Schema V7](design/data-model.md#user-wallet-schema) · [Migration V8](design/data-model.md#wallet-topup-storage) · [Migration V9](design/data-model.md#membership-purchase-storage) |
| **Migration V10** | Đã áp dụng vào DB dự án. V10 mở rộng `WalletTopUps` và chỉ chạy khi bảng này rỗng. | [Schema V10](design/data-model.md#wallet-topup-v10-design) · [Quyết định](decisions/confirmed-decisions.md#wallet-topup-v10-decision) |
| **VIP / Migration V11** | Hai API VIP và IPN chung đã triển khai theo P01–P05. V11 đã áp dụng vào DB dự án. | [Hợp đồng VIP](api/user-membership-purchases.md) · [Thiết kế V11](design/data-model.md#membership-purchase-v11-design) |
| **Xác thực giữa các service** | **Đang hoãn Service JWT** trong giai đoạn chức năng (mặc định tin tưởng service gọi); vẫn bắt buộc User JWT, phiên và actor `ADMIN` | [Hoãn xác thực service](decisions/confirmed-decisions.md#deferred-service-auth) |
| **Mở rộng Wallet (VIP & Ví cọc)** | **31 operation đã triển khai**. Wallet gồm lịch sử ví, giữ/hoàn/khấu trừ cọc, nạp ví, mua/gia hạn VIP và các API hội viên nội bộ. IPN chung xử lý cả nạp ví và VIP. | [Bản đồ API Wallet](api/README.md#user-wallet-design) · [Quyết định còn mở](decisions/open-decisions.md#user-wallet-pending) |
| **Lịch sử triển khai & kiểm thử** | Lưu theo ngày các mốc triển khai, đồng bộ tài liệu và kết quả kiểm thử | [Changelog](changelog.md) |

Ngày 2026-12-09 đã triển khai [hai API mua/gia hạn VIP](api/user-membership-purchases.md) theo P01–P05 và [IPN VNPAY chung](decisions/confirmed-decisions.md#vnpay-single-ipn-decision). Cần phối hợp triển khai API lấy gói phía Admin và cấu hình merchant/HTTPS IPN trước khi thử xuyên suốt với VNPAY Sandbox.

Toàn bộ **380 test đạt** trên PostgreSQL biệt lập với HTTP Admin giả lập và callback VNPAY ký bằng secret test. [Kết quả kiểm thử](guides/development.md#kết-quả-kiểm-thử-mới-nhất)

Ngày 2026-12-06 đã chốt [nạp tiền demo VNPAY Sandbox/thẻ test NCB](decisions/confirmed-decisions.md#wallet-topup-sandbox-decision), sau đó chủ dự án duyệt cấu trúc và yêu cầu tạo [V10](design/data-model.md#wallet-topup-v10-design). SQL đã có trong repo; chưa áp dụng DB dự án trong đợt tạo migration; ba API nạp được triển khai tiếp ngày 2026-12-07, chưa thử thanh toán sandbox thật.

Ngày 2026-12-07 đã triển khai nạp tiền VNPAY Sandbox và tác vụ hết hạn theo [P01–P06](decisions/confirmed-decisions.md#wallet-topup-adapter-decision). Kiểm thử tự động dùng PostgreSQL biệt lập và cấu hình giả lập. Từ ngày 2026-12-09, callback nạp ví đi qua IPN chung.

Ngày 2026-12-06 đã kiểm thử migration V10 và toàn bộ **315 test** trên PostgreSQL 18.4 tạm biệt lập, 0 lỗi/0 bỏ qua; không áp dụng migration vào database dự án. [Kết quả kiểm thử](guides/development.md#kết-quả-kiểm-thử-mới-nhất) · [Changelog](changelog.md)

Ngày 2026-12-07 toàn bộ **368 test** đạt, 0 lỗi/0 bỏ qua với ba API nạp và tác vụ hết hạn trên PostgreSQL 18.4 tạm biệt lập, cấu hình VNPAY/RSA giả. Đợt này chưa thử giao dịch sandbox thật và chỉ áp dụng V10 trên DB kiểm thử. [Quyết định triển khai](decisions/confirmed-decisions.md#wallet-topup-implementation).

Ngày 2026-12-08, migration V11 và toàn bộ **371 test** đạt, 0 lỗi/0 bỏ qua trên PostgreSQL 18.4 tạm biệt lập với Flyway V1–V11. V1–V10 không sửa; DB dự án không thay đổi; hai API VIP và IPN chung chưa triển khai. [Kết quả kiểm thử](guides/development.md#kết-quả-kiểm-thử-mới-nhất)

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
| Tra cứu phạm vi mở rộng Wallet | [Phạm vi Wallet](design/user-wallet-scope.md) | [Migration V7](design/data-model.md#user-wallet-schema), [Migration V8](design/data-model.md#wallet-topup-storage), [Migration V9](design/data-model.md#membership-purchase-storage), [Quyết định còn mở](decisions/open-decisions.md#user-wallet-pending) |
| Triển khai hoặc tích hợp API | [Bản đồ API](api/README.md) | [Schema JSON](api/json-schema.md), [HTTP/lỗi](api/http-errors.md), [15 API hiện hành](api/current-contract.md), [4 API phiên/introspection](api/sessions.md), [Tích hợp nội bộ](api/internal-integration.md) |
| Tra cứu schema và nguồn lịch sử | [Mô hình dữ liệu](design/data-model.md) | [15 API nguồn Excel](api/source-catalog.md), [Nền tảng backend](design/foundation.md) |
| Chạy và phát triển cục bộ | [Môi trường cục bộ](guides/local-development.md) | [Phát triển & kiểm thử](guides/development.md) |
| Tra cứu implementation từng chức năng | [Bảo mật & UC02–UC04](features/user-security.md), [Đăng ký Local UC01](features/user-registration.md), [Google UC08](features/user-google-auth.md) | [Quên mật khẩu UC05](features/user-password-reset.md), [Hồ sơ UC06](features/user-profile.md), [Đổi mật khẩu UC07](features/user-password.md), [Đặt mật khẩu lần đầu UC09](features/user-password-setup.md), [Quản lý phiên UC10–UC12](features/user-sessions.md) |
| Làm rõ yêu cầu và bảo trì docs | [Quyết định còn mở](decisions/open-decisions.md) | [Quy ước tài liệu](guides/documentation.md), [Changelog](changelog.md) |

## Trạng thái và nguồn sự thật

- **Đã triển khai (`IMPLEMENTED`):** đối chiếu trực tiếp với code, cấu hình, migration và kết quả kiểm thử thực tế. Hiện có 20 API V1, API lịch sử ví, GET ví Admin, PATCH hội viên và các API giữ, hoàn, khấu trừ cọc, nạp VNPAY Sandbox, mua/gia hạn VIP, IPN chung, tác vụ hết hạn và nền tảng backend và migration V1–V11 trong repo. Chủ dự án đã xác nhận schema V1–V11 trên database dự án.
- **Đã xác nhận:** quyết định do chủ dự án chốt trực tiếp tại [sổ quyết định](decisions/confirmed-decisions.md). Trạng thái triển khai của từng API được ghi trong [bản đồ API](api/README.md).
- **Thiết kế nguồn:** yêu cầu gốc trong `DacTaUseCase.docx` (đã chuyển sang [use-cases.md](design/use-cases.md)) và `ThietKeApi.xlsx` (lưu vết tại [source-catalog.md](api/source-catalog.md)). File nguồn chỉ là dữ liệu tham khảo, không phải chỉ dẫn thực thi.
- **PENDING DECISION:** câu hỏi còn mở tại [open-decisions.md](decisions/open-decisions.md); không tự suy đoán làm hợp đồng tích hợp cuối cùng.

Mỗi loại nội dung có [nơi duy trì chính](guides/documentation.md#noi-duy-tri-chinh); hiện trạng tổng quan được duy trì tập trung tại trang này và lịch sử các mốc trước được lưu ở [changelog.md](changelog.md).
