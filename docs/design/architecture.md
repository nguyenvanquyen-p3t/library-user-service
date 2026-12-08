# Kiến trúc và phạm vi

Tài liệu này mô tả kiến trúc mục tiêu và ranh giới trách nhiệm giữa User Service với Gateway, Admin, Borrow, E-Reading, Google và dịch vụ email. Toàn bộ 20 API V1, GET lịch sử ví, GET ví Admin, PATCH hội viên và ba API giữ, hoàn, khấu trừ cọc đã triển khai. Hai phần mở rộng GET hồ sơ và GET user nội bộ cũng đã triển khai; ba API nạp VNPAY Sandbox và tác vụ hết hạn đã triển khai; thiết kế đích giữ 31 API, runtime hiện có 29 operation. Hai API VIP mới và chuyển đổi IPN chung thay endpoint cũ chưa triển khai; không giữ alias cũ theo [điều chỉnh tiếp ngày 2026-12-08](../decisions/confirmed-decisions.md#vnpay-single-ipn-decision). Flyway V1–V9 có trong repo và đã áp dụng theo xác nhận của chủ dự án, với 12 bảng nghiệp vụ. [Bản đồ API](../api/README.md#user-wallet-design) · [Mô hình dữ liệu](data-model.md) · [Changelog](../changelog.md)

## Ranh giới trách nhiệm

**Thứ tự triển khai chốt ngày 2026-11-10:** [các service mặc định tin tưởng nhau khi code chức năng](../decisions/confirmed-decisions.md#deferred-service-auth), tạm chưa xác thực danh tính/quyền service cho Admin/Borrow/Gateway. Bổ sung Service JWT sau khi hoàn tất tất cả chức năng; các yêu cầu xác thực service bên dưới là kiến trúc đích của bước sau. User JWT, phiên, ownership và actor ADMIN vẫn áp dụng. Đợt UC02 đã bổ sung nền tảng user security; Service JWT tiếp tục hoãn; GET user nội bộ và introspection đã triển khai ngày 2026-11-15, PATCH trạng thái đã triển khai ngày 2026-11-17.

Phạm vi 2026-10-19 gồm 7 bảng, 20 API thiết kế. Chính sách tài khoản và giới hạn chức năng được duy trì tại [sổ quyết định](../decisions/confirmed-decisions.md#phạm-vi); tra cứu HTTP tại [bản đồ API](../api/README.md).

| Thành phần | Trách nhiệm | Căn cứ và trạng thái |
| --- | --- | --- |
| User Service | Đăng ký, xác minh email, đăng nhập local/Google, token, hồ sơ, mật khẩu, quản lý phiên | UC01–UC12, thiết kế nguồn |
| User Service | Lưu tài khoản, role, liên kết đăng nhập, hash token và mã xác minh | Migration V1–V6 có trong repo; V6 đã áp dụng vào database dự án theo xác nhận của chủ dự án ngày 2026-10-25; xem [mô hình dữ liệu](data-model.md#migration-v6-quản-lý-phiên) |
| Admin Service | Khởi xướng và điều phối khóa, mở khóa/kích hoạt lại | Chủ dự án xác nhận |
| User Service | Cập nhật trạng thái tài khoản theo yêu cầu của Admin Service và xác minh actor `ADMIN` | [PATCH trạng thái hiện hành](../api/internal-integration.md#cap-nhat-trang-thai-implementation) |
| Gateway | Xác thực request người dùng qua introspection và định tuyến tới service đích | Dùng Service JWT riêng gọi User Service; chưa triển khai |
| Borrow Service | Kiểm tra điều kiện nghiệp vụ mượn từ thông tin user nhận được | Excel Sheet1 hàng 18 |
| Web/Android | Gọi API người dùng, giữ/xóa token theo luồng đăng nhập | Thiết kế nguồn; cách lưu token chưa chốt |
| Google | Cung cấp danh tính đăng nhập ngoài | UC08 |
| Dịch vụ gửi email | Gửi mã đăng ký, khôi phục và thiết lập mật khẩu | UC01, UC05, UC09; SMTP đồng bộ sau commit OTP đã chốt ngày 2026-10-31, nhà cung cấp/cấu hình môi trường còn mở |

### Trách nhiệm trong thiết kế Wallet

| Thành phần | Trách nhiệm đã chốt |
| --- | --- |
| **User Service** | Cung cấp hạng hội viên hiệu lực và hạn VIP. Quản lý ví, lịch sử giao dịch, yêu cầu nạp và đơn mua/gia hạn VIP. Xác minh thanh toán trước khi cộng tiền hoặc áp dụng hạn VIP. [Đọc ví](../api/user-wallet-reads.md) · [Nạp tiền](../api/user-wallet-topups.md) · [Mua/gia hạn VIP](../api/user-membership-purchases.md) |
| **Admin Service** | Quản lý cấu hình gói `MembershipPackages`. Dùng API nội bộ để tra cứu hội viên, xem số dư ví và điều phối nâng/hạ hạng thủ công. User Service xác minh actor Admin khi sửa hạng và ghi audit sau commit. [Hợp đồng hội viên nội bộ](../api/internal-membership.md) |
| **Borrow Service** | Dùng trạng thái user và hạng hội viên để áp dụng quy định mượn, tính cọc và phí. Gọi User Service để giữ, hoàn hoặc khấu trừ cọc theo trạng thái phiếu. [Hợp đồng cọc](../api/user-wallet-deposits.md) |
| **E-Reading** | Dùng trạng thái user và hạng hội viên từ GET user nội bộ. Đối chiếu `AccessLevel` để quyết định quyền đọc toàn bộ hoặc đọc thử. [Tra cứu hội viên](../api/internal-membership.md#internal-membership-get) |

Nạp tiền đã chốt [VNPAY Sandbox với thẻ test NCB và IPN riêng](../api/user-wallet-topups.md) ngày 2026-12-06; [P01–P06 cho adapter/IPN](../decisions/confirmed-decisions.md#wallet-topup-adapter-decision) chốt ngày 2026-12-07 gồm chữ ký/tham chiếu, bằng chứng thời điểm, mapping, đối soát thủ công và giới hạn log, cấu hình cùng tác vụ hết hạn. Adapter, ba API nạp và tác vụ hết hạn đã triển khai, kiểm thử tự động bằng cấu hình giả lập; chưa thử giao dịch sandbox thật. V10 đã có SQL chuẩn bị schema, chưa áp dụng DB dự án. Hợp đồng VIP/Admin, thanh toán sandbox/IPN chung và phạm vi V11 đã [chốt ngày 2026-12-08](../decisions/confirmed-decisions.md#membership-purchase-contract-decision), V11 sau đó đã có SQL/kiểm thử migration theo yêu cầu tiếp, chưa áp dụng DB dự án hoặc triển khai API VIP. Cấu hình môi trường, phối hợp triển khai Admin, báo cáo và quyền Service JWT mới tiếp tục theo [quyết định còn mở](../decisions/open-decisions.md#user-wallet-pending).

## Luồng tích hợp mục tiêu

Sơ đồ dưới đây mô tả luồng tài khoản V1 và tích hợp Gateway ở kiến trúc mục tiêu.

```mermaid
flowchart LR
    Client[Web / Android] --> Gateway[API Gateway]
    Gateway -->|Introspection và route người dùng| User[User Service]
    Admin[Admin Service] -->|API nội bộ cập nhật trạng thái| User
    Borrow[Borrow Service] -->|API nội bộ tra cứu user| User
    User --> DB[(PostgreSQL UserDB)]
    Client --> Google[Google Identity]
    Google -->|ID Token qua client| Client
    User -->|Gửi mã xác minh| Mail[Dịch vụ email]
```

Thiết kế tích hợp dùng API User Service để truy cập dữ liệu user. Không có hợp đồng cho phép Admin Service hoặc Borrow Service ghi trực tiếp UserDB. API nội bộ vẫn phải xác thực và phân quyền; tiền tố `/internal` tự nó không tạo ra bảo vệ.

Các hợp đồng V1 đã chốt gồm [xác thực service và actor Admin](../decisions/confirmed-decisions.md#internal-service-auth), [SMTP sau commit](../decisions/confirmed-decisions.md#otp-email-delivery), [retry, cạnh tranh và audit trạng thái](../decisions/confirmed-decisions.md#admin-status-contract) và [user access token Q14](../decisions/confirmed-decisions.md#access-token-key-pair). Cấu hình Service JWT thuộc [giai đoạn bổ sung xác thực service](../decisions/confirmed-decisions.md#deferred-service-auth).

## Hiện trạng kỹ thuật

`backend/pom.xml` khai báo Java 25 và Spring Boot 4.1.1, cùng Web MVC, Security, Validation, Data JPA, Flyway và PostgreSQL driver. Đây là phiên bản repo đang dùng, không phải tuyên bố về phiên bản mới nhất của các công nghệ.

`application.yml` đặt cổng 5001, import `.env` tùy chọn. Hibernate validate schema; Flyway quản lý schema. Đã có JWT RS256, Argon2id, Bearer và toàn bộ UC01–UC12. UC01, UC05 và UC09 dùng chung adapter SMTP. Gateway, discovery, message broker, Docker và CI thuộc các phần chưa triển khai. OpenAPI/Swagger UI phục vụ 20 API V1, GET lịch sử ví, GET ví Admin, PATCH hội viên và ba POST giữ, hoàn, khấu trừ cọc cùng ba API nạp VNPAY Sandbox với trạng thái `IMPLEMENTED`. [OpenAPI/Swagger UI](../api/openapi.md)

JWT và user/phiên được xác minh bởi [nền tảng bảo mật](../features/user-security.md); role đọc hiện tại từ database, không chứa trong JWT. Chưa có health endpoint hoặc Actuator.

[Nền tảng backend theo chức năng](foundation.md) gồm entity/repository, DTO, envelope, validation và xử lý exception. Security stateless mở đúng các path đăng ký Local, login/refresh/logout, quên/reset mật khẩu và Google. Introspection, GET user nội bộ, GET ví Admin và ba API cọc có chain mặc định tin tưởng service; PATCH trạng thái/hội viên có chain actor Admin riêng. Các API người dùng còn lại yêu cầu Bearer. [Security hiện hành](../features/user-security.md#http-và-transaction)

## Những ranh giới cần giữ khi triển khai

API cập nhật hồ sơ không được trở thành đường sửa `roles`, `status`, `password`, username hoặc email ngoài hợp đồng đã chốt. Cấp `READER` khi đăng ký là quy tắc đăng ký trong nguồn, cần phân biệt với chức năng gán quyền quản trị.

Gateway gọi introspection để User Service xác minh JWT và trạng thái user/phiên. Danh tính Gateway tách khỏi user token được kiểm tra; service nghiệp vụ vẫn kiểm tra quyền trên dữ liệu. Không cho client đi vòng vào backend hoặc tin header danh tính tùy ý. Xem [hợp đồng Gateway](../api/sessions.md#danh-tính-gateway-và-vận-hành).

Chính sách [token](../decisions/confirmed-decisions.md#user-tokens) và [thời hạn phiên](../decisions/confirmed-decisions.md#session-lifetime) được duy trì ở sổ quyết định. Thu hồi refresh token đơn thuần không vô hiệu JWT; thiết kế kiểm tra phiên ở lần introspection sau commit. Không cam kết hủy request đã qua kiểm tra. Nền tảng Bearer đã kiểm tra phiên; UC04 đã thu hồi phiên và refresh token ngày 2026-11-11. API quản lý phiên UC10–UC12 đã triển khai ngày 2026-11-14; introspection đã triển khai ngày 2026-11-15 theo [hợp đồng](../api/sessions.md#introspect); Gateway chưa triển khai.
