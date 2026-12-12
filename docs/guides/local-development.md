# Thiết lập môi trường và chạy cục bộ

Hướng dẫn chi tiết cho thành viên phát triển User Service. Xem [README dự án](../../README.md) để bắt đầu nhanh; các lệnh bên dưới dùng PowerShell trên Windows.

## Yêu cầu

- JDK 25, cấu hình `JAVA_HOME` trỏ tới JDK.
- PostgreSQL 15 trở lên đang chạy và tài khoản có quyền tạo bảng, function và trigger trong database đích. V4 sử dụng cú pháp `ON DELETE SET NULL` cho một cột cụ thể của khóa ngoại ghép.
- Kết nối mạng trong lần build đầu để Maven Wrapper tải Maven và các dependency. Không cần cài Maven riêng.

Các lệnh bên dưới dùng PowerShell trên Windows. **Chạy từ thư mục `backend/`** vì ứng dụng đọc `.env` theo thư mục làm việc hiện tại.

```powershell
cd backend
java -version
.\mvnw.cmd -v
```

## Chuẩn bị database

Kết nối PostgreSQL bằng pgAdmin hoặc `psql`, rồi tạo database rỗng:

```sql
CREATE DATABASE "UserDB";
```

Tên `"UserDB"` được đặt trong dấu nháy kép để giữ đúng chữ hoa, khớp URL mẫu. Nếu dùng tài khoản khác tài khoản tạo database, cần cấp quyền thích hợp trước khi khởi động.

Flyway tạo bảng trong database đã tồn tại; migration hiện tại không tạo database.

## Cấu hình môi trường

Tạo `.env` từ file mẫu nếu chưa có:

```powershell
if (-not (Test-Path .env)) {
    Copy-Item .env.example .env
}
```

Sửa `backend/.env` theo môi trường của bạn:

```properties
DB_USERNAME=postgres
DB_URL=jdbc:postgresql://localhost:5432/UserDB
DB_PASSWORD=your_password
```

| Biến | Ý nghĩa | Giá trị mặc định trong ứng dụng |
| --- | --- | --- |
| `DB_URL` | JDBC URL tới database PostgreSQL | `jdbc:postgresql://localhost:5432/UserDB` |
| `DB_USERNAME` | Tài khoản kết nối database | Bắt buộc cung cấp |
| `DB_PASSWORD` | Mật khẩu kết nối database | Bắt buộc cung cấp |

File `.env` được đọc theo định dạng Java properties; dùng cú pháp `KEY=value`, không thêm `export` hoặc dấu nháy bao quanh giá trị. Với giá trị chứa dấu `\`, cần escape thành `\\` theo định dạng properties.

Cũng có thể cung cấp các biến trên bằng biến môi trường của hệ điều hành; chúng được ưu tiên hơn giá trị trong `.env`.

`.gitignore` bỏ qua `.env` và các file `.env.*`, đồng thời cho phép chia sẻ `.env.example`. Chỉ điền giá trị mẫu vào `.env.example`. Quy tắc ignore không loại bỏ file đã được Git theo dõi; trong trường hợp đó cần bỏ theo dõi bằng `git rm --cached backend/.env` từ thư mục gốc dự án.

### Khóa HMAC cho OTP và đăng ký Google

Trong `backend/.env`, dùng hai khóa độc lập, mỗi khóa gồm 32 byte ngẫu nhiên mã hóa Base64. Các instance cùng môi trường dùng chung giá trị của từng khóa. Giữ khóa qua các lần khởi động vì thay khóa sẽ làm mất hiệu lực OTP hoặc `registrationToken` đang lưu hành. Không đưa khóa, App Password, OTP hoặc token vào Git, log hay chat.

Nếu file chỉ có cấu hình DB hoặc các dòng mẫu còn ở dạng chú thích, chạy đoạn sau từ `backend/` để bổ sung khóa còn thiếu. Đoạn lệnh giữ nguyên khóa đã có và dừng nếu gặp dòng khai báo trống. Khi đó, chuyển dòng trống thành chú thích trước khi chạy lại.

```powershell
$path = (Resolve-Path -LiteralPath .env -ErrorAction Stop).Path
$rng = [Security.Cryptography.RandomNumberGenerator]::Create()
try {
    foreach ($name in 'OTP_HMAC_KEY', 'GOOGLE_REGISTRATION_HMAC_KEY') {
        $line = Select-String -LiteralPath $path -Pattern "^\s*$name\s*[=:]"
        if ($line) {
            if ($line.Line -match "^\s*$name\s*[=:]\s*$") { throw "Chưa có giá trị cho $name" }
            continue
        }
        $bytes = [byte[]]::new(32)
        $rng.GetBytes($bytes)
        [IO.File]::AppendAllText($path, "`r`n$name=$([Convert]::ToBase64String($bytes))`r`n")
    }
} finally { $rng.Dispose() }
```

<a id="cau-hinh-otp-smtp"></a>

### Cấu hình OTP và SMTP cho UC01, UC05 và UC09

1. Bật xác minh hai bước cho Gmail dùng gửi OTP. [Tạo App Password](https://myaccount.google.com/apppasswords) riêng cho LibHub local. Nếu mật khẩu đã được chia sẻ, thu hồi và tạo lại theo [hướng dẫn Google](https://support.google.com/accounts/answer/185833?hl=vi).
2. Dùng các dòng SMTP trong [mẫu môi trường](../../backend/.env.example). Điền Gmail gửi thư vào `OTP_MAIL_FROM`, giữ `spring.mail.username=${OTP_MAIL_FROM}` để dùng cùng tài khoản. Điền App Password mới gồm 16 ký tự viết liền vào `spring.mail.password` trên máy.
3. Bật `spring.mail.port=587` và đặt ba thuộc tính `mail.smtp.auth`, `mail.smtp.starttls.enable`, `mail.smtp.starttls.required` trong `spring.mail.properties[...]` thành `true`. Sau khi có đủ thông tin, bỏ dấu `#` ở dòng `spring.mail.host=smtp.gmail.com` rồi khởi động lại. [Gmail SMTP với STARTTLS](https://developers.google.com/workspace/gmail/imap/imap-smtp)

Local giữ timeout kết nối, đọc và ghi mặc định 5.000 ms mỗi loại. Có thể đặt lại bằng `spring.mail.properties[mail.smtp.connectiontimeout]`, `spring.mail.properties[mail.smtp.timeout]` và `spring.mail.properties[mail.smtp.writetimeout]`. Cấu hình các môi trường khác theo [Q06](../decisions/open-decisions.md#q06).

Ứng dụng có thể khởi động khi chưa cấu hình OTP/SMTP. Khi cấp mã cho tài khoản đủ điều kiện, thiếu khóa HMAC hợp lệ, địa chỉ gửi hoặc cấu hình máy chủ thư trả `503 SERVICE_UNAVAILABLE` trước khi lưu OTP. Sau commit, lỗi SMTP hoặc timeout trả 503 ở UC01 và UC09. UC05 vẫn trả 200 với thông báo chung, kể cả khi email không tồn tại. Cấp khóa và thông tin xác thực qua môi trường hoặc `backend/.env` cục bộ. [Triển khai UC05](../features/user-password-reset.md) · [Triển khai UC09](../features/user-password-setup.md)

<a id="cau-hinh-google"></a>

### Đăng nhập Google cho Web và Android (UC08)

1. Chọn project LibHub dành cho phát triển trong [Google Cloud Console](https://console.cloud.google.com/) hoặc tạo nếu chưa có. Trong Google Auth Platform, đặt tên LibHub, email hỗ trợ và liên hệ, chọn External và Testing cho thử nghiệm bằng Gmail. Thêm tài khoản thử nghiệm, chỉ dùng phạm vi nhận dạng `openid`, `email`, `profile`.
2. Trong Clients, tạo hoặc chọn OAuth client loại Web application. Khai báo Authorized JavaScript origins cho `http://localhost` và `http://localhost:<cổng-frontend>` theo cổng Web thực tế. Dùng callback JavaScript nhận `credential` rồi gửi giá trị đó trong trường JSON `idToken` của `POST /api/v1/auth/google` qua proxy cùng origin. [Thiết lập Google Identity Services](https://developers.google.com/identity/gsi/web/guides/get-google-api-clientid)
3. Điền Web Client ID vào `GOOGLE_ALLOWED_CLIENT_IDS`. Dùng cùng giá trị cho `setServerClientId` của [Credential Manager Android](https://developer.android.com/identity/sign-in/credential-manager-siwg-implementation). Trong cùng project, [tạo Android client](https://developers.google.com/workspace/guides/create-credentials#android) với package name và SHA-1 chứng chỉ ký đúng bản build. Từ project Android, chạy `.\gradlew.bat signingReport` để lấy SHA-1 của biến thể cần thử.
4. Nếu Android dùng `azp` khác `aud`, điền Android Client ID đã đăng ký vào `GOOGLE_ALLOWED_PRESENTER_CLIENT_IDS`. Khi chỉ dùng Web với `azp` trùng `aud` hoặc vắng mặt, để trống danh sách presenter. Các danh sách ID phân cách bằng dấu phẩy. Backend cần `GOOGLE_REGISTRATION_HMAC_KEY` riêng cho bước hoàn tất đăng ký. Không đưa OAuth Client Secret hoặc App Password vào các biến Google này. [Cách xác minh UC08](../features/user-google-auth.md#xác-minh-và-cấu-hình)

### Kiểm tra kết nối thật

Khởi động lại từ `backend/` với database thử nghiệm riêng. Chỉ gửi thư tới hộp thư kiểm thử được phép. Dùng SMTP và Google giả lập cho các bài test tự động.

- **SMTP** — Gọi [xin OTP đăng ký](../api/current-contract.md#register-request-code) bằng username và email chưa đăng ký. Kiểm tra `200 REGISTER_CODE_SENT` và thư đến, kể cả thư rác. Hoàn tất UC01 với mã trong vòng 10 phút. Thử UC05 với tài khoản Local đó. Phản hồi 200 của UC05 có thể xuất hiện cả khi SMTP lỗi sau commit, cần kiểm tra hộp thư. Lần cấp đã commit vẫn tính vào hạn mức.
- **Google** — Thử trên từng client với tài khoản thử nghiệm mới. Khi nhận `GOOGLE_REGISTRATION_REQUIRED`, hoàn tất [đăng ký Google](../api/current-contract.md#google-register) rồi đăng nhập lại để kiểm tra `GOOGLE_LOGIN_SUCCESS`. Với tài khoản Google chưa có mật khẩu, thử UC09 và xác nhận phải đăng nhập lại. Thử tự liên kết với tài khoản Local đủ điều kiện riêng biệt.
- **Chẩn đoán** — Với `503`, kiểm tra cấu hình, kết nối SMTP hoặc khả năng tải JWKS. Với `401 GOOGLE_TOKEN_INVALID`, đối chiếu client ID, audience, presenter và hạn token. Giữ nguyên kiểm tra chữ ký và danh sách ID được phép.

## Chạy ứng dụng

Từ `backend/`:

```powershell
.\mvnw.cmd spring-boot:run
```

Ứng dụng dùng tên `user-service`, cổng mặc định `5001`, địa chỉ `http://localhost:5001`. Đã có `POST /api/v1/auth/login`, `/api/v1/auth/refresh` và `/api/v1/auth/logout`, [GET/PATCH hồ sơ UC06](../features/user-profile.md), [đổi mật khẩu UC07](../features/user-password.md) và [quản lý phiên UC10–UC12](../features/user-sessions.md); [introspection](../api/sessions.md#introspect) đã có từ ngày 2026-11-15; [GET user nội bộ](../api/internal-integration.md#tra-cứu-user) đã có cùng ngày; PATCH trạng thái đã có ngày 2026-11-17. [Đăng ký Local UC01](../features/user-registration.md) đã có ngày 2026-11-20. Xem [bản đồ API](../api/README.md).

Ứng dụng cần private key PKCS#8 PEM và public key X.509 PEM hợp lệ; mặc định đọc `.secrets/user-access-private.pem` và `.secrets/user-access-public.pem`. Có thể đặt `USER_ACCESS_PRIVATE_KEY_LOCATION`/`USER_ACCESS_PUBLIC_KEY_LOCATION` bằng vị trí Spring Resource bắt đầu `file:`. Thiếu/hỏng/không khớp khóa thì khởi động thất bại, không tự sinh lại; không đưa PEM vào Git/log. Xem [cấu hình bảo mật](../features/user-security.md#cấu-hình-khóa-và-khởi-động).

Sau khi cấu hình OTP/SMTP, có thể tạo tài khoản ACTIVE qua [đăng ký Local UC01](../features/user-registration.md) rồi đăng nhập. Login cần hash Argon2id đúng định dạng. Bearer kiểm tra user, phiên và role từ database.

Đọc hợp đồng thiết kế tại `http://localhost:5001/swagger-ui.html`; tải OpenAPI từ `/v3/api-docs` hoặc `/v3/api-docs.yaml`. UI tắt `Try it out`. Hướng dẫn và lệnh kiểm thử tài liệu không dùng database tại [OpenAPI/Swagger UI](../api/openapi.md).

Flyway tự áp dụng các migration còn thiếu trong repo (hiện V1–V11). Chủ dự án [xác nhận ngày 2026-12-09](../decisions/confirmed-decisions.md#project-db-v10-v11) rằng DB dự án đã áp dụng V10 và V11. Điều kiện bên dưới áp dụng với DB còn thiếu các migration tương ứng. V10 khóa WalletTopUps và chỉ chạy khi bảng hoàn toàn rỗng; có yêu cầu cũ phải dừng, không tự xóa để vượt guard. V11 đã có SQL mở rộng MembershipPurchases và chỉ chạy khi bảng hoàn toàn rỗng; có bất kỳ đơn nào phải dừng, không xóa/backfill giả. Hibernate dùng `ddl-auto: validate`. **V6 chỉ chạy khi RefreshTokens rỗng**, kể cả các token đã hết hạn hoặc thu hồi. Không tự xóa dữ liệu hoặc Flyway history để vượt điều kiện này. V7 thêm schema ví và khởi tạo ví rỗng cho `READER` hiện hữu. V8 tạo `WalletTopUps` để lưu yêu cầu nạp. V9 tạo `MembershipPurchases` để lưu đơn mua và gia hạn VIP. [Migration V7](../design/data-model.md#user-wallet-schema) · [Migration V8](../design/data-model.md#wallet-topup-storage) · [Migration V9](../design/data-model.md#membership-purchase-storage)

<a id="wallet-topup-sandbox-setup"></a>

## Nạp tiền VNPAY Sandbox — backend đã triển khai

Ngày 2026-12-06 chủ dự án chọn [VNPAY Sandbox/thẻ test NCB](../api/user-wallet-topups.md). Adapter, ba API nạp/IPN và tác vụ hết hạn đã triển khai ngày 2026-12-07; kiểm thử tự động dùng PostgreSQL biệt lập và cấu hình giả lập. Chưa chạy giao dịch sandbox thật.

Ngày 2026-12-07 chốt [P01–P06](../decisions/confirmed-decisions.md#wallet-topup-adapter-decision), gồm tên `VNPAY_TMN_CODE`, `VNPAY_HASH_SECRET`, `VNPAY_RETURN_URL`. Đã có binding và placeholder trong `.env.example`; `VNPAY_HASH_SECRET` là chuỗi secret do cổng cấp, không dùng định dạng Base64 của khóa OTP/Google. Backend chỉ dùng URL thanh toán sandbox; thiết kế cho phép khởi động khi thiếu cấu hình, tạo yêu cầu mới trả 503 trước ghi DB, GET trạng thái vẫn đọc được. Tác vụ hết hạn đã chốt mỗi 60 giây/tối đa 100 yêu cầu/lượt với `FOR UPDATE SKIP LOCKED`, đã có scheduler; test tắt bằng `app.wallet.top-up.expiration-enabled=false` và gọi service trực tiếp.

- Đăng ký merchant tại [VNPAY Sandbox](https://sandbox.vnpayment.vn/devreg), cấp mã merchant và secret qua cấu hình môi trường khi triển khai; không ghi secret vào Git/docs hoặc gửi trong chat.
- Đăng ký URL HTTPS `GET /api/v1/payments/vnpay/ipn` ở merchant. Nếu có Gateway hoặc proxy, cập nhật tuyến sang đường dẫn này cùng đợt triển khai. Sau khi mọi instance chạy bản IPN chung mới mở luồng giao dịch VIP để toàn bộ callback kiểm tra trùng giữa WT và MP.
- Cấu hình Return URL của client; người dùng quay lại rồi GET trạng thái, không tự cộng tiền từ dữ liệu chuyển hướng. Không nhận URL tùy ý từ body tạo nạp. IP khách hàng lấy từ kết nối; khi dùng proxy/tunnel, chuẩn bị cấu hình proxy tin cậy trước demo.
- Chạy với database demo/test riêng. Sandbox ghi số dư vào DB đã cấu hình; không dùng DB production cho tiền demo. Hạn mức mặc định 5.000–5.000.000 VND, hạn 15 phút; hạn mức qua `WALLET_TOP_UP_MIN_AMOUNT`/`WALLET_TOP_UP_MAX_AMOUNT`. SQL V10 đã có guard bảng rỗng, không tự xóa/backfill yêu cầu cũ.
- Sau khi có code/môi trường, thử thẻ NCB công khai và OTP thử theo [luồng demo](../api/user-wallet-topups.md#phạm-vi-và-luồng-demo); không dùng thẻ/tiền thật. Kiểm tra IPN, ledger, số dư và GET sau giao dịch.

Chưa cấp merchant/secret/URL thực tế trong đợt cập nhật docs. Không tạo/thay `.env` hoặc khóa dự án cho bước chuẩn bị này.

Chuẩn bị người theo dõi và đối soát thủ công qua merchant sandbox/DB theo [P05](../api/user-wallet-topups.md#wallet-topup-reconciliation). Giữ V10, chưa lưu lịch sử IPN/`paidAt` trong DB; log không phải kho bằng chứng bền vững. Merchant/URL/DB demo cần trước thử xuyên suốt, không chặn viết kiểm thử tự động với cấu hình giả lập.

## Mua và gia hạn VIP

Đặt `ADMIN_SERVICE_BASE_URL` theo nơi chạy Admin Service. Client gọi API lấy gói với timeout kết nối 2 giây và timeout request 3 giây. Môi trường demo dùng chung merchant, secret và Return URL VNPAY Sandbox với nạp ví. Giao dịch test tự động dùng Admin HTTP giả lập, callback được ký bằng secret test và PostgreSQL riêng.

## Chạy test

Bài test `contextLoads` hiện tải toàn bộ Spring context, bao gồm kết nối database và Flyway. Dự án chưa có profile test hoặc database kiểm thử tự động.

Tạo database riêng cho test để không dùng database phát triển:

```sql
CREATE DATABASE "UserDB_test";
```

Từ `backend/`, chỉ định database kiểm thử cho lần chạy Maven:

```powershell
.\mvnw.cmd "-Dspring.datasource.url=jdbc:postgresql://localhost:5432/UserDB_test" test
```

Lệnh trên sử dụng tài khoản và mật khẩu đã cấu hình. Tài khoản đó cần có quyền tạo bảng trong database kiểm thử. `PersistenceFoundationTests` kiểm tra entity/repository/constraint; `LoginIntegrationTests` kiểm tra HTTP UC02, `RefreshLogoutIntegrationTests` kiểm tra UC03–UC04, `UserProfileIntegrationTests` kiểm tra UC06, `ChangePasswordIntegrationTests` kiểm tra UC07, `UserSessionIntegrationTests` kiểm tra UC10–UC12, commit/rollback và cạnh tranh; các test tích hợp này chỉ bật khi system property chọn rõ `UserDB_test`. Test persistence rollback fixture; test login có commit thật và dọn đúng user fixture bằng ID. Schema Flyway và identity sequence không rollback theo fixture. Test dùng khóa ngẫu nhiên tạm, không đọc private key dự án.

Có thể chạy `.\mvnw.cmd "-Dtest=FoundationTests,ApiDocumentationTests,UserSecurityTests,UserSecurityHttpTests,RefreshLogoutServiceTests,UserProfileServiceTests,UserProfileHttpTests,ChangePasswordServiceTests,ChangePasswordHttpTests,UserSessionServiceTests,UserSessionHttpTests,IntrospectionServiceTests,IntrospectionHttpTests,InternalUserServiceTests,InternalUserHttpTests,InternalUserStatusServiceTests,InternalUserStatusHttpTests" test` từ `backend/` để kiểm tra nền tảng/bảo mật/Swagger mà không dùng `.env` hoặc database. Xem [bảo mật người dùng](../features/user-security.md#kiểm-thử-và-giới-hạn).

## Đóng gói

Sau khi test thành công, đóng gói ứng dụng từ `backend/` mà không chạy lại test:

```powershell
.\mvnw.cmd package -DskipTests
java -jar .\target\user-service-0.0.1-SNAPSHOT.jar
```

Giữ thư mục làm việc là `backend/` khi chạy JAR để ứng dụng tiếp tục đọc đúng `.env`.

## Xử lý lỗi thường gặp

- **Thiếu `DB_USERNAME` hoặc `DB_PASSWORD`:** kiểm tra `.env` nằm trong `backend/`, thư mục chạy là `backend/`, hoặc cung cấp biến môi trường tương ứng. Import `.env` là tùy chọn nên việc thiếu file không tự báo lỗi tại bước đọc cấu hình.
- **Không kết nối được PostgreSQL:** kiểm tra PostgreSQL đang chạy, host/cổng trong `DB_URL`, database đã được tạo và thông tin đăng nhập đúng.
- **Flyway không khởi tạo được schema:** dùng database rỗng cho lần chạy đầu và kiểm tra quyền tạo bảng. Không xóa dữ liệu hoặc lịch sử Flyway để bỏ qua lỗi trên database đang sử dụng.
- **V6 báo RefreshTokens không rỗng:** dừng nâng cấp và thống nhất cách xử lý với chủ dự án; migration không tự xóa/thu hồi token cũ.
- **Cổng `5001` đang được dùng:** dừng tiến trình chiếm cổng hoặc đặt biến môi trường `SERVER_PORT` trước khi khởi động.
