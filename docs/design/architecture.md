# Kiến trúc và phạm vi

Tài liệu mô tả ranh giới giữa User Service, Gateway, Admin, Borrow, Book Service, Google và dịch vụ email. Runtime có 34 API đã triển khai, gồm 20 API V1, 11 API Wallet và ba GET cho Admin. [`UserDB_DEV` đã áp dụng Flyway V1–V12](../decisions/confirmed-decisions.md#project-db-v12) với 12 bảng nghiệp vụ. [Bản đồ API](../api/README.md) · [Mô hình dữ liệu](data-model.md)

## Ranh giới trách nhiệm

**Trạng thái 2026-12-21.** [Phương án xác thực](../decisions/confirmed-decisions.md#internal-api-key) đã chốt. Runtime hiện kiểm tra user, phiên, quyền sở hữu và actor Admin theo từng API. User kiểm tra khóa liên dịch vụ và quyền trên [11 API nội bộ](../api/internal-integration.md#internal-key-access).

Phạm vi 2026-10-19 gồm 7 bảng, 20 API thiết kế. Chính sách tài khoản và giới hạn chức năng được duy trì tại [sổ quyết định](../decisions/confirmed-decisions.md#phạm-vi); tra cứu HTTP tại [bản đồ API](../api/README.md).

| Thành phần | Trách nhiệm | Căn cứ và trạng thái |
| --- | --- | --- |
| User Service | Đăng ký, xác minh email, đăng nhập local/Google, token, hồ sơ, mật khẩu, quản lý phiên | UC01–UC12, thiết kế nguồn |
| User Service | Lưu tài khoản, role, liên kết đăng nhập, hash token và mã xác minh | Migration V1–V6 có trong repo; V6 đã áp dụng vào database dự án theo xác nhận của chủ dự án ngày 2026-10-25; xem [mô hình dữ liệu](data-model.md#migration-v6-quản-lý-phiên) |
| Admin Service | Khởi xướng và điều phối khóa, mở khóa/kích hoạt lại | Chủ dự án xác nhận |
| User Service | Cập nhật trạng thái tài khoản theo yêu cầu của Admin Service và xác minh actor `ADMIN` | [PATCH trạng thái hiện hành](../api/internal-integration.md#cap-nhat-trang-thai-implementation) |
| Gateway | Xác minh JWT, gọi introspection, kiểm tra quyền theo tuyến và chuyển tiếp JWT gốc | Dùng khóa riêng để gọi User trong thiết kế đích |
| Borrow Service | Kiểm tra điều kiện nghiệp vụ mượn từ thông tin user nhận được | Excel Sheet1 hàng 18 |
| Web/Android | Gọi API người dùng, giữ/xóa token theo luồng đăng nhập | Thiết kế nguồn; cách lưu token chưa chốt |
| Google | Cung cấp danh tính đăng nhập ngoài | UC08 |
| Dịch vụ gửi email | Gửi mã đăng ký, khôi phục và thiết lập mật khẩu | UC01, UC05, UC09; SMTP đồng bộ sau commit OTP đã chốt ngày 2026-10-31, nhà cung cấp/cấu hình môi trường còn mở |

### Trách nhiệm trong thiết kế Wallet

| Thành phần | Trách nhiệm đã chốt |
| --- | --- |
| **User Service** | Cung cấp hạng hội viên hiệu lực và hạn VIP. Quản lý ví, lịch sử giao dịch, yêu cầu nạp và đơn mua/gia hạn VIP. Xác minh thanh toán trước khi cộng tiền hoặc áp dụng hạn VIP. [Đọc ví](../api/user-wallet-reads.md) · [Nạp tiền](../api/user-wallet-topups.md) · [Mua/gia hạn VIP](../api/user-membership-purchases.md) |
| **Admin Service** | Quản lý cấu hình gói `MembershipPackages`. Dùng API nội bộ để tra cứu hội viên, xem số dư ví và điều phối nâng/hạ hạng thủ công. User Service xác minh actor Admin khi sửa hạng và ghi audit sau commit. [Hợp đồng hội viên nội bộ](../api/internal-membership.md) |
| **Borrow Service** | Dùng trạng thái user và hạng hội viên để áp dụng quy định mượn, tính cọc và phí. Có thể [tra cứu số dư ví](../api/internal-membership.md#internal-admin-wallet-get) qua cùng API với Admin. Gọi User Service để giữ, hoàn hoặc khấu trừ cọc theo trạng thái phiếu. [Hợp đồng cọc](../api/user-wallet-deposits.md) |
| **Book Service** | Quản lý danh mục sách và [chức năng đọc sách điện tử](../decisions/confirmed-decisions.md#book-service-reading). Đối chiếu trạng thái tài khoản và hạng hội viên hiệu lực với `AccessLevel` của sách để quyết định quyền đọc toàn bộ hoặc đọc thử. [Tra cứu hội viên](../api/internal-membership.md#internal-membership-get) |

Nạp ví và mua/gia hạn VIP dùng chung VNPAY Sandbox và [IPN chung](../api/user-membership-purchases.md#membership-payment-ipn). User Service lấy điều kiện gói từ Admin lúc tạo đơn và lưu giá/thời hạn theo đơn. Cấu hình môi trường, phối hợp triển khai Admin và báo cáo tổng cọc theo [quyết định còn mở](../decisions/open-decisions.md#user-wallet-pending).

Theo [thiết kế ba GET cho Admin](../api/README.md#admin-reads), User Service đã hỗ trợ lọc và phân trang tài khoản. Hai API thống kê tổng hợp số liệu người dùng, hội viên và doanh thu VIP từ UserDB trong transaction chỉ đọc. Admin Service gọi riêng từng API và ghép kết quả với dữ liệu từ Book và Borrow để hiển thị Dashboard. Nếu một nguồn lỗi, Admin vẫn có thể hiển thị các nhóm đã tải được.

## Luồng tích hợp mục tiêu

Luồng đích cho Web, Android và các service khi xử lý request bảo vệ.

```mermaid
flowchart LR
    Client[Web / Android] --> Gateway[API Gateway]
    Gateway -->|Introspection và API người dùng| User[User Service]
    Gateway -->|JWT gốc| Admin[Admin Service]
    Gateway -->|JWT gốc| Borrow[Borrow Service]
    Gateway -->|JWT gốc| Book[Book Service]
    Admin -->|Introspection và quản trị| User
    Borrow -->|Introspection và nghiệp vụ cọc| User
    Book -->|Introspection và tra cứu hội viên| User
    User -->|Lấy gói VIP| Admin
    User --> DB[(PostgreSQL UserDB)]
    Client --> Google[Google Identity]
    Google -->|ID Token qua client| Client
    User -->|Gửi mã xác minh| Mail[Dịch vụ email]
```

Thiết kế tích hợp dùng API User Service để truy cập dữ liệu user. Không có hợp đồng cho phép Admin Service hoặc Borrow Service ghi trực tiếp UserDB. API nội bộ vẫn phải xác thực và phân quyền; tiền tố `/internal` tự nó không tạo ra bảo vệ.

1. Web và Android chỉ gọi Gateway. Gateway tách tuyến công khai, tuyến bảo vệ và tuyến nội bộ. Chặn truy cập công khai tới `/api/v1/internal/**`, loại header nội bộ và header tự khai danh tính từ client. Cấu hình CORS, giới hạn tần suất, timeout và TLS.
2. Với tuyến bảo vệ, Gateway xác minh chữ ký và claims theo [Q14](../decisions/confirmed-decisions.md#access-token-key-pair), gọi [introspection](../api/sessions.md#introspect) và kiểm tra role theo tuyến. Gateway chuyển tiếp JWT gốc trong `Authorization: Bearer <access_token>`.
3. Borrow, Book và Admin xác minh JWT độc lập và gọi lại introspection bằng [khóa riêng](../api/internal-integration.md#internal-key-access). Trước khi xử lý nghiệp vụ, mỗi service kiểm tra roles hiện tại và quyền sở hữu tài nguyên. User kiểm tra phiên trực tiếp trong UserDB.
4. Một request bảo vệ đến Borrow, Book hoặc Admin có thể cần hai lượt introspection. Không cache active. Đặt timeout hữu hạn, theo dõi độ trễ và tránh retry vô hạn. Theo [P05](../api/sessions.md#introspection-caller-errors), trả 503 cho frontend khi introspection gặp lỗi khóa, quyền service, lỗi 500/503 hoặc timeout. Giữ phiên client. Token người dùng mất hiệu lực dẫn đến 401, người dùng hợp lệ thiếu quyền nhận 403.

Giữ ngoại lệ cho API công khai, gồm đăng nhập, đăng ký, Google và khôi phục mật khẩu. Refresh và logout dùng refresh token trong JSON. [IPN VNPAY](../api/user-wallet-topups.md#wallet-topup-adapter) nhận callback đã ký từ cổng thanh toán, dùng JSON riêng và không yêu cầu User JWT hay khóa liên dịch vụ. Giữ nguyên [quy tắc SMTP](../decisions/confirmed-decisions.md#otp-email-delivery) và [audit, retry](../decisions/confirmed-decisions.md#admin-status-contract).

## Hiện trạng kỹ thuật

`backend/pom.xml` khai báo Java 25 và Spring Boot 4.1.1, cùng Web MVC, Security, Validation, Data JPA, Flyway và PostgreSQL driver. Đây là phiên bản repo đang dùng, không phải tuyên bố về phiên bản mới nhất của các công nghệ.

`application.yml` đặt cổng 5001, import `.env` tùy chọn. Hibernate validate schema; Flyway quản lý schema. Đã có JWT RS256, Argon2id, Bearer và toàn bộ UC01–UC12. UC01, UC05 và UC09 dùng chung adapter SMTP. Gateway, discovery, message broker, Docker và CI thuộc các phần chưa triển khai. OpenAPI/Swagger UI phục vụ 20 API V1, ba GET cho Admin, GET lịch sử ví, GET ví nội bộ, PATCH hội viên và ba POST giữ, hoàn, khấu trừ cọc cùng các API nạp ví, mua/gia hạn VIP và IPN chung với trạng thái `IMPLEMENTED`. [OpenAPI/Swagger UI](../api/openapi.md)

JWT và user/phiên được xác minh bởi [nền tảng bảo mật](../features/user-security.md); role đọc hiện tại từ database, không chứa trong JWT. Chưa có health endpoint hoặc Actuator.

[Nền tảng backend theo chức năng](foundation.md) gồm entity/repository, DTO, envelope, validation và xử lý exception. Security stateless mở đúng các path đăng ký Local, login/refresh/logout, quên/reset mật khẩu và Google. Introspection, ba GET cho Admin, GET user nội bộ, GET ví nội bộ và ba API cọc yêu cầu khóa đúng quyền. PATCH trạng thái/hội viên kiểm tra thêm JWT actor Admin. Các path nội bộ ngoài bảng bị chặn trước chain user. Các API người dùng còn lại yêu cầu Bearer. [Security hiện hành](../features/user-security.md#http-và-transaction)

## Những ranh giới cần giữ khi triển khai

API cập nhật hồ sơ không được trở thành đường sửa `roles`, `status`, `password`, username hoặc email ngoài hợp đồng đã chốt. Cấp `READER` khi đăng ký là quy tắc đăng ký trong nguồn, cần phân biệt với chức năng gán quyền quản trị.

Gateway gọi introspection để User Service xác minh JWT và trạng thái user/phiên. Danh tính Gateway tách khỏi user token được kiểm tra; service nghiệp vụ vẫn kiểm tra quyền trên dữ liệu. Không cho client đi vòng vào backend hoặc tin header danh tính tùy ý. Xem [hợp đồng Gateway](../api/sessions.md#danh-tính-gateway-và-vận-hành).

Chính sách [token](../decisions/confirmed-decisions.md#user-tokens) và [thời hạn phiên](../decisions/confirmed-decisions.md#session-lifetime) được duy trì ở sổ quyết định. Thu hồi refresh token đơn thuần không vô hiệu JWT; thiết kế kiểm tra phiên ở lần introspection sau commit. Không cam kết hủy request đã qua kiểm tra. Nền tảng Bearer đã kiểm tra phiên; UC04 đã thu hồi phiên và refresh token ngày 2026-11-11. API quản lý phiên UC10–UC12 đã triển khai ngày 2026-11-14; introspection đã triển khai ngày 2026-11-15 theo [hợp đồng](../api/sessions.md#introspect); Gateway chưa triển khai.
