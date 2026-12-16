# Quyết định còn mở

Danh mục các câu hỏi nghiệp vụ và kỹ thuật còn mở cho V1, Wallet và tích hợp Admin. Runtime có 32 API, gồm [danh sách tài khoản](../api/internal-user-management.md). [Ba GET nội bộ cho Admin](confirmed-decisions.md#admin-read-apis) đã chốt thiết kế ngày 2026-12-14. Flyway V1–V11 đã áp dụng vào DB dự án theo xác nhận của chủ dự án, với 12 bảng nghiệp vụ. Xem [tổng quan](../README.md), [OpenAPI](../api/openapi.md) và [changelog](../changelog.md).

## Các phần đã chốt

Các mốc bên dưới ghi hiện trạng tại thời điểm xác nhận. Tiến độ hiện hành của VIP, IPN và V10–V11 được ghi tại [tổng quan dự án](../README.md) và [changelog](../changelog.md#moc-trien-khai).

**2026-12-08 — triển khai V11 tiếp theo:** chủ dự án yêu cầu [tạo V11 theo thiết kế](confirmed-decisions.md#membership-purchase-v11-implementation). Đã có SQL/kiểm thử migration trên PostgreSQL biệt lập, chưa áp dụng DB dự án hoặc triển khai API VIP/IPN chung.

**2026-12-08 — điều chỉnh tiếp:** chủ dự án yêu cầu [thay endpoint IPN cũ bằng endpoint chung](confirmed-decisions.md#vnpay-single-ipn-decision), không giữ alias và không tăng tổng API. Thiết kế đích 31 API; runtime vẫn 29 operation với path cũ. Mốc chấp nhận 32 API phía dưới giữ làm lịch sử trước điều chỉnh. Chưa code hoặc thay cấu hình merchant.

**2026-12-08:** chủ dự án chấp nhận [P01–P05 VIP](confirmed-decisions.md#membership-purchase-contract-decision): hợp đồng lấy gói Admin, VNPAY Sandbox/IPN chung, schema/mã hai API VIP, vòng đời/ngoại lệ và phạm vi V11. Những lựa chọn này không còn PENDING DECISION. Chỉ đồng bộ docs/OpenAPI thiết kế; 29/32 API IMPLEMENTED, 3 DESIGN_ONLY, V11 chưa có SQL hoặc áp dụng DB. Phối hợp triển khai Admin và môi trường vẫn cần trước thử xuyên suốt.

**2026-12-07 — triển khai tiếp:** sau bước chốt P01–P06, chủ dự án yêu cầu triển khai kế hoạch; ba API nạp và tác vụ hết hạn đã có code/kiểm thử, runtime 29/31 API. Bổ sung EXPIRED nhận thất bại/hủy hợp lệ giữ trạng thái và trả 00. [Quyết định triển khai](confirmed-decisions.md#wallet-topup-implementation). Merchant/URL/DB demo vẫn cần trước thử sandbox thật.

**2026-12-07:** chủ dự án chấp nhận [P01–P06 cho adapter/IPN nạp tiền](confirmed-decisions.md#wallet-topup-adapter-decision), gồm cách ký/tham chiếu, bằng chứng `vnp_PayDate`, mapping kết quả/`RspCode`, cấu hình và tác vụ hết hạn. Chấp nhận đối soát thủ công, chưa thêm bảng/cột lưu lịch sử IPN/`paidAt` và giới hạn log không bền vững. Các lựa chọn này không còn mở; ba API nạp vẫn `DESIGN_ONLY`, V10 chưa áp dụng DB dự án.

**2026-12-06:** chủ dự án chấp nhận [D01–D12 cho nạp tiền demo](confirmed-decisions.md#wallet-topup-sandbox-decision): VNPAY Sandbox, thẻ test NCB, hạn mức/key tạo yêu cầu/trạng thái/IPN và phạm vi V10. Tổng thiết kế 31 API, runtime vẫn 26 IMPLEMENTED; V10 sau đó đã được duyệt cấu trúc cụ thể và có SQL theo [xác nhận tiếp theo](confirmed-decisions.md#wallet-topup-v10-decision), chưa áp dụng DB dự án; ba API nạp chưa triển khai. Phần môi trường và chi tiết kỹ thuật còn lại được tách bên dưới, không mở lại các lựa chọn đã chốt.

**Bổ sung ngày 2026-11-14:** [UC10–UC12](confirmed-decisions.md#user-sessions-uc10-uc12) đã chốt/triển khai: `SESSION_REVOKED` cho UC11, `OTHER_SESSIONS_REVOKED` cho UC12; giữ `LastSeenAt` hiện tại trong đợt này. UC10 dùng snapshot chỉ đọc; UC11/UC12 kiểm tra lại phiên gọi dưới khóa user.

**Bổ sung ngày 2026-11-13:** [UC07](confirmed-decisions.md#user-password-uc07) đã chốt/triển khai: chỉ thu hồi phiên/token chưa thu hồi và chưa hết hạn, giữ nguyên lịch sử đã kết thúc; kiểm tra lại user/phiên dưới khóa. Không còn câu hỏi bắt buộc cho UC07; các mục PENDING DECISION khác giữ nguyên.

**Bổ sung ngày 2026-11-12:** [UC06](confirmed-decisions.md#user-profile-uc06) chốt kiểm tra lại user/phiên sau khóa cho PATCH và đã triển khai. Các mục PENDING DECISION ngoài UC06 bên dưới giữ nguyên.

**Bổ sung ngày 2026-11-11:** [UC03–UC04 và ưu tiên lỗi refresh](confirmed-decisions.md#refresh-logout-uc03-uc04) đã chốt/triển khai. Giữ nguyên LastSeenAt trong hai UC này; chính sách cập nhật chung vẫn mở. Không mở lại Q03/Q11a.

**Cập nhật triển khai ngày 2026-11-10:** [nền tảng bảo mật/login UC02](confirmed-decisions.md#user-security-uc02) đã được duyệt và triển khai, gồm Argon2id, typ at+jwt, JWT không roles, dung sai JWT 30 giây và 401 SESSION_INACTIVE cho user Bearer BANNED. Q14 đã có runtime user JWT; các mục còn mở bên dưới không đổi, không tự mở lại xác nhận cũ.

| ID | Tra cứu quyết định hiện hành |
| --- | --- |
| Q01 | [Vòng đời tài khoản, khóa và mở khóa](confirmed-decisions.md#account-lifecycle) |
| Q02 | [Phạm vi role](confirmed-decisions.md#roles); cơ chế quản lý role dành cho phiên bản mở rộng |
| <a id="q03"></a>Q03/Q04 | [Token người dùng và introspection kiểm tra phiên](confirmed-decisions.md#user-tokens); [Service JWT/quyền và actor Admin](confirmed-decisions.md#internal-service-auth) chốt ngày 2026-10-31. Cấu hình JWT còn mở bên dưới |
| <a id="q06"></a>Q06 (hành vi) | [SMTP sau commit, lỗi gửi/retry và giới hạn gửi](confirmed-decisions.md#otp-email-delivery), chốt ngày 2026-10-31; chỉ còn lựa chọn/cấu hình môi trường bên dưới |
| Q05 | [OTP và mật khẩu](confirmed-decisions.md#otp-password-policy), [thời hạn phiên](confirmed-decisions.md#session-lifetime), [registrationToken](confirmed-decisions.md#google-registration-ttl) |
| Q07 | [Tự liên kết Google](confirmed-decisions.md#google-linking), danh sách client ID lấy từ cấu hình triển khai |
| Q08 | [OTP REGISTER gắn email/purpose](confirmed-decisions.md#register-otp-binding), [chống đăng ký Google lặp](confirmed-decisions.md#google-replay) |
| Q09 (một phần) | [Schema JSON](confirmed-decisions.md#json-schema-contract), [schema response](confirmed-decisions.md#response-schema-contract) và [HTTP/lỗi](confirmed-decisions.md#http-error-contract), chốt ngày 2026-10-25; [ba API phiên](confirmed-decisions.md#session-response-contract), [danh mục mã phản hồi](confirmed-decisions.md#response-code-contract) và [introspection](confirmed-decisions.md#introspection-contract) chốt ngày 2026-10-26; [lỗi tích hợp và thứ tự kiểm tra API nội bộ](confirmed-decisions.md#integration-error-contract) chốt ngày 2026-10-31. Phần còn mở ở bảng bên dưới |
| <a id="q10"></a>Q10 | [Gửi lại trạng thái đích, tuần tự hóa, đối soát timeout, audit và cấm khóa ADMIN](confirmed-decisions.md#admin-status-contract), chốt ngày 2026-10-31 |
| Q11/Q12 | [Phạm vi đã chốt](confirmed-decisions.md#phạm-vi): Gateway dùng Service JWT, V6 chỉ chạy khi RefreshTokens rỗng |
| <a id="q14"></a>Q14 | [Nguồn roles của introspection](confirmed-decisions.md#introspection-contract) từ database chốt ngày 2026-10-26; [cặp khóa và cấu hình user access token](confirmed-decisions.md#access-token-key-pair) chốt ngày 2026-10-31: iss urn:library:user-service dùng chung, aud ["library-api"], kid user-access-v1, file khóa trong backend/.secrets/, cấp/phân phối/thay khóa có kiểm soát. User JWT/login UC02 đã triển khai ngày 2026-11-10; introspection đã triển khai ngày 2026-11-15, Service JWT vẫn hoãn |
| <a id="q13"></a>Q13 | [Xác minh OTP khi reset/thiết lập mật khẩu](confirmed-decisions.md#password-otp-flow), chốt ngày 2026-10-25: gửi OTP cùng mật khẩu trong request hoàn tất, không thêm API xác minh riêng |
| <a id="q15"></a>Q15 | [Dọn phiên và refresh token định kỳ](confirmed-decisions.md#session-cleanup), chốt P01–P09 ngày 2026-12-12. Từ khi phiên kết thúc, giữ token 7 ngày và phiên 30 ngày. [Đã triển khai tác vụ](../design/requirements.md#session-cleanup). |

UC03 reuse, UC04 logout và retention đã chốt: đọc [reuse](confirmed-decisions.md#refresh-reuse), [logout](confirmed-decisions.md#logout), [lưu giữ refresh token](confirmed-decisions.md#refresh-retention). Q04 không còn mở về lựa chọn introspection hoặc không cache active ở giai đoạn đầu; chưa triển khai không đồng nghĩa chưa chọn cơ chế.

## PENDING DECISION trong V1

Mỗi hàng nêu phần cần chốt trước khi triển khai hoặc tích hợp phần bị ảnh hưởng. Không cần giải quyết toàn bộ bảng để sửa docs; không tự bổ sung endpoint hoặc schema để lấp khoảng trống.

**Cập nhật ngày 2026-11-10:** theo [quyết định của chủ dự án](confirmed-decisions.md#deferred-service-auth), Q03/Q11a vẫn PENDING DECISION nhưng chỉ cần chốt trước bước bổ sung Service JWT **sau khi hoàn tất tất cả chức năng**. Các service mặc định tin tưởng nhau trong giai đoạn code chức năng; hai API nội bộ và introspection không bị chặn bởi cấu hình Service JWT chưa chốt. Xác thực user/phiên và actor ADMIN vẫn áp dụng. Các quyết định còn mở khác vẫn cần được xử lý trước phần chức năng bị ảnh hưởng.

| ID | Phần còn cần xác nhận | UC/API bị ảnh hưởng và thời điểm cần chốt |
| --- | --- | --- |
| Q03 (cấu hình JWT) | Thuật toán, issuer/audience/subject, TTL, tập claim và phân phối/rotation khóa Service JWT Admin/Borrow | Chốt trước bước bổ sung xác thực service sau khi hoàn tất chức năng; không chặn hai API nội bộ trong giai đoạn mặc định tin tưởng service. Service JWT/quyền vẫn là thiết kế đích; X-Admin-Access-Token vẫn bắt buộc cho actor trong giai đoạn chức năng |
| Q06 (môi trường) | Local đã xác thực Gmail SMTP và nhận OTP đăng ký UC01. Còn chốt cấu hình riêng cho các môi trường khác. | UC01, UC05 và UC09 dùng chung adapter SMTP. [Cấu hình OTP/SMTP](../guides/local-development.md#cau-hinh-otp-smtp) |
| <a id="q07"></a>Q07 (môi trường) | Đã dùng Web Client ID để đăng nhập Google trên trang thử local. Còn xác nhận origin của frontend chính thức, package và SHA-1 Android, cấp Android Client ID cho presenter khi cần. | UC08 cần thử trên frontend chính thức và Android. [Kết quả local](../guides/development.md#gmail-google-local) · [Cấu hình Google](../guides/local-development.md#cau-hinh-google) |
| <a id="q09"></a>Q09 | Tình huống/mã/chi tiết ngoài danh mục đã xác nhận | Áp dụng [schema JSON](../api/json-schema.md), [API phiên/introspection](../api/sessions.md) và [HTTP/lỗi](../api/http-errors.md), gồm hai mã SERVICE_TOKEN_INVALID/ADMIN_ACTOR_INVALID và thứ tự kiểm tra API nội bộ đã chốt ngày 2026-10-31. Không mở lại hành vi SMTP/quản trị đã chốt; cấu hình JWT vẫn mở |
| <a id="q11a"></a>Q11a | Bên phát Service JWT Gateway, thuật toán, issuer/audience/subject, TTL, tập claim và phân phối/rotation khóa | Chốt trước bước bổ sung xác thực service sau khi hoàn tất chức năng; không chặn triển khai introspection kiểm tra user token/phiên. Quyền tokens:introspect vẫn là thiết kế đích, chưa thực thi trong giai đoạn tin tưởng service. Không suy ra thuật toán từ RS256 của user token |

Q13–Q15 được tập hợp khi bàn giao docs ngày 2026-10-22 và đều đã chốt. Mã lý do khóa đã chốt ACCOUNT_BANNED ngày 2026-11-17. Chính sách cập nhật LastSeenAt chung vẫn cần thống nhất khi hoàn thiện thiết kế tương ứng. Xem [schema](../design/data-model.md#migration-v6-quản-lý-phiên) và [API phiên](../api/sessions.md#danh-sách-phiên-của-chính-mình), không tự coi ví dụ là enum SQL hoặc cấu hình đã chốt.

Không coi RS256/TTL 5 phút, bảng định danh issuer/audience/subject mẫu, kid hoặc phương án public key/JWKS/rotation dành cho Service JWT trong đề xuất là đã xác nhận. Việc giữ Q03/Q11a mở không ảnh hưởng cấu hình user access token Q14 và introspection không cache đã chốt.

Sau quyết định hoãn cấu hình JWT ban đầu, chủ dự án chốt riêng toàn bộ phần đề xuất user access token theo [Q14 bổ sung](confirmed-decisions.md#access-token-key-pair), điều chỉnh issuer thành urn:library:user-service dùng chung. Không mở lại Q14; phần user JWT đã triển khai theo yêu cầu 2026-11-10. Service JWT tiếp tục theo Q03/Q11a chưa chốt cấu hình.

<a id="admin-read-details"></a>

## PENDING DECISION về hai API thống kê cho Admin

Phạm vi ba GET đã chốt [ngày 2026-12-14](confirmed-decisions.md#admin-read-apis). [P01–P04 về tìm kiếm tài khoản](confirmed-decisions.md#admin-user-search) của API 32 đã chốt ngày 2026-12-16. Các câu hỏi còn lại áp dụng cho API 33 và 34.

- [Kỳ thống kê](../api/internal-statistics.md#statistics-period) xử lý thế nào khi thiếu tham số, khoảng ngày không khớp kỳ hoặc toàn bộ kỳ ở tương lai? Cần chốt định dạng mốc theo giờ và tên, kiểu của cờ phân biệt khoảng chưa diễn ra.
- [Tỷ lệ VIP](../api/internal-statistics.md#internal-user-statistics) dùng giá trị nào khi chưa có độc giả và quy tắc làm tròn nào khi kết quả là số thập phân?

<a id="user-wallet-pending"></a>

## PENDING DECISION cho Wallet

Chủ dự án đã [xác nhận phạm vi mở rộng](confirmed-decisions.md#user-wallet-expansion) và [duyệt thiết kế schema lõi](../design/data-model.md#user-wallet-schema). Cần chốt các chi tiết dưới đây trước khi thiết kế hoặc triển khai phần bị ảnh hưởng. [Phạm vi Wallet](../design/user-wallet-scope.md)

| Nhóm | Phần còn cần xác nhận |
| --- | --- |
| <a id="wallet-topup-pending"></a>Nạp tiền — nghiệm thu Sandbox và nâng cấp DB khác | [D01–D12](confirmed-decisions.md#wallet-topup-sandbox-decision) và [P01–P06](confirmed-decisions.md#wallet-topup-adapter-decision) đã chốt. Máy demo đã có cấu hình merchant, Return URL tạm và [kết quả kiểm tra IPN qua ngrok](../guides/development.md#wallet-topup-verification). Còn xác nhận DB demo riêng, đối chiếu IPN URL trên merchant và [thử thẻ NCB](../guides/local-development.md#wallet-topup-demo-check). Frontend cần hiển thị kết quả dựa trên GET trạng thái. Khi nâng cấp DB khác, [V10](../design/data-model.md#wallet-topup-v10-design) yêu cầu `WalletTopUps` rỗng. Nếu có dữ liệu thì dừng và thống nhất phương án chuyển đổi riêng. Production, QUERYDR tự động và kho đối soát bền vững nằm ngoài đợt Sandbox. |
| <a id="membership-purchase-pending"></a>Mua và gia hạn VIP — phối hợp triển khai/môi trường | [P01–P05 đã chốt ngày 2026-12-08](confirmed-decisions.md#membership-purchase-contract-decision). Còn xác nhận phía Admin đã triển khai API lấy gói, cấu hình `ADMIN_SERVICE_BASE_URL` và thử mua/gia hạn qua [IPN chung](../api/user-membership-purchases.md#membership-payment-ipn) trên DB demo. Kết quả kiểm tra nạp ví chưa xác nhận giao dịch VIP qua VNPAY. [V11](../design/data-model.md#membership-purchase-v11-design) đã áp dụng vào DB dự án. Khi nâng cấp DB khác từ V10, `MembershipPurchases` phải rỗng. Nếu có dữ liệu thì dừng và thống nhất phương án chuyển đổi riêng. |
| <a id="internal-membership-pending"></a>Tích hợp hội viên nội bộ | PATCH hội viên đã [chốt và triển khai](confirmed-decisions.md#internal-admin-membership-update), gồm hạ FREE giữ hạn và mã phản hồi. [Admin và Borrow dùng chung GET số dư ví](confirmed-decisions.md#internal-wallet-callers). Còn chốt tên quyền đọc ví trong Service JWT, quyền của [Book Service](confirmed-decisions.md#book-service-reading) khi tra cứu user để xét quyền đọc sách điện tử, quyền của Admin khi chỉnh hạng và cách báo cáo tổng cọc đang giữ. [Thống kê hội viên và doanh thu VIP](../api/internal-statistics.md) đã có thiết kế riêng. |
| Phạm vi quản trị tài khoản | [Đợt mở rộng ba GET](confirmed-decisions.md#admin-read-apis) loại API đổi role. Xóa mềm, vô hiệu hóa ngoài `ACTIVE`/`BANNED` và đặt lại mật khẩu bởi Admin cần quyết định riêng nếu mở rộng sau này. |

## Ngoài phạm vi V1

Quy tắc thay thế hay thêm/gỡ role, cơ chế gán/thu hồi ADMIN và hiệu lực access token sau đổi role thuộc phiên bản mở rộng. Không dùng các câu hỏi này làm điều kiện bổ sung API quản lý role vào 20 API hiện tại. [Migration V7](../design/data-model.md#user-wallet-schema) ghi schema lõi cho phần Wallet.
