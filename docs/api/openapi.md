# OpenAPI và Swagger UI

Hướng dẫn sử dụng và bảo trì đặc tả OpenAPI 3.0.3 cùng Swagger UI của Library User Service. Xem hiện trạng tại [docs/README.md](../README.md) và lịch sử tại [changelog.md](../changelog.md).

## Đặc tả và trạng thái

Trong [ba GET cho Admin](README.md#admin-reads), `listInternalUsers` đã công bố [danh sách tài khoản](internal-user-management.md) với quyền đích `users:list`. [Hai API thống kê](internal-statistics.md) dùng `getInternalUserStatistics` và `getInternalMembershipRevenueStatistics`, với [quyền đích](internal-integration.md#admin-read-access) tương ứng.

[user-service.yaml](../../backend/src/main/resources/openapi/user-service.yaml) là bản OpenAPI **3.0.3**, phiên bản hợp đồng `0.1.0-design`. File mô tả 34 operation có `x-implementation-status: IMPLEMENTED` theo [bản đồ API](README.md), gồm 20 API V1, ba GET cho Admin, GET lịch sử ví, GET ví nội bộ, PATCH hội viên và các API giữ, hoàn, khấu trừ cọc cùng các API nạp, mua/gia hạn VIP và IPN chung. `x-design-source` giữ liên kết Markdown. Response login/refresh/logout có `Cache-Control: no-store`, gồm cả response lỗi của UC03–UC04. Controller mang `@Hidden` để YAML giữ vai trò nguồn hợp đồng. Kiểm thử trong context ứng dụng kiểm tra số lượng, trạng thái và operation ID.

[OpenApiConfiguration](../../backend/src/main/java/com/library/userservice/config/OpenApiConfiguration.java) đọc YAML từ classpath thành bean `OpenAPI`. springdoc phục vụ hợp đồng dưới dạng JSON, YAML và Swagger UI.

[OpenAPI runtime](../../backend/src/main/resources/openapi/user-service.yaml) là hợp đồng hiện hành cho toàn bộ 34 operation. Hai API VIP và IPN chung triển khai theo [P01–P05](../decisions/confirmed-decisions.md#membership-purchase-contract-decision). [OpenAPI thiết kế Wallet](user-wallet-design.yaml) lưu ảnh chụp hợp đồng trước triển khai. Internal API Key trên các API nội bộ mô tả kiến trúc đích. [Bản đồ Wallet](README.md#user-wallet-design)

32 operation dùng envelope chung. IPN VNPAY dùng JSON riêng với `RspCode` và `Message`. Introspection nhận form `application/x-www-form-urlencoded` và trả JSON riêng theo RFC 7662. Ba response Google phân biệt bằng `oneOf`, hai cờ và `messageCode`, với `required` và `nullable` riêng. Schema request từ chối trường lạ, PATCH hồ sơ cần ít nhất một trường. Các giới hạn username/email/fullName áp dụng **sau chuẩn hóa** và được ghi trong `description`.

## Mở tài liệu

Chạy ứng dụng từ `backend/` theo [hướng dẫn cục bộ](../guides/local-development.md). Khởi động ứng dụng bình thường sẽ kết nối PostgreSQL và chạy Flyway; **V6 yêu cầu RefreshTokens hoàn toàn rỗng**, không xóa/thu hồi token để vượt điều kiện.

```powershell
.\mvnw.cmd spring-boot:run
```

| Địa chỉ mặc định | Nội dung |
| --- | --- |
| `http://localhost:5001/swagger-ui.html` | Chuyển hướng tới Swagger UI |
| `http://localhost:5001/v3/api-docs` | OpenAPI JSON |
| `http://localhost:5001/v3/api-docs.yaml` | OpenAPI YAML |
| `http://localhost:5001/v3/api-docs/swagger-config` | Cấu hình Swagger UI |

Swagger UI tắt `Try it out` bằng `supported-submit-methods: []`, không lưu thông tin Authorize và không gửi đặc tả tới validator bên ngoài. Token trong ví dụ là dữ liệu giả. Hai API UC09 dùng `UserAccessToken` trong trường Authorize.

Tài liệu và tài nguyên `/swagger-ui/**` được phục vụ theo [DocumentationSecurityConfiguration](../../backend/src/main/java/com/library/userservice/config/DocumentationSecurityConfiguration.java). [ApiSecurityConfiguration](../../backend/src/main/java/com/library/userservice/config/ApiSecurityConfiguration.java) áp dụng user Bearer cho các API người dùng cần đăng nhập. Các luồng đăng ký Local, login, refresh, logout, quên/đặt lại mật khẩu và Google có chain riêng để bỏ qua Bearer cũ. Các API nội bộ và IPN áp dụng quy tắc dưới đây.

## Xác thực trong hợp đồng

GET user nội bộ, GET ví nội bộ và ba API cọc mặc định tin tưởng service gọi trên các đường dẫn tương ứng. PATCH trạng thái và PATCH hội viên dùng `X-Admin-Access-Token` để xác minh tài khoản actor `ACTIVE`, phiên hợp lệ và role `ADMIN` hiện tại. Introspection xác minh user token trong form và phiên tương ứng. IPN chung `GET /api/v1/payments/vnpay/ipn` xác minh chữ ký VNPAY trước khi phân luồng nạp ví (`WT`) và mua/gia hạn VIP (`MP`). [Cấu hình bảo mật](../../backend/src/main/java/com/library/userservice/config/ApiSecurityConfiguration.java) · [Hợp đồng IPN](user-membership-purchases.md#membership-payment-ipn)

Theo [Q03/Q11a](../decisions/confirmed-decisions.md#internal-api-key), YAML mô tả **thiết kế đích** cho 11 API nội bộ. Trạng thái `IMPLEMENTED` áp dụng cho nghiệp vụ. Runtime chưa kiểm tra khóa.

| Scheme | Ý nghĩa |
| --- | --- |
| `UserAccessToken` | User JWT RS256 trong Authorization Bearer, theo Q14; user ACTIVE và phiên hợp lệ |
| `InternalApiKey` | Scheme `apiKey` tại header `X-Internal-Api-Key`. [Giới hạn bên gọi theo method và path](internal-integration.md#internal-key-access). `x-required-service-permission` giữ các tên quyền đã có. |
| `AdminAccessToken` | Header `X-Admin-Access-Token` chứa JWT nguyên giá trị, không tiền tố Bearer; runtime vẫn bắt buộc actor ACTIVE, phiên hợp lệ và ADMIN hiện tại. Dùng **đồng thời** `InternalApiKey` trên cả hai PATCH ở bước bảo mật service sau |

Refresh/logout dùng refresh token trong JSON, không yêu cầu access token. Introspection giữ token người dùng trong form và xác thực riêng bên gọi bằng API Key ở thiết kế đích.

[Q09 P01–P05](../decisions/confirmed-decisions.md#internal-key-errors) đã chốt. OpenAPI mô tả phản hồi của User Service, gồm [mã lỗi và challenge cho từng loại xác thực](http-errors.md#internal-key-errors). Khi gọi introspection, Gateway và các service áp dụng [quy tắc P05](sessions.md#introspection-caller-errors) trước khi phản hồi frontend.

## Bảo trì và kiểm tra

YAML duy trì đặc tả có thể đọc bằng máy. [Hợp đồng hiện hành](current-contract.md), [API phiên](sessions.md), [schema JSON](json-schema.md) và [HTTP/lỗi](http-errors.md) giải thích hành vi và dẫn tới quyết định liên quan. Khi triển khai Wallet, chuyển từng thay đổi đã triển khai từ đặc tả thiết kế sang YAML do ứng dụng phục vụ. Cập nhật Markdown và kiểm thử tài liệu theo danh sách operation thực tế.

Chạy riêng kiểm thử hạ tầng tài liệu từ `backend/`:

```powershell
.\mvnw.cmd -Dtest=ApiDocumentationTests test
```

[ApiDocumentationTests](../../backend/src/test/java/com/library/userservice/documentation/ApiDocumentationTests.java) dùng HTTP trên cổng ngẫu nhiên, nạp cấu hình Swagger UI thực tế, bỏ import `.env` và loại auto-configuration datasource/JPA/Flyway. Kiểm tra JSON/YAML, số lượng và security của các operation, schema danh sách tài khoản, lịch sử ví, introspection, tài nguyên UI và cấu hình tắt thực thi. Chạy bộ kiểm thử nghiệp vụ trên database kiểm thử riêng theo [hướng dẫn phát triển](../guides/development.md#kiểm-thử-hiện-có).

Trong lần xây dựng 2026-11-01 đã build bằng Java 25/Maven Wrapper và kiểm tra cấu trúc/tham chiếu đặc tả bằng `openapi-spec-validator`. Công cụ Python phục vụ kiểm tra nằm trong `backend/target/`, không thêm vào dependency ứng dụng. Maven Wrapper có sửa kiểm tra `Target` rỗng của thư mục `.m2` để chạy được trên thư mục thường của Windows.

Phiên bản `springdoc-openapi-starter-webmvc-ui` được ghim tại `springdoc.version` trong [pom.xml](../../backend/pom.xml). Tham khảo [ma trận tương thích springdoc](https://springdoc.org/faq.html), [hướng dẫn starter](https://springdoc.org/getting-started.html) và [các thuộc tính cấu hình](https://springdoc.org/properties.html).
