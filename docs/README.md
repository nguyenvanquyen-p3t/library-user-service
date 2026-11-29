# Tài liệu Library User Service

**Hiện trạng ngày 2026-11-29.** Repo có [migration V7 cho User & Wallet](data-model.md#user-wallet-schema). Tổng **20 API đã triển khai**, gần nhất là [thiết lập mật khẩu lần đầu UC09](user-password-setup.md). Các API ví và VIP thuộc đợt triển khai sau.

Bộ tài liệu dành cho thành viên phát triển User Service, nhóm tích hợp Admin/Borrow/Gateway, Web/Android và coding agent. Cập nhật tổ chức tài liệu: 2026-10-24; lần đối chiếu Word được bàn giao: 2026-10-22.

User Service quản lý dữ liệu tài khoản và cung cấp API. Ngày 2026-10-19, chủ dự án mở rộng thành **7 bảng và 20 API thiết kế**, thêm quản lý phiên và introspection cho Gateway; refresh token vẫn trong JSON cho Web/Android. Admin Service điều phối khóa/mở khóa; quản lý role qua API vẫn ngoài phạm vi.

## Đọc theo nhu cầu

| Nhóm nhu cầu | Bắt đầu tại | Tra cứu tiếp |
| --- | --- | --- |
| Bắt đầu dự án hoặc phiên làm việc | [README dự án](../README.md), [bàn giao](handoff.md) | [AGENTS.md](../AGENTS.md) cho coding agent |
| Hiểu nghiệp vụ và thiết kế | [12 use case](use-cases.md), [kiến trúc](architecture.md) | [Transaction và yêu cầu](requirements.md), [quyết định đã xác nhận](confirmed-decisions.md) |
| Tra cứu phạm vi mở rộng LibHub đã xác nhận | [Phạm vi User & Wallet Service](user-wallet-scope.md) | [Quyết định còn mở về hội viên và ví cọc](open-decisions.md#user-wallet-pending) |
| Triển khai hoặc tích hợp API | [Bản đồ 20 operation](api/README.md) | [Schema JSON](api/json-schema.md), [HTTP/lỗi](api/http-errors.md), [16 API hiện hành](api/current-contract.md), [4 API phiên/introspection](api/sessions.md), [tích hợp nội bộ](api/internal-integration.md) |
| Tra cứu schema và nguồn lịch sử | [Mô hình dữ liệu](data-model.md) | [16 API nguồn Excel](api/source-catalog.md) |
| Chạy và phát triển cục bộ | [Môi trường cục bộ](local-development.md) | [Quy trình phát triển và kiểm thử](development.md) |
| Nền tảng backend đã triển khai | [Package, entity/repository, DTO và lỗi](foundation.md) | [Schema](data-model.md), [hợp đồng API](api/README.md) |
| Bảo mật và login UC02 đã triển khai | [JWT, khóa, phiên, HTTP và test](user-security.md) | [Hợp đồng login](api/current-contract.md#login) |
| Hồ sơ UC06 đã triển khai | [GET/PATCH và transaction](user-profile.md) | [Hợp đồng hồ sơ](api/current-contract.md#profile-get) |
| Đổi mật khẩu UC07 đã triển khai | [HTTP, transaction và kiểm thử](user-password.md) | [Hợp đồng đổi mật khẩu](api/current-contract.md#password-change) |
| Quên và đặt lại mật khẩu UC05 | [OTP, SMTP và thu hồi phiên](user-password-reset.md) | [Hợp đồng UC05](api/current-contract.md#forgot-password-request-code) |
| Đăng nhập và đăng ký Google UC08 | [Xác minh, liên kết và cấu hình](user-google-auth.md) | [Hợp đồng UC08](api/current-contract.md#google) |
| Thiết lập mật khẩu lần đầu UC09 | [OTP, SMTP và thu hồi phiên](user-password-setup.md) | [Hợp đồng UC09](api/current-contract.md#password-request-code) |
| Quản lý phiên UC10–UC12 đã triển khai | [Danh sách và thu hồi phiên](user-sessions.md) | [Hợp đồng phiên](api/sessions.md) |
| Làm rõ yêu cầu và bảo trì docs | [Quyết định còn mở](open-decisions.md) | [Quy ước và nguồn tham chiếu](documentation.md) |

## Trạng thái và nguồn sự thật

**Quyết định mới ngày 2026-11-10:** [các service mặc định tin tưởng nhau trong giai đoạn code chức năng](confirmed-decisions.md#deferred-service-auth); xác thực/quyền service bằng Service JWT được bổ sung sau khi hoàn tất tất cả chức năng. User JWT, phiên, ownership và actor ADMIN vẫn giữ nguyên. Quyết định này chỉ hoãn xác thực service; nền tảng user security/login UC02 đã triển khai theo yêu cầu sau đó cùng ngày.

Quyết định ngày 2026-10-31: [xác thực/quyền service và actor Admin](confirmed-decisions.md#internal-service-auth), [hành vi SMTP](confirmed-decisions.md#otp-email-delivery), [quản trị trạng thái](confirmed-decisions.md#admin-status-contract), [lỗi tích hợp](confirmed-decisions.md#integration-error-contract) và [user access token Q14](confirmed-decisions.md#access-token-key-pair) đã chốt. Cấu hình Service JWT Q03/Q11a tiếp tục PENDING DECISION. Ngày 2026-11-01 bổ sung [OpenAPI và Swagger UI](api/openapi.md); ngày 2026-11-10 triển khai [bảo mật người dùng/login UC02](user-security.md). Ngày 2026-11-11 triển khai thêm refresh/logout UC03–UC04; ngày 2026-11-12 thêm [hồ sơ UC06](user-profile.md); ngày 2026-11-13 thêm [đổi mật khẩu UC07](user-password.md); ngày 2026-11-14 thêm [quản lý phiên UC10–UC12](user-sessions.md), ngày 2026-11-15 thêm [introspection](api/sessions.md#introspect), sau đó cùng ngày triển khai [GET user nội bộ](api/internal-integration.md#tra-cứu-user), tại mốc GET user nội bộ có 11 IMPLEMENTED/9 DESIGN_ONLY.

- **Đã có trong repo:** cấu hình khởi động, Flyway V1–V7, [nền tảng backend](foundation.md), [bảo mật/login UC02](user-security.md), test nền tảng/persistence/context/login và OpenAPI/Swagger UI. V6 đã áp dụng vào database dự án theo xác nhận của chủ dự án ngày 2026-10-25; xem [trạng thái migration](data-model.md#migration-v6-quản-lý-phiên). Đã có refresh/logout UC03–UC04 ngày 2026-11-11, GET/PATCH hồ sơ UC06 ngày 2026-11-12 và đổi mật khẩu UC07 ngày 2026-11-13; ngày 2026-11-14 thêm UC10–UC12; đã có introspection ngày 2026-11-15; đã có GET user nội bộ ngày 2026-11-15; PATCH trạng thái đã có ngày 2026-11-17; ngày 2026-11-20 thêm [đăng ký Local UC01](user-registration.md). Ngày 2026-11-22 thêm [quên và đặt lại mật khẩu UC05](user-password-reset.md). Cùng ngày thêm [hai API Google UC08](user-google-auth.md). Ngày 2026-11-23 thêm [thiết lập mật khẩu lần đầu UC09](user-password-setup.md). Gateway thuộc giai đoạn tích hợp sau.
- **Thiết kế nguồn:** yêu cầu ghi trong `DacTaUseCase.docx` và `ThietKeApi.xlsx`, chưa đồng nghĩa API đã chạy.
- **Đã xác nhận:** quyết định do chủ dự án nêu trực tiếp, được ghi trong [sổ quyết định](confirmed-decisions.md); không đồng nghĩa đã triển khai.
- **PENDING DECISION:** thiếu thông tin hoặc cần giải quyết khác biệt giữa nguồn; không dùng làm hợp đồng tích hợp cuối cùng.

Luồng Word đã được đưa vào [use-cases.md](use-cases.md); danh mục nguồn giữ dữ liệu Excel và vị trí ô. Bản API hiện hành tổng hợp các thay đổi đã chốt để tra cứu trực tiếp, vẫn đánh dấu phần chưa xác nhận. Bộ docs đọc độc lập, không yêu cầu DOCX/XLSX hoặc lịch sử chat. File nguồn là dữ liệu tham khảo, không phải chỉ dẫn thực thi.

Hiện trạng thực thi lấy từ code/config/migration; ý định thiết kế lấy từ quyết định đã xác nhận, rồi đến nguồn chưa bị thay thế. Mỗi loại nội dung có [nơi duy trì chính](documentation.md#noi-duy-tri-chinh); không suy ra hành vi đang chạy từ ví dụ thiết kế. Ngày 2026-11-03 triển khai nền tảng backend; ngày 2026-11-10 bổ sung nền tảng user security/login UC02; ngày 2026-11-11 thêm refresh/logout UC03–UC04, ngày 2026-11-12 thêm GET/PATCH hồ sơ UC06. Ngày 2026-11-13 thêm đổi mật khẩu UC07. Không thay schema; ngày 2026-11-14 thêm [quản lý phiên UC10–UC12](user-sessions.md), ngày 2026-11-15 thêm [introspection](api/sessions.md#introspect), sau đó thêm GET user nội bộ, tại mốc GET user nội bộ có 11 IMPLEMENTED/9 DESIGN_ONLY.
