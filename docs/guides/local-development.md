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

<a id="internal-key-setup"></a>

### Cấu hình bắt buộc và bàn giao khóa liên dịch vụ

**Đã triển khai ngày 2026-12-21.** Đặt bốn biến chiều vào ngay cả khi chạy local. Thiếu khóa, khóa sai định dạng hoặc trùng giữa các chiều sẽ làm ứng dụng dừng khởi động. Test tự cấp khóa tạm. Xem [D01–D05](../decisions/confirmed-decisions.md#internal-api-key-runtime) và [quyền theo API](../api/internal-integration.md#internal-key-access).

| Biến | Cách cấu hình |
| --- | --- |
| `GATEWAY_TO_USER_KEY`, `BORROW_TO_USER_KEY`, `BOOK_TO_USER_KEY`, `ADMIN_TO_USER_KEY` | User cấp bốn khóa khác nhau. Gửi cho từng bên đúng một khóa tương ứng. |
| `ADMIN_SERVICE_BASE_URL`, `USER_TO_ADMIN_KEY` | Cấu hình đồng thời khi Admin sẵn sàng phục vụ gói VIP. Dùng URL HTTPS không kèm thông tin đăng nhập, query hoặc fragment và khóa riêng do Admin cấp. Không có URL thì tạo đơn cần lấy gói trả 503. |
| `SERVER_ADDRESS` | Đặt biến môi trường `127.0.0.1` khi triển khai sau proxy nội bộ cùng máy. Cổng backend mặc định là `5001`. |

**Tạo một khóa.** Chạy lại đoạn sau cho từng chiều do User cấp trong PowerShell. Giá trị chỉ được gán vào biến phiên làm việc. Lưu riêng vào kho bí mật hoặc `.env` cục bộ và chuyển đúng giá trị cho bên gọi qua kênh bảo mật. Không đưa vào lịch sử lệnh, ảnh chụp hoặc Git.

```powershell
$rng = [Security.Cryptography.RandomNumberGenerator]::Create()
try {
    $bytes = New-Object byte[] 32
    $rng.GetBytes($bytes)
    $key = [BitConverter]::ToString($bytes).Replace('-', '').ToLowerInvariant()
} finally {
    $rng.Dispose()
}
```

Đoạn lệnh tạo chuỗi Hex chữ thường tương đương `require('crypto').randomBytes(32).toString('hex')` trong Node.js. Dùng đúng 64 ký tự Hex (`0–9`, `a–f`, `A–F`), không thêm `0x`, dấu phân cách hoặc khoảng trắng. Hai khóa chỉ khác hoa thường được coi là trùng.

Gửi nguyên chuỗi đã cấu hình trong đúng một header `X-Internal-Api-Key`, không thêm tiền tố `Bearer`. Quy tắc này cũng áp dụng cho `USER_TO_ADMIN_KEY`. Nếu đã có khóa Hex hợp lệ, giữ nguyên. Các bên còn dùng Base64 cho API Key cần đồng bộ sang Hex và khởi động lại cùng nhau.

**Triển khai tích hợp**
- Cấp khóa và cấu hình bên gọi trước khi chuyển User sang bản bắt buộc xác thực. Không có chế độ bỏ qua khóa. Kiểm tra từng chiều và theo dõi 401, 403, 503. Không ghi khóa hoặc token ở ứng dụng, proxy hay hệ thống theo dõi.
- User giữ riêng Private Key ký JWT. Gateway, Borrow, Book và Admin nhận `user-access-public.pem` chính thức cùng hợp đồng [JWT người dùng](../decisions/confirmed-decisions.md#access-token-key-pair). Nếu Private Key đã bị chia sẻ, thay cặp khóa và đồng bộ Public Key cùng `kid` trước tích hợp.
- Dùng proxy nội bộ kết thúc TLS 1.2 trở lên, chuyển tiếp đến backend trên loopback. Chặn truy cập trực tiếp từ bên ngoài, không công khai các API nội bộ qua Gateway. Với Admin dùng CA riêng, cấu hình truststore của JVM cho CA tin cậy. Giữ kiểm tra chứng thư và hostname. Không chuyển khóa theo redirect.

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

Flyway tự áp dụng migration còn thiếu khi khởi động. Kiểm tra `DB_URL` trước khi chạy. [`UserDB_DEV` đã áp dụng đủ V1–V12](../decisions/confirmed-decisions.md#project-db-v12) tính đến ngày 22/12/2026, không cần chạy lại file SQL.

Để kiểm tra một môi trường khác, chạy hai truy vấn chỉ đọc sau trong schema `public`. Với [V12](../design/data-model.md#user-status-v12), bản ghi Flyway phải có `success = true` và `CK_Users_Status` phải có `convalidated = true` với đủ ba giá trị `ACTIVE`, `BANNED`, `DELETED`.

```sql
SELECT current_database(), version, script, success, installed_on
FROM public.flyway_schema_history
WHERE version = '12';

SELECT convalidated, pg_get_constraintdef(oid)
FROM pg_constraint
WHERE conrelid = 'public."Users"'::regclass AND conname = 'CK_Users_Status';
```

Các điều kiện sau áp dụng khi nâng cấp DB cũ. V10 khóa WalletTopUps và chỉ chạy khi bảng hoàn toàn rỗng; có yêu cầu cũ phải dừng, không tự xóa để vượt guard. V11 đã có SQL mở rộng MembershipPurchases và chỉ chạy khi bảng hoàn toàn rỗng; có bất kỳ đơn nào phải dừng, không xóa/backfill giả. Hibernate dùng `ddl-auto: validate`. **V6 chỉ chạy khi RefreshTokens rỗng**, kể cả các token đã hết hạn hoặc thu hồi. Không tự xóa dữ liệu hoặc Flyway history để vượt điều kiện này. V7 thêm schema ví và khởi tạo ví rỗng cho `READER` hiện hữu. V8 tạo `WalletTopUps` để lưu yêu cầu nạp. V9 tạo `MembershipPurchases` để lưu đơn mua và gia hạn VIP. [Migration V7](../design/data-model.md#user-wallet-schema) · [Migration V8](../design/data-model.md#wallet-topup-storage) · [Migration V9](../design/data-model.md#membership-purchase-storage)

<a id="session-cleanup"></a>

### Dọn phiên và refresh token định kỳ

**Tác vụ mặc định bật và xóa dữ liệu đủ hạn trên DB đang kết nối.** Trước khi chạy backend, kiểm tra đúng DB đích. Nếu cần tạm dừng tác vụ, đặt `app.session.cleanup.enabled=false` trong `backend/.env` và khởi động lại từng instance. Bỏ cấu hình này rồi khởi động lại để dùng lịch mặc định.

Các thuộc tính trong `application.yml` dùng tiền tố `app.session.cleanup`.

| Thuộc tính | Mặc định | Ý nghĩa |
| --- | --- | --- |
| `enabled` | `true` | Bật lịch dọn phiên và token, độc lập với hai tác vụ hết hạn thanh toán |
| `cron` | `0 0 3 * * *` | Chạy hằng ngày lúc 03:00 |
| `zone` | `Asia/Ho_Chi_Minh` | Múi giờ của lịch |
| `batch-size` | `100` | Số phiên mỗi lô, từ 1 đến 100. Giá trị ngoài khoảng này làm ứng dụng dừng khi khởi động. |

Theo [P01–P09](../decisions/confirmed-decisions.md#session-cleanup), tính từ khi phiên kết thúc, tác vụ xóa toàn bộ chuỗi refresh token sau 7 ngày, rồi xóa bản ghi phiên sau 30 ngày nếu không còn token tham chiếu. Nếu ứng dụng dừng lúc 03:00, dữ liệu tồn đọng được xét ở lượt theo lịch tiếp theo.

Theo dõi `SESSION_CLEANUP_COMPLETED` với `deletedRefreshTokens`, `deletedSessions` và `durationMs` cho từng instance. Lượt hoàn tất vẫn có thể bỏ qua dữ liệu đang bị khóa. Khi thấy `SESSION_CLEANUP_FAILED`, kiểm tra giai đoạn `phase`, loại lỗi `type` và tình trạng PostgreSQL. Số liệu chỉ tính các lô đã commit. Lô lỗi rollback, lượt sau tự xét lại dữ liệu còn đủ điều kiện.

<a id="wallet-topup-sandbox-setup"></a>

## Nạp tiền VNPAY Sandbox — backend đã triển khai

Trên máy demo đã điền cấu hình merchant và [kiểm tra IPN qua ngrok](development.md#wallet-topup-verification). Còn thử thanh toán bằng thẻ NCB trên Sandbox. Có thể thử nạp ví độc lập với Admin Service.

### Chuẩn bị máy demo

1. **Kiểm tra `DB_URL` trước khi khởi động.** Chọn PostgreSQL demo riêng đã tạo, ví dụ `jdbc:postgresql://localhost:5432/UserDB_demo`. Flyway tự chạy khi ứng dụng khởi động. Giao dịch Sandbox làm thay đổi số dư trong DB đang kết nối. Xem [điều kiện migration và khóa RSA](#chạy-ứng-dụng).
2. Tạo cấu hình riêng từ [mẫu môi trường](../../backend/.env.example). Điền `VNPAY_TMN_CODE` và `VNPAY_HASH_SECRET` do [VNPAY Sandbox](https://sandbox.vnpayment.vn/devreg) cấp. Giữ nguyên chuỗi secret. Backend đã có sẵn URL thanh toán Sandbox. Khi thiếu cấu hình, ứng dụng vẫn khởi động và đọc được trạng thái đơn cũ, nhưng tạo yêu cầu mới trả 503.
3. Đặt `VNPAY_RETURN_URL` thành URL trang kết quả của client. Nếu chưa có frontend, có thể dùng trang chủ HTTPS của proxy demo như cấu hình cục bộ hiện tại. Trang này chỉ giới thiệu LibHub. Sau khi trình duyệt quay lại, tra cứu bằng API bên dưới. Nếu đổi URL, khởi động lại backend trước khi tạo yêu cầu mới.
4. [Chạy User Service](#chạy-ứng-dụng) từ `backend/` trên cổng `5001`. Chuẩn bị tài khoản thử nghiệm có ví và phiên đăng nhập hợp lệ trên DB demo.

### Demo IPN cục bộ bằng ngrok

Cách demo này cần Node.js, ngrok và hai file [proxy](../../tools/vnpay-demo.cjs) và [trang LibHub](../../tools/libhub.html). Cấu hình [authtoken cho ngrok CLI](https://ngrok.com/docs/gateway/agent/authtokens) trên máy chạy tunnel. Có thể dùng biến môi trường `NGROK_AUTHTOKEN` của tiến trình ngrok. Lệnh bên dưới không tự đọc `backend/.env`.

Mở **hai terminal riêng tại thư mục gốc repo**. Chạy lệnh thứ nhất và kiểm tra `http://127.0.0.1:8080/` hiển thị LibHub trước khi chạy lệnh thứ hai.

```powershell
node tools/vnpay-demo.cjs
```

```powershell
ngrok http http://127.0.0.1:8080 --inspect=false
```

| Địa chỉ | Cách kiểm tra |
| --- | --- |
| Website demo | Dùng URL HTTPS ở dòng `Forwarding`. Mở `GET /` để kiểm tra trang giới thiệu. |
| IPN URL trên merchant | Nối `/api/v1/payments/vnpay/ipn` vào URL HTTPS, ví dụ `https://demo.example.com/api/v1/payments/vnpay/ipn`. Đối chiếu với địa chỉ đã đăng ký. Một đường dẫn chung nhận cả nạp ví và VIP. |
| Kiểm tra đường truyền | Mở IPN bằng GET không có tham số. HTTP 200 kèm `RspCode=97` cho biết backend từ chối request thiếu chữ ký. Nếu nhận 502, kiểm tra backend trên `127.0.0.1:5001`. |

Proxy chỉ phục vụ trang chủ và chuyển tiếp đúng GET IPN, giữ nguyên query có chữ ký. Các đường dẫn và phương thức khác trả 404 tại proxy. Chỉ mở proxy demo cho các đường dẫn nêu trên và giữ cổng `5001` trong mạng riêng. Tùy chọn `--inspect=false` tắt tính năng kiểm tra lưu lượng của ngrok. Proxy thực hiện việc giới hạn đường dẫn. Nếu dùng thêm Gateway hoặc proxy cho API tạo yêu cầu, kiểm tra cấu hình proxy tin cậy để lấy đúng IP khách hàng.

**Chuyển máy demo**

1. Đợi xử lý xong các đơn đang chờ trên DB cũ. Dừng ngrok bằng `Ctrl+C` trước khi dừng proxy. Đơn tạo trên DB cũ không tự chuyển sang DB mới.
2. Trên máy mới, chuẩn bị cấu hình và khóa riêng. Nếu tài khoản cho phép, tạo token riêng cho máy mới tại [Authtokens](https://dashboard.ngrok.com/authtokens), đặt tên dễ nhận biết và giới hạn quyền mở đúng tên miền bằng [quy tắc `bind`](https://ngrok.com/docs/gateway/agent/authtokens). Không gửi nguyên `.env`, khóa riêng RSA hay token lên Git hoặc nhóm chat.
3. Khởi động các thành phần như trên và đối chiếu `Forwarding`. [Tên miền miễn phí gắn với tài khoản ngrok](https://ngrok.com/docs/pricing-limits/free-plan-limits). Nếu tên miền thay đổi, cập nhật IPN URL phía merchant và Return URL nếu cùng dùng tên miền cũ.
4. Sau demo, dừng tunnel. Khi không còn cần quyền truy cập, xóa đúng token đã cấp riêng cho máy đó trong Authtokens. Việc này không thu hồi khóa VNPAY.

<a id="wallet-topup-demo-check"></a>

### Kiểm tra nạp tiền bằng thẻ NCB

**Chỉ dùng thẻ thử nghiệm trên Sandbox và DB demo riêng.** Gọi các API người dùng trực tiếp ở `http://127.0.0.1:5001` với Bearer token. Cổng `8080` chỉ dành cho trang giới thiệu và IPN.

1. Ghi nhận hai số dư từ [GET hồ sơ](../api/user-wallet-reads.md#wallet-profile-get) và [lịch sử ví](../api/user-wallet-reads.md#wallet-transactions-get) trước khi nạp.
2. Gửi [POST /api/v1/users/me/wallet/top-ups](../api/user-wallet-topups.md#wallet-topup-create) với JSON `{"amount":"50000"}` và header `Idempotency-Key` là UUID mới. Lưu `data.topUpId`. Nếu mất phản hồi, gửi lại cùng key và số tiền. Hạn mức mặc định 5.000–5.000.000 đồng, cấu hình qua `WALLET_TOP_UP_MIN_AMOUNT` và `WALLET_TOP_UP_MAX_AMOUNT`.
3. Mở `data.payment.paymentUrl` trong vòng 15 phút và dùng [thẻ NCB thử nghiệm](../api/user-wallet-topups.md#phạm-vi-và-luồng-demo). Giữ backend, proxy và ngrok chạy để nhận IPN.
4. Tra [GET /api/v1/users/me/wallet/top-ups/{topUpId}](../api/user-wallet-topups.md#wallet-topup-get) bằng ID đã lưu. Nếu còn `PENDING`, kiểm tra lại vì IPN có thể đến sau trình duyệt. Với giao dịch thành công, xác nhận `SUCCEEDED`, có `creditedAt`, số dư khả dụng tăng 50.000 đồng, số dư đang giữ không đổi và lịch sử có đúng một giao dịch `TOPUP` tương ứng.
5. Nếu cổng báo thành công nhưng ví chưa được ghi có, đối chiếu mã yêu cầu trên merchant và DB theo [quy trình đối soát thủ công](../api/user-wallet-topups.md#wallet-topup-reconciliation). Không tự cộng tiền hoặc tạo đơn khác để thử lại khi chưa rõ kết quả. Không lưu chữ ký, query gốc hoặc URL thanh toán đầy đủ vào báo cáo.

## Mua và gia hạn VIP

Đặt URL HTTPS và khóa theo [hướng dẫn phía trên](#internal-key-setup). Đơn mới gửi `{"packageId":"VIP"}`. Đặt `ADMIN_SERVICE_BASE_URL` là địa chỉ HTTPS của Admin, không kèm đường dẫn API. Client gọi `GET /api/v1/admin/packages/VIP` với timeout kết nối 2 giây và timeout request 3 giây. Môi trường demo dùng chung merchant, secret và Return URL VNPAY Sandbox với nạp ví. Giao dịch test tự động dùng Admin HTTPS giả lập với chứng thư tạm, callback được ký bằng secret test và PostgreSQL riêng.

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
