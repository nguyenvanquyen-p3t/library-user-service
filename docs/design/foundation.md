# Nền tảng backend dùng chung

Tài liệu này mô tả cấu trúc package, entity/repository cho 7 bảng lõi V1–V6, các repository đọc hội viên/ví và xử lý cọc, DTO, envelope, validation và xử lý exception dùng chung. Toàn bộ 20 API V1, GET lịch sử ví, GET ví Admin, PATCH hội viên và ba API cọc đã triển khai; schema hiện có V1–V9 với 12 bảng nghiệp vụ. Ba API nạp VNPAY Sandbox, adapter và tác vụ hết hạn đã triển khai; hai API VIP, IPN VNPAY chung, Gateway và Service JWT chưa triển khai. P01–P05 VIP đã chốt ngày 2026-12-08; thiết kế đích 31 API, runtime vẫn 29. IPN chung thay đường dẫn IPN nạp ví, không giữ alias; V11 đã có SQL/kiểm thử migration, chưa áp dụng DB dự án; SQL trong repo hiện tới V11. Xem tổng quan tại [docs/README.md](../README.md), [bản đồ API Wallet](../api/README.md#user-wallet-design) và lịch sử tại [changelog.md](../changelog.md).

## Package và trách nhiệm

Ngày 2026-11-17 thêm InternalUserStatusController/InternalUserStatusService/UserStatusAudit và AdminActor/Authenticator/AuthenticationFilter. Tái sử dụng DTO, khóa user và truy vấn revokeActiveByUser; không đổi migration. [Chi tiết implementation](../api/internal-integration.md#cap-nhat-trang-thai-implementation).

Ngày 2026-11-15 thêm internal.service.InternalUserService và internal.web.InternalUserController cho GET user nội bộ, tái sử dụng InternalUserSummary/UserRepository/RoleRepository. READ_COMMITTED/readOnly và chain riêng mặc định tin tưởng service; [chi tiết](../api/internal-integration.md#tra-cứu-user). Cùng ngày thêm internal.service.IntrospectionService và internal.web.IntrospectionController, dùng DTO/formatter hiện có. API lỗi 400/405/415/500/503 dùng JSON riêng; ba lỗi 401 service chỉ dành cho bước Service JWT sau. [Chi tiết](../api/sessions.md#introspect).

Tất cả package nằm dưới `com.library.userservice`:

| Package | Nội dung đã có |
| --- | --- |
| `config` | OpenAPI, quyền đọc tài liệu và cấu hình Jackson 3 của ứng dụng |
| `common.api` | `ApiResponse<T>`, `SuccessCode`, `ErrorCode`, `FieldViolation`, `ValidationErrorData` |
| `common.validation` | Chuẩn hóa, constraint dữ liệu đầu vào, xác nhận mật khẩu và PATCH |
| `common.exception` | `ApplicationException`, `ApiExceptionHandler`, `IntrospectionErrorFormatter` |
| `user.persistence` | `User` gồm hai cột hội viên, `Role`, `UserRole`, khóa ghép `UserRoleId`, repository, `UserStatus` và `ProfileWalletRepository` đọc hồ sơ/ví |
| `auth.persistence` | `UserIdentity`, `VerificationCode`, `RefreshToken`, repository và `VerificationPurpose` |
| `session.persistence` | `UserSession`, repository và `ClientType` |
| `auth.service`, `auth.web` | UC01–UC05 và UC08; OTP/SMTP, Local/Google, cấp phiên/token, rotation và logout |
| `security` | Argon2id, user JWT RS256, Bearer, xác thực user/phiên và actor Admin |
| `user.service`, `user.web` | Service/controller GET/PATCH hồ sơ UC06, đổi mật khẩu UC07 và thiết lập mật khẩu UC09; tính hạng hội viên hiệu lực |
| `internal.service`, `internal.web` | GET user nội bộ, GET ví Admin, PATCH trạng thái/hội viên, introspection và audit sau commit |
| `wallet.persistence`, `wallet.service`, `wallet.web`, `wallet.dto` | Repository JDBC, service/controller và DTO cho lịch sử ví, cọc và nạp tiền; adapter VNPAY trong `wallet.payment`, tác vụ hết hạn và điều phối IPN ngoài transaction |
| `user.dto`, `auth.dto`, `session.dto`, `internal.dto` | Request/response theo [hợp đồng hiện hành](../api/README.md); không có request DTO rỗng cho operation không có body |

Không tạo tầng service/controller rỗng. Đã thêm `auth.service`/`auth.web` cho login/refresh/logout và package `security`; repository có truy vấn khóa user, projection owner token, đọc role, thu hồi token còn hiệu lực theo phiên và insert phiên phục vụ UC02. Rotation và logout đã triển khai ngày 2026-11-11; API quản lý phiên UC10–UC12 đã triển khai; cleanup chưa triển khai. Các writer tiếp theo phải tuân thủ [transaction và cạnh tranh](requirements.md#ranh-giới-transaction), khóa user như login trước khi thao tác phiên/token.

## Ánh xạ dữ liệu

`InternalUserMembershipController`/`InternalUserMembershipService` dùng actor Admin hiện có và khóa actor/đích tăng dần. `UserMembershipRepository` cập nhật hai cột hội viên bằng JDBC/RETURNING trong cùng transaction JPA; giữ hai thuộc tính entity chỉ đọc và không save lại entity sau SQL. `UserMembershipAudit` ghi sau commit. `RequestValidationException` chuyển lỗi theo trường, gồm hạn VIP được kiểm tra sau khóa, qua handler chung. [PATCH hội viên](../api/internal-membership.md#internal-admin-membership-patch).

Wallet dùng repository JDBC trong transaction do Spring quản lý, chưa có entity cho năm bảng Wallet/thanh toán. `WalletTransactionService` kiểm tra ví, đếm và đọc trang trong snapshot `REPEATABLE_READ` chỉ đọc. `WalletDepositService` dùng `READ_COMMITTED`, khóa advisory theo nguồn `BORROW` và `operationKey`, tra lịch sử rồi khóa ví/khoản giữ để cập nhật số dư và giao dịch trong cùng transaction. [Đọc ví](../api/user-wallet-reads.md) · [Cọc nội bộ](../api/user-wallet-deposits.md)

`session.service.UserSessionService` và `session.web.UserSessionController` triển khai UC10–UC12. UC10 dùng count và truy vấn native LIMIT/OFFSET bigint trong snapshot REPEATABLE_READ; repository phân trang nền tảng vẫn giữ nguyên. UC12 có hai bulk query chọn phiên khác còn hiệu lực, thu hồi token trước phiên; caller khóa user, không save lại entity sau bulk update. Chi tiết tại [quản lý phiên](../features/user-sessions.md).

UC07 dùng `PasswordService.encode` với encoder hiện có và hai truy vấn `revokeActiveByUser` cho phiên/token. Bulk update tự flush password trước ghi, không clear persistence context; không save lại entity phiên đã đọc sau bulk update. Caller phải khóa user trước khi dùng các truy vấn này; xem [UC07](../features/user-password.md).

Entity dùng tên bảng/cột có dấu nháy kép và physical naming strategy chuẩn, giữ nguyên chữ hoa/chữ thường PostgreSQL. ID identity là `Integer`, ID phiên là `UUID`, thời gian là `Instant`. FK được ánh xạ bằng ID, không có collection hai chiều hoặc cascade ORM. Constraint database tiếp tục kiểm tra ownership và liên kết rotation.

`CreatedAt` dùng mặc định database. Riêng lệnh INSERT cấp OTP của UC01 ghi `CreatedAt` và `ExpiresAt` từ cùng mốc sau khi lấy khóa. `Users.UpdatedAt` do trigger V5 sinh và Hibernate đọc lại sau ghi. `UserSessions.LastSeenAt` lấy default database khi insert, có thể cập nhật sau đó; chưa có chính sách/tác vụ tự cập nhật. Không tự áp TTL trong entity. `RefreshToken.sessionId` không cập nhật qua ORM và setter từ chối đổi phiên đã gán; trigger database vẫn là lớp bảo vệ độc lập.

Caller truyền `now` vào truy vấn phiên còn hiệu lực, dùng `PageRequest` không có sort tùy ý; truy vấn sắp xếp `createdAt DESC, id ASC`. Caller tạo UUID cho phiên mới. UC02 dùng SessionCreationRepository insert JDBC trong transaction JPA để TTL khớp timestamp database. Với caller khác dùng `save` cho UUID đã gán, Spring Data có thể merge: dùng entity do `save` trả về, không giả định đầu vào đã được quản lý.

## DTO, JSON và validation

Request chuẩn hóa username/email bằng `strip()` và lowercase với `Locale.ROOT`, fullName bằng `strip()`, trước khi kiểm tra độ dài. Password, OTP, token và Google subject được giữ nguyên. Phân loại whitespace Unicode của Java có thể khác POSIX PostgreSQL theo locale; constraint database vẫn giữ nguyên và không bị thay bằng validation ứng dụng.

Constraint `@Input` và các constraint liên quan thực hiện [quy tắc JSON](../api/json-schema.md); các service/security hiện có xử lý hiệu lực token/OTP, UNIQUE và quyền nghiệp vụ. Mã lỗi constraint là mã ổn định, được chuyển sang thông báo tiếng Việt trong `data.errors`. Độ dài mật khẩu mới không áp lên password login/currentPassword.

`ProfilePatchRequest` giữ cờ presence riêng: thiếu trường để giữ nguyên, `phoneNumber: null` để xóa; cờ không xuất hiện trong JSON. Dùng `hasFullName()`/`hasPhoneNumber()` khi áp dụng PATCH. `SessionQuery()` chứa mặc định page 0/size 20; controller danh sách phiên và lịch sử ví áp các mặc định này khi binding, đồng thời từ chối query sai kiểu/giới hạn.

`JsonConfiguration` tùy biến mapper do Spring Boot quản lý: từ chối trường lạ, số/boolean bị ép thành string, số thập phân thành integer và số thành enum. Không tạo mapper thay thế độc lập cho HTTP. DTO chứa thông tin xác thực che dữ liệu trong `toString()`; không log DTO/exception gốc có dữ liệu đầu vào.

Response giữ đủ required/null theo hợp đồng, mảng không null. Ba nhánh Google là ba record riêng; introspection active/inactive là hai kiểu riêng. `ApiResponse<T>` không tự bọc response toàn ứng dụng và không được dùng cho introspection. Không serialize entity làm response.

## Xử lý lỗi và giới hạn

`ApiExceptionHandler` chỉ xử lý request thuộc controller trong package dự án; lỗi method security chuyển lại Security để trả 403 đúng envelope. Với 405/415 xảy ra trước khi chọn controller, kiểm tra path đã đăng ký của controller dự án; không giả định mọi path `/api/v1/**` đã có endpoint. springdoc và tài nguyên tĩnh giữ cơ chế riêng; filter Security dùng `SecurityErrorWriter` theo [bảo mật người dùng](../features/user-security.md).

Validation trả HTTP 400/`VALIDATION_ERROR`; JSON hỏng hoặc thiếu body bắt buộc dùng `INVALID_REQUEST`. Chỉ constraint UNIQUE đã biết được ánh xạ thành conflict nghiệp vụ; các vi phạm khác dùng `INTERNAL_ERROR`. Lỗi truy cập dữ liệu tạm thời dùng 503; lỗi ngoài dự kiến dùng 500. Log xử lý lỗi 5xx chỉ ghi loại exception, không ghi exception message, SQL hoặc rejected value. Không bật log chi tiết HTTP/SQL chứa thông tin xác thực.

`ApplicationException` nhận mã lỗi đã chốt; `OTP_RATE_LIMITED` yêu cầu thêm số giây `Retry-After` do nghiệp vụ tính. `IntrospectionRequest.fromForm` kiểm tra danh sách trường, tham số lặp và token thiếu/rỗng; giai đoạn chức năng mặc định tin tưởng service gọi; xác thực/quyền Gateway bổ sung sau. `IntrospectionErrorFormatter` chuẩn bị đủ tám biến thể lỗi/header riêng; đã gắn formatter vào endpoint introspection ngày 2026-11-15; authentication entry point Service JWT chưa triển khai. Cấu hình Service JWT vẫn PENDING DECISION.

## Kiểm thử

Từ `backend/`, dùng Java 25 và Maven Wrapper. Kiểm thử nền tảng/Swagger không đọc `.env`, không kết nối datasource hoặc chạy Flyway:

```powershell
.\mvnw.cmd "-Dtest=FoundationTests,ApiDocumentationTests" test
```

Kiểm thử dữ liệu tải context thực và Flyway. **Database `UserDB_test` và credentials phải được chuẩn bị trước; V6 yêu cầu RefreshTokens hoàn toàn rỗng. Không xóa dữ liệu hoặc sửa migration để vượt điều kiện.**

```powershell
.\mvnw.cmd "-Dspring.datasource.url=jdbc:postgresql://localhost:5432/UserDB_test" test
```

`PersistenceFoundationTests` chỉ bật khi system property `spring.datasource.url` chỉ rõ database có tên `UserDB_test`; dữ liệu fixture nằm trong transaction rollback. Việc Flyway tạo schema và identity sequence tăng không được rollback cùng fixture. `contextLoads` hiện hữu vẫn cần chỉ định database test khi chạy toàn bộ test.

Nhóm test nền tảng kiểm tra serialization, presence/null, validation, lỗi HTTP qua controller chỉ có trong test, formatter introspection, Hibernate validate đủ 7 entity lõi, repository, trigger, FK ownership/rotation, SessionId bất biến và phân trang phiên. Các nhóm test nghiệp vụ riêng kiểm tra 20 API V1, hai phần mở rộng GET, lịch sử ví, GET ví Admin và ba API cọc; xem [hướng dẫn kiểm thử](../guides/development.md#kiểm-thử-hiện-có). Gateway và Service JWT chưa có implementation hoặc kiểm thử tích hợp tương ứng.

Kết quả kiểm tra thực tế được ghi trong [hướng dẫn phát triển](../guides/development.md#kiểm-thử-hiện-có); không dùng kết quả SQL lịch sử thay cho test nền tảng hiện tại.
