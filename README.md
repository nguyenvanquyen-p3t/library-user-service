# Library User Service

Microservice tài khoản và danh tính của hệ thống quản lý thư viện, phục vụ Web và ứng dụng Android. Service quản lý đăng ký, đăng nhập Local/Google, hồ sơ, mật khẩu, phiên đăng nhập và cung cấp API tích hợp cho các service khác; đồng thời đang mở rộng thêm phần **Wallet** (hạng hội viên VIP và ví tiền cọc).

**Cập nhật 22/12/2026.** [Flyway V12](docs/decisions/confirmed-decisions.md#project-db-v12) đã áp dụng trên `UserDB_DEV`. User Service hỗ trợ [xóa mềm](docs/api/internal-integration.md#soft-delete) và lấy [gói VIP](docs/api/user-membership-purchases.md) qua `GET /api/v1/admin/packages/VIP`. [503/503 ca kiểm thử đạt](docs/guides/development.md#kết-quả-kiểm-thử-mới-nhất) trên PostgreSQL biệt lập với Admin HTTPS giả lập.

Admin Service điều phối khóa, mở khóa và xóa mềm qua API nội bộ của User Service. API Gateway kiểm tra access token và phiên qua introspection. Quản lý role qua API nằm ngoài phạm vi V1.

Tiếp tục dự án hoặc bắt đầu phiên làm việc mới: đọc [mục lục docs](docs/README.md) và [bàn giao phát triển](docs/guides/handoff.md). Toàn bộ nghiệp vụ đã có trong Markdown; không cần file Word hoặc lịch sử chat.

## Trạng thái dự án (2026-12-22)

Đã nhận OTP đăng ký qua Gmail và đăng nhập Google thành công trên trang Web thử nghiệm cục bộ. Còn kiểm tra trên frontend chính thức và Android. [Kết quả kiểm thử](docs/guides/development.md#gmail-google-local)

- **20/20 API V1 đã triển khai (`IMPLEMENTED`):** đăng ký Local (`UC01`), đăng nhập/refresh/logout (`UC02`–`UC04`), quên/đặt lại mật khẩu (`UC05`), hồ sơ (`UC06`), đổi mật khẩu (`UC07`), Google auth (`UC08`), thiết lập mật khẩu lần đầu (`UC09`), quản lý phiên (`UC10`–`UC12`), cùng 3 API nội bộ (tra cứu user, cập nhật trạng thái với actor `ADMIN`, và introspection RFC 7662). Xem [bản đồ 20 API](docs/api/README.md).
- **Cơ sở dữ liệu & nền tảng:** Spring Boot 4.1.1, Java 25, Flyway **V1–V12 (12 bảng nghiệp vụ)** trên `UserDB_DEV`. [V12](docs/design/data-model.md#user-status-v12) mở rộng trạng thái tài khoản. [V7](docs/design/data-model.md#user-wallet-schema) schema lõi Wallet, [V8](docs/design/data-model.md#wallet-topup-storage) `WalletTopUps` và [V9](docs/design/data-model.md#membership-purchase-storage) `MembershipPurchases`. [Nền tảng backend](docs/design/foundation.md) · [OpenAPI/Swagger UI](docs/api/openapi.md)
- **Admin Service.** Đã triển khai [danh sách tài khoản](docs/api/internal-user-management.md) với tìm kiếm không phân biệt hoa thường và dấu tiếng Việt, lọc hạng hiệu lực và phân trang. [Hai API thống kê](docs/api/internal-statistics.md) cung cấp số liệu tài khoản, hội viên và doanh thu VIP cho Dashboard.
- **Wallet.** Trong **34 API** của User Service có 11 API mở rộng cho lịch sử ví, cọc, nạp tiền và hội viên. GET hồ sơ và GET user nội bộ trả hạng hội viên hiệu lực. Nạp ví có thể thử độc lập. Mua hoặc gia hạn VIP cần kết nối HTTPS tới Admin Service. [Bản đồ API Wallet](docs/api/README.md#user-wallet-design) · [Tích hợp VIP](docs/api/user-membership-purchases.md)
- **Nạp tiền qua VNPAY Sandbox.** Đã triển khai hai API người dùng, IPN chung và tác vụ hết hạn. Đã kiểm tra kết nối HTTPS qua ngrok và ghi có một lần với IPN giả lập. Còn thử thanh toán bằng thẻ NCB trên Sandbox. [Hướng dẫn demo](docs/guides/local-development.md#wallet-topup-sandbox-setup) · [Kết quả kiểm thử](docs/guides/development.md#wallet-topup-verification)
- **[Dọn phiên và refresh token](docs/guides/local-development.md#session-cleanup).** Tác vụ mặc định chạy lúc 03:00 giờ Việt Nam. Tính từ khi phiên kết thúc, token được dọn sau 7 ngày và bản ghi phiên sau 30 ngày.
- **Xác thực service.** Cả [11 API nội bộ](docs/api/internal-integration.md#internal-key-access) kiểm tra `X-Internal-Api-Key` gồm 64 ký tự Hex và quyền theo method/path. Hai PATCH kiểm tra thêm JWT actor Admin. User gửi khóa riêng khi lấy gói VIP từ Admin qua HTTPS.
- **Còn cần tích hợp.** Kiểm tra Gateway và các service qua proxy TLS với khóa riêng. Thử xóa mềm từ Admin và mua VIP qua VNPAY Sandbox trên môi trường demo.

Xem đầy đủ mốc triển khai theo ngày tại [docs/changelog.md](docs/changelog.md).

## Công nghệ và yêu cầu

| Thành phần | Phiên bản hoặc vai trò |
| --- | --- |
| Java | JDK 25, cấu hình `JAVA_HOME` |
| Spring Boot | 4.1.1; Web MVC, Data JPA, Security, Validation |
| PostgreSQL | 15 trở lên, database phải được tạo trước |
| Flyway | Quản lý schema; Hibernate chỉ validate |
| Maven Wrapper | Có sẵn trong `backend/`; cần mạng để tải dependency lần đầu |

## Chạy nhanh

Các lệnh dùng **PowerShell trên Windows**, bắt đầu từ thư mục gốc repository.

**1. Tạo database** bằng pgAdmin hoặc `psql` với tài khoản có quyền phù hợp:

```sql
CREATE DATABASE "UserDB";
```

Flyway tạo schema trong database đã tồn tại. Khi nâng cấp database cũ, **V6 chỉ chạy nếu `RefreshTokens` hoàn toàn rỗng**; không tự xóa hoặc thu hồi token để vượt điều kiện này.

**2. Chuẩn bị cấu hình:**

```powershell
cd backend
if (-not (Test-Path .env)) {
    Copy-Item .env.example .env
}
```

Trước khi khởi động, cấu hình [bốn khóa chiều vào bắt buộc](docs/guides/local-development.md#internal-key-setup) trong `backend/.env` hoặc môi trường. Chỉ cấu hình `ADMIN_SERVICE_BASE_URL` khi đã có URL HTTPS và `USER_TO_ADMIN_KEY` của Admin.

Sửa cấu hình PostgreSQL trong `backend/.env` theo môi trường.

```properties
DB_USERNAME=postgres
DB_URL=jdbc:postgresql://localhost:5432/UserDB
DB_PASSWORD=your_password
```

File dùng định dạng Java properties: `KEY=value`, không bao giá trị bằng dấu nháy. Không commit `.env` hoặc thông tin xác thực thực tế.

**3. Chạy ứng dụng** từ `backend/`:

```powershell
.\mvnw.cmd spring-boot:run
```

Ứng dụng lắng nghe tại `http://localhost:5001`. Giữ thư mục chạy là `backend/` vì `.env` được đọc theo thư mục làm việc.

Ứng dụng cần cặp khóa PEM hợp lệ trong `.secrets/` để khởi động. Login cần tài khoản `ACTIVE` có hash Argon2id đúng định dạng. Người dùng có thể tạo tài khoản qua UC01 sau khi cấu hình OTP/SMTP. Xem [cấu hình khóa](docs/features/user-security.md#cấu-hình-khóa-và-khởi-động).

Mở Swagger UI tại `http://localhost:5001/swagger-ui.html`. Đặc tả JSON tại `/v3/api-docs` và YAML tại `/v3/api-docs.yaml`. UI tắt `Try it out` và hiển thị các operation đã triển khai. Xem [OpenAPI/Swagger UI](docs/api/openapi.md).

Xem [hướng dẫn môi trường cục bộ](docs/guides/local-development.md) để cấu hình chi tiết OTP/SMTP/Google, đóng gói JAR và xử lý lỗi.

## Kiểm thử

Test `contextLoads` và các test tích hợp dùng PostgreSQL thật và chạy Flyway. Tạo database riêng bằng pgAdmin hoặc `psql`:

```sql
CREATE DATABASE "UserDB_test";
```

Sau đó chạy từ `backend/`, dùng credentials đã cấu hình:

```powershell
.\mvnw.cmd "-Dspring.datasource.url=jdbc:postgresql://localhost:5432/UserDB_test" test
```

Để kiểm tra nhanh hạ tầng OpenAPI/Swagger mà không cần database hay `.env`:

```powershell
.\mvnw.cmd -Dtest=ApiDocumentationTests test
```

Xem danh sách đầy đủ các nhóm test không dùng database và quy trình kiểm thử tại [hướng dẫn phát triển](docs/guides/development.md).

## Tài liệu và đóng góp

| Nội dung | Tài liệu |
| --- | --- |
| Mục lục & hiện trạng tổng quan | [docs/README.md](docs/README.md) |
| Lịch sử triển khai & kiểm thử | [Changelog](docs/changelog.md) |
| Kiến trúc & phạm vi tích hợp | [Kiến trúc](docs/design/architecture.md) |
| Phạm vi mở rộng Wallet | [Wallet Scope](docs/design/user-wallet-scope.md) |
| Bản đồ 34 API đã triển khai (20 V1 + 11 Wallet + 3 Admin) | [Tra cứu API](docs/api/README.md) · [OpenAPI runtime](backend/src/main/resources/openapi/user-service.yaml) |
| Hợp đồng hiện hành của 16 API gốc | [API hiện hành](docs/api/current-contract.md) |
| 4 API phiên và introspection | [Quản lý phiên](docs/api/sessions.md) |
| Schema V1–V12 và ràng buộc migration | [Mô hình dữ liệu](docs/design/data-model.md) |
| Quyết định đã xác nhận / còn mở | [Đã xác nhận](docs/decisions/confirmed-decisions.md) · [Còn mở](docs/decisions/open-decisions.md) |
| Quy trình phát triển và kiểm thử | [Hướng dẫn phát triển](docs/guides/development.md) |

Thành viên nhóm đọc phạm vi và các quyết định trước khi thay đổi nghiệp vụ. Khi đề xuất thay đổi, mô tả mục đích, cập nhật docs liên quan và ghi rõ kiểm tra đã chạy. Câu hỏi nghiệp vụ cần được chủ dự án xác nhận. Hướng dẫn riêng cho coding agent nằm trong [AGENTS.md](AGENTS.md).
