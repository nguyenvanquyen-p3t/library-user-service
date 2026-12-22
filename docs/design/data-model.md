# Mô hình dữ liệu theo migration

Nguồn: [Flyway migrations](../../backend/src/main/resources/db/migration/). Bảng dưới mô tả 7 bảng lõi qua V1–V6. [V7](#user-wallet-schema), [V8](#wallet-topup-storage) và [V9](#membership-purchase-storage) bổ sung 5 bảng ví và thanh toán (tổng **12 bảng nghiệp vụ**). **`UserDB_DEV` đã áp dụng V1–V12.** Mốc xác nhận V6 là 2026-10-25, V7–V9 là 2026-11-30 và [V10–V11 là 2026-12-09](../decisions/confirmed-decisions.md#project-db-v10-v11). [Nền tảng entity/repository hiện có](foundation.md) mô tả phần V1–V6. Tên bảng/cột PostgreSQL dùng dấu nháy kép.

<a id="user-status-v12"></a>

## V12 · Trạng thái xóa mềm

[SQL V12](../../backend/src/main/resources/db/migration/V12__add_deleted_user_status.sql) thay `CK_Users_Status` trong một lệnh ALTER TABLE để nhận `ACTIVE`, `BANNED` và `DELETED`. Giữ 12 bảng, mặc định ACTIVE, unique email/username, FK, index và trigger `UpdatedAt`. Không thêm cột, xóa bản ghi hoặc thay dữ liệu cũ. `UserSessions.RevocationReason` đã chứa được `ACCOUNT_DELETED`. [Điều kiện chuyển trạng thái](../api/internal-integration.md#soft-delete) được kiểm tra trong service. [Đã kiểm tra ngày 22/12/2026](../decisions/confirmed-decisions.md#project-db-v12) trên `UserDB_DEV`, schema `public`. Flyway ghi nhận thành công và PostgreSQL đã xác thực constraint.

## Bảy bảng lõi và các ràng buộc

| Bảng | Cột chính | Ràng buộc và ý nghĩa |
| --- | --- | --- |
| Users | Id; UserName varchar(50); Email varchar(255); PasswordHash varchar(255), nullable; FullName varchar(150); PhoneNumber varchar(20), nullable; Status varchar(20); CreatedAt/UpdatedAt timestamptz | Id integer identity; username/email duy nhất; status ACTIVE hoặc BANNED ở V1, thêm DELETED từ V12, mặc định ACTIVE |
| Roles | Id integer identity; Name varchar(30) | Tên duy nhất; seed READER, LIBRARIAN, ADMIN |
| UserRoles | UserId, RoleId | Khóa chính ghép; quan hệ nhiều–nhiều, FK xóa cascade |
| UserIdentities | Id; UserId; Provider varchar(30); ProviderUserId varchar(255); CreatedAt | Duy nhất (Provider, ProviderUserId) và (UserId, Provider); FK user xóa cascade |
| RefreshTokens | Id; UserId; SessionId UUID; TokenHash varchar(255); ExpiresAt; RevokedAt nullable; CreatedAt; ReplacedByTokenId nullable | Hash duy nhất; SessionId bắt buộc/bất biến từ V6; token thay thế cùng user/phiên, Id lớn hơn, chỉ thay một token cũ; FK user xóa cascade |
| VerificationCodes | Id; Email varchar(255); Purpose varchar(30); CodeHash varchar(255); ExpiresAt; UsedAt nullable; AttemptCount; CreatedAt | Purpose REGISTER/PASSWORD_RESET/SET_PASSWORD; số lần thử không âm; không FK Users vì đăng ký xảy ra trước khi có user |
| UserSessions | Id UUID; UserId; CreatedAt/ExpiresAt/LastSeenAt; RevokedAt nullable; RevocationReason varchar(50), nullable; DeviceName varchar(150), ClientType varchar(20), UserAgent varchar(1024), nullable | V6; chủ sở hữu bắt buộc; client type WEB/ANDROID nếu có; thông tin thiết bị chỉ là metadata |

```mermaid
erDiagram
    Users ||--o{ UserRoles : has
    Roles ||--o{ UserRoles : grants
    Users ||--o{ UserIdentities : links
    Users ||--o{ RefreshTokens : owns
    Users ||--o{ UserSessions : has
    UserSessions ||--o{ RefreshTokens : contains
    RefreshTokens o|--o| RefreshTokens : replaces
```

VerificationCodes liên hệ theo email và purpose ở tầng ứng dụng, không có quan hệ FK trong sơ đồ.

**Cập nhật implementation ngày 2026-11-10:** [login UC02](../features/user-security.md) đã ghi UserSessions/RefreshTokens trong transaction có khóa user; Bearer đã kiểm tra hiệu lực user/phiên. V1–V6 giữ nguyên, không thay database dự án. Ngày 2026-11-11 đã bổ sung rotation UC03 và logout/thu hồi phiên UC04, khóa cùng user và giữ nguyên lịch sử token. Tại mốc UC03–UC04 chưa có API quản lý phiên; ngày 2026-11-14 đã thêm [UC10–UC12](../features/user-sessions.md), không đổi schema. Thời điểm đó chưa có tác vụ dọn phiên và token. Mô tả constraint/schema trong tài liệu không đồng nghĩa các luồng nghiệp vụ còn lại đã được triển khai.

**Bổ sung implementation ngày 2026-11-12:** [UC06](../features/user-profile.md) đã đọc/cập nhật hồ sơ qua repository hiện có; PATCH khóa user và kiểm tra lại phiên. Giữ trigger UpdatedAt, V1–V6 và dữ liệu ngoài hai trường hồ sơ.

## Migration V6 quản lý phiên

**Implementation UC07 ngày 2026-11-13:** [đổi mật khẩu](../features/user-password.md) cập nhật PasswordHash và thu hồi mọi phiên/token còn hiệu lực trong transaction khóa user. Phiên ghi PASSWORD_CHANGED; giữ nguyên lịch sử đã kết thúc, liên kết rotation và LastSeenAt. Giữ nguyên V1–V6; không có migration mới.

**Trạng thái cập nhật ngày 2026-10-25:** chủ dự án xác nhận V6 đã áp dụng vào database dự án. Thông tin này thay trạng thái chưa áp dụng trong bàn giao ngày 2026-10-22; ngày 2026-10-25 là ngày xác nhận, không xác định ngày chạy migration. Đợt cập nhật tài liệu này không truy vấn database hoặc chạy lại migration; xác nhận này không thay thế kết quả kiểm thử constraint/API.

[V6__create_user_sessions.sql](../../backend/src/main/resources/db/migration/V6__create_user_sessions.sql) lấy khóa bảng RefreshTokens và dừng ngay nếu có bất kỳ bản ghi nào, kể cả đã hết hạn/thu hồi. Không tự xóa/thu hồi token, không backfill phiên giả. Phải chạy bằng transaction của Flyway; không chạy từng statement thủ công. Khi triển khai trên môi trường khác, cần kiểm tra trạng thái migration của môi trường đó trước khi chạy.

UserSessions.Id do backend tạo UUID khi triển khai đăng nhập, không tự sinh UUID hoặc TTL trong migration. ExpiresAt phải sau CreatedAt; LastSeenAt và RevokedAt không được trước CreatedAt. Phiên chưa thu hồi phải có RevocationReason NULL; phiên đã thu hồi cần lý do không trống. Lý do là mã nội bộ được backend chọn, không nhận tùy ý từ client; danh sách mã chi tiết chưa bị cố định bằng enum SQL.

Các mã lý do đã có trong bản Word đối chiếu 2026-10-22: UC04 `LOGOUT`, UC05 `PASSWORD_RESET`, UC07 `PASSWORD_CHANGED`, UC09 `PASSWORD_SET`. Giữ các mã này khi triển khai luồng tương ứng. Ngày 2026-11-14 chốt UC11 SESSION_REVOKED, UC12 OTHER_SESSIONS_REVOKED; ngày 2026-11-17 chốt ACCOUNT_BANNED cho khóa tài khoản; không suy ra danh sách enum SQL từ các ví dụ. Thu hồi lặp không ghi đè thời điểm/lý do cũ theo quy tắc UC04/UC11.

RefreshTokens thêm **SessionId UUID NOT NULL**. FK `(SessionId, UserId)` trỏ tới UserSessions bảo đảm chủ sở hữu khớp. FK thay thế `(ReplacedByTokenId, UserId, SessionId)` yêu cầu token mới cùng user và cùng phiên; giữ các ràng buộc tuyến tính từ V4. Trigger không cho thay SessionId của token đã tạo. Xóa token thay thế chỉ bỏ ReplacedByTokenId, giữ nguyên UserId và SessionId của token cũ.

Xóa một session còn refresh token tham chiếu bị FK chặn; thu hồi phải UPDATE phiên/token, không DELETE phiên. Xóa user có cascade theo các FK đã định nghĩa. Có index theo UserId/CreatedAt/Id, ExpiresAt của phiên và SessionId của token. Không có bảng Devices riêng hoặc cột IP trong V6.

Kiểm tra trạng thái user/phiên và thu hồi token khi khóa user thuộc tầng ứng dụng, không phải hành vi tự động của schema. [Nền tảng Bearer](../features/user-security.md), [introspection](../api/sessions.md#introspect) và [PATCH trạng thái](../api/internal-integration.md#cap-nhat-trang-thai-implementation) đã triển khai các kiểm tra/thao tác tương ứng. [Tác vụ dọn phiên và token](requirements.md#session-cleanup) đã triển khai. Cập nhật LastSeenAt theo request vẫn chưa triển khai.

Backend đã áp dụng [thời hạn session/token đã chốt](../decisions/confirmed-decisions.md#session-lifetime) và từ chối dùng token khi phiên hết hiệu lực. Đây là quy tắc ứng dụng, không phải constraint/default TTL trong migration; không cần sửa V6.

**Kết quả kiểm tra lịch sử được bàn giao ngày 2026-10-19**, trên PostgreSQL 18 tạm riêng: V1–V6 chạy thành công khi token rỗng; V6 bị chặn khi còn token và giữ nguyên dữ liệu/schema. Đã kiểm tra FK khác user/phiên, SessionId bắt buộc/bất biến, constraint thời gian/lý do, xóa token thay thế giữ ownership và cascade khi xóa user. Đây là kiểm tra SQL migration, không phải kiểm thử API; database dự án không bị thay đổi trong lần kiểm tra được ghi nhận đó. Repo chưa kèm script/log tái hiện các ca này; đợt tối ưu docs không chạy lại hoặc xác nhận lại kết quả.

## Chuẩn hóa và kiểm tra

GET user nội bộ ngày 2026-11-15 đọc Users/UserRoles/Roles qua repository hiện hữu trong transaction READ_COMMITTED/readOnly; implementation tại [tích hợp nội bộ](../api/internal-integration.md#tra-cứu-user).

V3 đặt các ràng buộc chuẩn hóa username/email, role/provider và dữ liệu hồ sơ. Xem [lưu ý triển khai](#lưu-ý-cho-bước-triển-khai-backend) để chuẩn hóa đúng trước lưu/tra cứu; không dùng constraint thay validation email/password/phone ở ứng dụng.

[Schema JSON chốt ngày 2026-10-25](../api/json-schema.md#validation) quy định validation tầng API, gồm số điện thoại 8–15 chữ số có thể bắt đầu bằng `+`. Cột PhoneNumber vẫn varchar(20), nullable; không sửa migration hoặc coi quy tắc API là constraint đã có trong database. PATCH hồ sơ dùng null để xóa số điện thoại.

ProviderUserId và các hash là dữ liệu nguyên dạng, không lowercase/trim để sửa dữ liệu. PasswordHash NULL dành cho tài khoản chưa có password.

## Token và thời gian

ExpiresAt phải sau CreatedAt. RevokedAt/UsedAt nếu có không được trước CreatedAt. Khi rotation, cập nhật token cũ và tạo token mới cần cùng transaction cùng cơ chế kiểm soát cạnh tranh ở backend; constraint không tự triển khai toàn bộ luồng.

V4 dùng FK ghép và `ON DELETE SET NULL ("ReplacedByTokenId")`, cần PostgreSQL 15 trở lên. Xóa token thay thế chỉ xóa liên kết, không xóa chủ sở hữu token cũ. Không reset sequence để tái dùng Id thấp hơn. Tác vụ dọn phải tuân thủ [retention đã chốt](../decisions/confirmed-decisions.md#refresh-retention), không suy ra lịch dọn từ index hoặc hạn riêng của token.

V5 cập nhật Users.UpdatedAt bằng trigger khi dữ liệu khác thực sự đổi; cập nhật riêng UpdatedAt hoặc cập nhật không đổi dữ liệu giữ timestamp cũ. ORM cần đọc lại nếu response phải chứa timestamp mới do database sinh. Thay đổi UserRoles không trực tiếp cập nhật hàng Users, vì vậy không mặc định coi UpdatedAt là phiên bản quyền.

## Khoảng trống so với nghiệp vụ

Schema hỗ trợ nhiều role và phiên; [giới hạn phạm vi](../decisions/confirmed-decisions.md#phạm-vi) không cho phép tự thêm API role, bảng audit/đăng ký tạm, Redis hoặc JWT blacklist. Quy tắc ứng dụng chưa được schema thực thi tự động.

AttemptCount chỉ có ràng buộc không âm; giới hạn thử mã và rate limit phải nằm trong thiết kế backend. Không có constraint tự chặn token/mã hết hạn khi được sử dụng; ứng dụng phải kiểm tra.

Không sửa migration đã áp dụng trên môi trường dùng chung. Thay đổi schema bằng migration phiên bản tiếp theo và kiểm tra dữ liệu hiện có trước khi áp dụng; không xóa Flyway history để bỏ qua lỗi.

## Lưu ý cho bước triển khai backend

Sau V3, backend cần chuẩn hóa username/email thành chữ thường, tên role và provider thành chữ hoa trước khi lưu và tra cứu; provider Google dùng giá trị `GOOGLE`. Các trường định danh này không rỗng, không có whitespace hoặc control character; username không chứa `@`. FullName được trim, không rỗng hoặc chứa control character, vẫn cho khoảng trắng giữa các từ. Database từ chối giá trị chưa đúng dạng chuẩn. Quy tắc khoảng trắng và ký tự điều khiển dùng các lớp POSIX của PostgreSQL, có phân loại Unicode phụ thuộc locale. Kiểm tra định dạng email và chính sách mật khẩu vẫn thuộc backend; migration không sửa hash hoặc `ProviderUserId` và vẫn cho phép `PasswordHash = NULL` cho tài khoản đăng nhập ngoài.

Với ô đăng nhập chung, backend phân loại dữ liệu có `@` là email, còn lại là username, rồi chuẩn hóa và tra cứu theo trường tương ứng. Cần kiểm tra định dạng email ở backend; ràng buộc database hiện tại không thay thế bước này.

Sau V4, backend cần tạo token mới bằng identity tăng dần và cập nhật đồng thời `RevokedAt`, `ReplacedByTokenId` của token cũ trong cùng transaction, kèm khóa bản ghi hoặc cập nhật có điều kiện để chống hai yêu cầu đổi cùng một token. Không reset sequence xuống thấp hơn các token hiện có hoặc dùng lại token có `Id` nhỏ hơn làm token thay thế. Điều kiện `Id` tăng dần chặn vòng trong chuỗi mà không cần trigger duyệt đệ quy.

Theo [Q15 và P01–P09](../decisions/confirmed-decisions.md#session-cleanup), tính từ khi phiên kết thúc, dọn toàn bộ chuỗi `RefreshTokens` sau 7 ngày và chỉ xóa `UserSessions` sau 30 ngày khi không còn token tham chiếu. Xóa từng token theo `RefreshTokens.ExpiresAt` có thể làm mất liên kết rotation và ảnh hưởng UC03/UC04. [Tác vụ theo lô](requirements.md#session-cleanup) đã triển khai. Giữ nguyên FK và migration V1–V11. [V12](#user-status-v12) chỉ mở rộng trạng thái tài khoản.

<a id="user-wallet-schema"></a>

## Migration V7 và schema lõi Wallet

**Có migration trong repo ngày 2026-11-29; đã áp dụng vào database dự án theo xác nhận ngày 2026-11-30.** [V7__create_user_wallet_schema.sql](../../backend/src/main/resources/db/migration/V7__create_user_wallet_schema.sql) đưa UserDB lên 10 bảng (trước V8–V9). Dữ liệu tiền chỉ dùng VND và lưu `BIGINT` theo đơn vị đồng. [Quyết định schema](../decisions/confirmed-decisions.md#user-wallet-schema-decision)

| Bảng | Cột chính | Ràng buộc và ý nghĩa |
| --- | --- | --- |
| `Users` | Thêm `MembershipTier`, `VipExpiredAt` (`TIMESTAMPTZ`, nullable) | Đợt đầu dùng `FREE` và `VIP`. Mặc định là `FREE` với `VipExpiredAt = NULL`. Quyền lợi VIP yêu cầu `MembershipTier = VIP` và `VipExpiredAt` còn trong tương lai. |
| `Wallets` | `UserId`, `AvailableBalance`, `HeldBalance`, `UpdatedAt` | `UserId` là PK và FK tới `Users.Id`. Hai số dư mặc định `0` và luôn không âm. Hồ sơ sẽ dùng `AvailableBalance` cho số dư khả dụng. |
| `DepositHolds` | `Id`, `UserId`, `BorrowReference`, `OriginalAmount`, `RemainingAmount`, `CreatedAt`, `ClosedAt` | `UserId` tham chiếu ví. `BorrowReference` duy nhất, do Borrow cấp trước khi gọi giữ cọc. `OriginalAmount > 0` và `0 <= RemainingAmount <= OriginalAmount`. `ClosedAt` có giá trị khi và chỉ khi `RemainingAmount = 0`. |
| `WalletTransactions` | `Id`, `UserId`, `DepositHoldId` (nullable), `Type`, `AvailableDelta`, `HeldDelta`, `Source`, `OperationKey`, `CreatedAt` | Trigger từ chối `UPDATE` và `DELETE`. `(Source, OperationKey)` duy nhất. `TOPUP` không có khoản giữ. Ba loại còn lại tham chiếu khoản giữ cùng ví qua FK ghép. Constraint kiểm tra dấu và giá trị hai delta theo `Type`. |

- V7 bổ sung mặc định `FREE` và `NULL` trên `Users`, rồi tạo ví số dư `0` cho user hiện hữu có role `READER`. Trigger `TR_UserRoles_CreateReaderWallet` tạo ví khi gán `READER`, kể cả lúc đăng ký Local UC01 hoặc Google UC08. Gán lại role giữ số dư đang có.
- FK từ ví tới user cho phép xóa cascade ví chưa có khoản giữ hay lịch sử. FK từ khoản giữ và lịch sử tới ví chặn xóa khi đã có bản ghi tham chiếu.
- Các API `HOLD`, `RELEASE` và `DEDUCT` đã triển khai: mỗi thao tác mới khóa dòng `Wallets` và ghi số dư, `UpdatedAt`, khoản giữ liên quan và lịch sử trong cùng transaction. Service duy trì `HeldBalance` bằng tổng `RemainingAmount` của khoản giữ còn mở. `HOLD` chuyển khả dụng sang đang giữ, `RELEASE` chuyển theo chiều ngược lại, `DEDUCT` giảm tiền đang giữ trong giới hạn `RemainingAmount`. Borrow giữ nguyên mã thao tác khi gửi lại. `TOPUP` tăng số dư khả dụng theo luồng nạp tiền đã triển khai ngày 2026-12-07; dùng mã giao dịch thanh toán đã xác nhận để nhận diện lần nạp. [Hợp đồng cọc đã triển khai](../api/user-wallet-deposits.md) · [Thiết kế nạp tiền](../api/user-wallet-topups.md)

**Kiểm tra ngày 2026-11-29.** Flyway áp dụng đủ V1–V7 trên PostgreSQL 18.4 tạm. Lượt Maven cuối đạt 215 test trên `UserDB_test`. Kiểm tra SQL riêng nâng từ V6 có user, phiên và refresh token kiểm chứng backfill đúng role, tạo ví khi gán `READER`, giữ token hiện có và từ chối thao tác trùng, sai chủ ví hoặc sửa lịch sử giao dịch. V7 chưa được áp dụng vào database dự án trong đợt này.

<a id="wallet-topup-storage"></a>

## Migration V8 lưu yêu cầu nạp tiền

**Có migration trong repo và đã áp dụng vào database dự án ngày 2026-11-30.** [V8__create_wallet_top_ups.sql](../../backend/src/main/resources/db/migration/V8__create_wallet_top_ups.sql) tạo bảng `WalletTopUps` rỗng, đưa UserDB lên 11 bảng nghiệp vụ (trước V9). User Service quản lý bảng này. [Luồng nạp đã chốt](../decisions/confirmed-decisions.md#wallet-topup-flow)

| Cột | Kiểu và ràng buộc |
| --- | --- |
| `Id`, `UserId` | `Id` là PK kiểu UUID do User Service cấp và dùng làm `topUpId`. `UserId` là FK tới `Wallets.UserId` và có index. |
| `Amount`, `Status` | `Amount` là `BIGINT` dương, tính theo đồng VND. `Status` mặc định `PENDING` và nhận `PENDING`, `SUCCEEDED`. |
| `PaymentSource`, `PaymentTransactionId` | `PaymentSource` là chuỗi có ít nhất một ký tự khác khoảng trắng. Cặp nguồn và mã giao dịch là duy nhất và tham chiếu tới `(Source, OperationKey)` trong `WalletTransactions`. |
| `CreatedAt`, `CreditedAt` | `TIMESTAMPTZ`. `CreatedAt` mặc định theo database. `PENDING` có mã giao dịch và `CreditedAt` đều rỗng. `SUCCEEDED` có đủ hai trường, với `CreditedAt >= CreatedAt`. |

Khi triển khai nạp tiền, khóa yêu cầu nạp và dòng ví, ghi số dư và giao dịch `TOPUP` rồi đặt yêu cầu thành `SUCCEEDED` trong cùng transaction. FK xác nhận giao dịch đã tồn tại. Service đối chiếu đúng chủ ví, loại `TOPUP` và số tiền trước commit. Nguồn VNPAY Sandbox và trạng thái mới đã [chốt ngày 2026-12-06](../decisions/confirmed-decisions.md#wallet-topup-sandbox-decision), cần [V10](#wallet-topup-v10-design); V8 hiện hữu vẫn chỉ hỗ trợ hai trạng thái như bảng trên.

Kiểm thử ngày 2026-11-30 dùng PostgreSQL 18.4 tạm, gồm Flyway trên database mới và SQL nâng từ V7 có dữ liệu. [Kết quả kiểm thử](../guides/development.md#kết-quả-kiểm-thử-mới-nhất)

<a id="membership-purchase-storage"></a>

## Migration V9 lưu đơn mua và gia hạn VIP

**Có migration trong repo và đã áp dụng vào database dự án ngày 2026-11-30.** [V9__create_membership_purchases.sql](../../backend/src/main/resources/db/migration/V9__create_membership_purchases.sql) tạo bảng `MembershipPurchases` rỗng do User Service quản lý. Từ V9, UserDB có 12 bảng nghiệp vụ.

| Cột | Kiểu và ràng buộc |
| --- | --- |
| `Id`, `UserId` | `Id` là PK kiểu UUID do User Service cấp, dùng làm `purchaseId`. `UserId` là FK tới `Users.Id` và có index. |
| `PackageId` | `TEXT` có ít nhất một ký tự khác khoảng trắng, lưu mã gói từ Admin Service. Đơn mới lưu `VIP`. Giữ mã của đơn cũ khi replay và đọc lịch sử. |
| `Price`, `DurationDays` | `BIGINT` theo đồng VND và `INTEGER` theo số ngày cố định, đều dương. Hai giá trị lấy từ cấu hình gói tại lúc tạo đơn. |
| `Status`, `PaymentSource`, `PaymentTransactionId` | `Status` mặc định `PENDING`, nhận `PENDING` và `SUCCEEDED`. Nguồn và mã giao dịch khi có phải chứa ký tự khác khoảng trắng. Cặp nguồn và mã giao dịch là duy nhất trong bảng. |
| `CreatedAt`, `AppliedAt` | `TIMESTAMPTZ`. `CreatedAt` mặc định theo database. `PENDING` có mã giao dịch và `AppliedAt` đều null. `SUCCEEDED` có đủ hai trường, với `AppliedAt >= CreatedAt`. |

Khi triển khai API mua/gia hạn, User Service khóa đơn rồi khóa user. Đọc lại hạn VIP, cập nhật `Users.MembershipTier` và `Users.VipExpiredAt`, ghi tham chiếu thanh toán và đặt đơn `SUCCEEDED` trong cùng transaction. User Service đối chiếu đúng mục đích thanh toán trước khi áp dụng. [Luồng VIP đã chốt](../decisions/confirmed-decisions.md#membership-purchase-flow) · [Chi tiết VIP còn mở](../decisions/open-decisions.md#membership-purchase-pending)

Kiểm thử ngày 2026-11-30 dùng PostgreSQL 18.4 tạm, gồm Flyway trên database mới và SQL nâng từ V8 có dữ liệu đã commit. [Kết quả kiểm thử](../guides/development.md#kết-quả-kiểm-thử-mới-nhất)

<a id="wallet-topup-v10-design"></a>

## Migration V10 chuẩn bị nạp tiền sandbox

**Có trong repo ngày 2026-12-06. Chủ dự án xác nhận đã áp dụng vào DB dự án ngày 2026-12-09.** [V10__extend_wallet_top_ups_for_sandbox.sql](../../backend/src/main/resources/db/migration/V10__extend_wallet_top_ups_for_sandbox.sql) chỉ ALTER WalletTopUps và thêm index, giữ tổng 12 bảng nghiệp vụ. Ba API nạp đã triển khai ngày 2026-12-07. Kiểm thử trong đợt đó dùng PostgreSQL biệt lập. [Quyết định tạo V10](../decisions/confirmed-decisions.md#wallet-topup-v10-decision)

| Thay đổi V10 | Ràng buộc/hành vi |
| --- | --- |
| IdempotencyKey UUID | NOT NULL, không default. UQ_WalletTopUps_UserId_IdempotencyKey bảo đảm cùng user/key chỉ có một yêu cầu; hai user có thể dùng cùng UUID. |
| ExpiresAt TIMESTAMPTZ | NOT NULL, không default. CK_WalletTopUps_ExpiresAt yêu cầu sau CreatedAt; TTL 15 phút do backend cấp, không tự gia hạn hoặc tính từ thời điểm nhận IPN. |
| PaymentUrl TEXT | NOT NULL, không default. CK_WalletTopUps_PaymentUrl từ chối chuỗi rỗng/trắng. Backend cấp URL và kiểm soát log; DB không xác minh chữ ký/host thanh toán. Giữ URL sau khi yêu cầu kết thúc, response tương ứng vẫn payment null. |
| CK_WalletTopUps_Status | Thay CHECK hai trạng thái của V8 bằng PENDING/SUCCEEDED/FAILED/CANCELLED/EXPIRED. Mô tả V8 ở trên vẫn phản ánh schema tại V8. |
| IDX_WalletTopUps_Pending_ExpiresAt | Index (ExpiresAt, Id) với điều kiện Status = PENDING, hỗ trợ tác vụ hết hạn sau này. Không có scheduler hoặc default TTL trong migration. |

**Điều kiện nâng cấp đã chốt:** trong transaction Flyway, lấy ACCESS EXCLUSIVE trên WalletTopUps, từ chối nếu có bất kỳ bản ghi nào trước khi ALTER. Không tự xóa yêu cầu hoặc backfill key/URL/hạn giả. Các bảng user/ví/cọc/ledger/phiên/token/đơn VIP khác có thể chứa dữ liệu. Nếu bị chặn, dừng và thống nhất phương án chuyển đổi với chủ dự án, không xóa dữ liệu để vượt guard.

CK_WalletTopUps_Credit giữ nguyên: chỉ SUCCEEDED có PaymentTransactionId và CreditedAt, CreditedAt >= CreatedAt. Giữ CHECK amount/nguồn, FK chủ ví và UNIQUE/FK (PaymentSource, PaymentTransactionId) tới ledger. Không dùng cột PaymentTransactionId cho mã giao dịch thất bại. Không thêm CHECK CreditedAt <= ExpiresAt vì ghi có có thể xảy ra sau hạn khi IPN đến muộn hợp lệ.

[WalletTopUpMigrationTests](../../backend/src/test/java/com/library/userservice/wallet/WalletTopUpMigrationTests.java) chạy Flyway thật trên schema riêng của UserDB_test: nâng từ V9 có dữ liệu nghiệp vụ khác, kiểm tra constraint/index mới và constraint V8 còn giữ; hai ca từ chối V10 khi có yêu cầu PENDING hoặc SUCCEEDED, dữ liệu/schema/Flyway history giữ V9. Schema riêng được dọn sau test. [Kết quả thực tế](../guides/development.md#kết-quả-kiểm-thử-mới-nhất)

<a id="membership-purchase-v11-design"></a>

## Migration V11 chuẩn bị mua/gia hạn VIP

**Đã tạo SQL ngày 2026-12-08. Chủ dự án xác nhận đã áp dụng vào DB dự án ngày 2026-12-09.** [V11__extend_membership_purchases_for_sandbox.sql](../../backend/src/main/resources/db/migration/V11__extend_membership_purchases_for_sandbox.sql) mở rộng riêng MembershipPurchases theo [P05](../decisions/confirmed-decisions.md#membership-purchase-contract-decision), giữ 12 bảng nghiệp vụ và không sửa V1–V10. Mô tả V9 phía trên tiếp tục phản ánh schema tại V9; các cột dưới đây có sau khi áp dụng V11 trên môi trường được chọn.

| Thay đổi V11 | Ràng buộc |
| --- | --- |
| IdempotencyKey UUID | NOT NULL, không default; UQ_MembershipPurchases_UserId_IdempotencyKey bảo đảm UNIQUE (UserId, IdempotencyKey). |
| ExpiresAt TIMESTAMPTZ | NOT NULL, không default; CK_MembershipPurchases_ExpiresAt yêu cầu sau CreatedAt. Backend sẽ cấp hạn 15 phút; SQL không cố định TTL. |
| PaymentUrl TEXT | NOT NULL, không default; CK_MembershipPurchases_PaymentUrl từ chối URL rỗng/trắng. Lưu URL để trả lại cùng đơn khi gửi lại. |
| CHECK Status | PENDING, SUCCEEDED, FAILED, CANCELLED, EXPIRED. Giữ ràng buộc PaymentSource/PaymentTransactionId/AppliedAt của V9. |
| IDX_MembershipPurchases_Pending_ExpiresAt | Index (ExpiresAt, Id) với điều kiện Status = PENDING, hỗ trợ tác vụ hết hạn sau này. |

V11 lấy khóa ACCESS EXCLUSIVE trên MembershipPurchases và dừng nếu có bất kỳ bản ghi nào, kể cả SUCCEEDED; không xóa hoặc backfill key/URL/hạn giả. Chạy trong transaction Flyway, không chạy từng statement thủ công. Các bảng khác, kể cả WalletTopUps/phiên/token, được phép có dữ liệu khi đã ở V10. Không đặt AppliedAt <= ExpiresAt vì IPN đến muộn vẫn có thể xác nhận thanh toán trong hạn.

Hợp đồng VIP không thêm bảng hoặc FK thanh toán tới ledger ví: thanh toán VIP tách khỏi số dư ví. UNIQUE thanh toán của V9 chỉ trong một bảng; backend dự kiến dùng khóa nguồn/mã giao dịch chung và kiểm tra cả hai luồng nạp/VIP để chống áp dụng chéo. [Hợp đồng và transaction](../api/user-membership-purchases.md#membership-payment-ipn)

[MembershipPurchaseMigrationTests](../../backend/src/test/java/com/library/userservice/wallet/MembershipPurchaseMigrationTests.java) dùng Flyway thật trên schema riêng của UserDB_test. Kiểm tra nâng từ V10 có dữ liệu nghiệp vụ khác, constraint/index mới, giữ ràng buộc V9 và chấp nhận AppliedAt sau ExpiresAt. Hai ca guard PENDING/SUCCEEDED kiểm tra rollback giữ dữ liệu/schema/Flyway history ở V10. [Kết quả kiểm thử thực tế](../guides/development.md#kết-quả-kiểm-thử-mới-nhất).
