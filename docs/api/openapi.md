# OpenAPI và Swagger UI

Hướng dẫn sử dụng và bảo trì đặc tả OpenAPI 3.0.3 cùng Swagger UI của Library User Service. Xem hiện trạng tại [docs/README.md](../README.md) và lịch sử tại [changelog.md](../changelog.md).

## Đặc tả và trạng thái

[user-service.yaml](../../backend/src/main/resources/openapi/user-service.yaml) là bản OpenAPI **3.0.3**, phiên bản hợp đồng `0.1.0-design`. File mô tả 29 operation có `x-implementation-status: IMPLEMENTED` theo [bản đồ API](README.md), gồm 20 API V1, GET lịch sử ví, GET ví Admin, PATCH hội viên và các API giữ, hoàn, khấu trừ cọc cùng ba API nạp VNPAY Sandbox. `x-design-source` giữ liên kết Markdown. Response login/refresh/logout có `Cache-Control: no-store`, gồm cả response lỗi của UC03–UC04. Controller mang `@Hidden` để YAML giữ vai trò nguồn hợp đồng. Kiểm thử trong context ứng dụng kiểm tra số lượng, trạng thái và operation ID.

[OpenApiConfiguration](../../backend/src/main/java/com/library/userservice/config/OpenApiConfiguration.java) đọc YAML từ classpath thành bean `OpenAPI`. springdoc phục vụ hợp đồng dưới dạng JSON, YAML và Swagger UI.

[OpenAPI runtime](../../backend/src/main/resources/openapi/user-service.yaml) mô tả GET lịch sử ví, GET ví Admin, PATCH hội viên, các API giữ, hoàn, khấu trừ cọc cùng hai phần mở rộng GET hồ sơ, GET user nội bộ. [OpenAPI thiết kế Wallet](user-wallet-design.yaml) có **3 operation `DESIGN_ONLY`**: hai API VIP mới và IPN VNPAY chung thay đường dẫn endpoint nạp ví, theo [P01–P05 chốt ngày 2026-12-08](../decisions/confirmed-decisions.md#membership-purchase-contract-decision). Theo [điều chỉnh IPN](../decisions/confirmed-decisions.md#vnpay-single-ipn-decision), thiết kế đích giữ 31 API: hợp 29 runtime và 3 design rồi loại endpoint cũ được thay thế. Không cộng cơ học thành 32, không giữ alias cũ. Runtime vẫn 29 operation với đường dẫn cũ, V11 đã có SQL/kiểm thử migration, chưa áp dụng DB dự án hoặc triển khai API VIP. Ba API nạp theo [hợp đồng demo VNPAY Sandbox](user-wallet-topups.md); ba API nạp đã chuyển sang runtime ngày 2026-12-07, tổng 29 operation, không thêm hoặc sửa migration. Service JWT trên các API nội bộ mô tả kiến trúc đích. [Bản đồ Wallet](README.md#user-wallet-design)

27 operation dùng envelope; IPN VNPAY dùng JSON RspCode/Message riêng. Introspection dùng form `application/x-www-form-urlencoded` và JSON riêng. Ba response Google phân biệt bằng `oneOf`, hai cờ và `messageCode`, với `required` và `nullable` riêng. Schema request từ chối trường lạ, PATCH hồ sơ cần ít nhất một trường. Các giới hạn username/email/fullName áp dụng **sau chuẩn hóa** và được ghi trong `description`.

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

[DocumentationSecurityConfiguration](../../backend/src/main/java/com/library/userservice/config/DocumentationSecurityConfiguration.java) cho phép GET tài liệu và tài nguyên `/swagger-ui/**`. ApiSecurityConfiguration mở chính xác hai path đăng ký Local, hai path UC05, hai path UC08 và các path login/refresh/logout (mọi method, bỏ qua Bearer cũ) và bảo vệ các request còn lại bằng user Bearer. Runtime stateless, đã tắt Basic/form login/logout mặc định/CSRF và default user; không mở công khai `/api/v1/**`. Introspection đã có chain riêng mặc định tin tưởng service ngày 2026-11-15; GET user nội bộ đã có chain riêng mặc định tin tưởng service, PATCH trạng thái đã triển khai ngày 2026-11-17; xem [security hiện hành](../features/user-security.md).

## Xác thực trong hợp đồng

Giai đoạn chức năng mặc định tin tưởng service gọi. GET user nội bộ, GET ví Admin và các POST giữ, hoàn, khấu trừ cọc áp dụng quy tắc này trên đúng path. PATCH trạng thái xác minh actor qua `X-Admin-Access-Token`. Introspection xác minh user token cùng phiên. YAML mô tả scheme, quyền và lỗi Service JWT của kiến trúc đích. Khi triển khai xác thực service, PATCH trạng thái sẽ yêu cầu đồng thời `ServiceJwt` và `AdminAccessToken`. [Quyết định hoãn xác thực service](../decisions/confirmed-decisions.md#deferred-service-auth)

| Scheme | Ý nghĩa |
| --- | --- |
| `UserAccessToken` | User JWT RS256 trong Authorization Bearer, theo Q14; user ACTIVE và phiên hợp lệ |
| `ServiceJwt` | Service JWT riêng cho Admin/Borrow/Gateway; quyền của từng operation ghi tại `x-required-service-permission` |
| `AdminAccessToken` | Header `X-Admin-Access-Token` chứa JWT nguyên giá trị, không tiền tố Bearer; runtime vẫn bắt buộc actor ACTIVE, phiên hợp lệ và ADMIN hiện tại. Dùng **đồng thời** ServiceJwt ở bước bảo mật service sau |

Refresh/logout dùng refresh token trong JSON, không yêu cầu user access token. Hợp đồng đích introspection dùng Service JWT ở Authorization và user access token ở trường form `token`; runtime ngày 2026-11-15 chỉ xác minh user token trong form, chưa xác thực service; không dùng chung hai danh tính. Các quyền service đã chốt không được mô hình hóa thành OAuth2 scopes vì dự án chưa chọn OAuth2 flow hoặc claim quyền.

Cấu hình Service JWT **PENDING DECISION Q03/Q11a**: thuật toán, issuer/audience/subject, TTL, tập claim/cách biểu diễn quyền và khóa, cùng bên phát token Gateway. OpenAPI không điền các giá trị mẫu thành quyết định. [Sổ câu hỏi](../decisions/open-decisions.md) tiếp tục duy trì các mục mở; không cần chốt chúng chỉ để hiển thị hợp đồng.

## Bảo trì và kiểm tra

YAML duy trì đặc tả có thể đọc bằng máy. [Hợp đồng hiện hành](current-contract.md), [API phiên](sessions.md), [schema JSON](json-schema.md) và [HTTP/lỗi](http-errors.md) giải thích hành vi và dẫn tới quyết định liên quan. Khi triển khai Wallet, chuyển từng thay đổi đã triển khai từ đặc tả thiết kế sang YAML do ứng dụng phục vụ. Cập nhật Markdown và kiểm thử tài liệu theo danh sách operation thực tế.

Chạy riêng kiểm thử hạ tầng tài liệu từ `backend/`:

```powershell
.\mvnw.cmd -Dtest=ApiDocumentationTests test
```

[ApiDocumentationTests](../../backend/src/test/java/com/library/userservice/documentation/ApiDocumentationTests.java) dùng HTTP trên cổng ngẫu nhiên, nạp cấu hình Swagger UI thực tế, bỏ import `.env` và loại auto-configuration datasource/JPA/Flyway. Kiểm tra JSON/YAML, số lượng và security của các operation, schema lịch sử ví, introspection, tài nguyên UI và cấu hình tắt thực thi. Chạy bộ kiểm thử nghiệp vụ trên database kiểm thử riêng theo [hướng dẫn phát triển](../guides/development.md#kiểm-thử-hiện-có).

Trong lần xây dựng 2026-11-01 đã build bằng Java 25/Maven Wrapper và kiểm tra cấu trúc/tham chiếu đặc tả bằng `openapi-spec-validator`. Công cụ Python phục vụ kiểm tra nằm trong `backend/target/`, không thêm vào dependency ứng dụng. Maven Wrapper có sửa kiểm tra `Target` rỗng của thư mục `.m2` để chạy được trên thư mục thường của Windows.

Phiên bản `springdoc-openapi-starter-webmvc-ui` được ghim tại `springdoc.version` trong [pom.xml](../../backend/pom.xml). Tham khảo [ma trận tương thích springdoc](https://springdoc.org/faq.html), [hướng dẫn starter](https://springdoc.org/getting-started.html) và [các thuộc tính cấu hình](https://springdoc.org/properties.html).
