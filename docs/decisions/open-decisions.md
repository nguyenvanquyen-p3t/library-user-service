# Quyết định còn mở

Danh mục các câu hỏi nghiệp vụ/kỹ thuật còn mở (`PENDING DECISION`) cho cả phạm vi V1 và đợt mở rộng **Wallet**. Toàn bộ 20 API V1, GET lịch sử ví, GET ví Admin, PATCH hội viên và ba API giữ, hoàn, khấu trừ cọc đã triển khai; ba API nạp VNPAY Sandbox đã triển khai; runtime hiện có 29 operation; thiết kế đích 31 API, còn hai API VIP mới và chuyển đổi IPN chung thay endpoint nạp ví chưa triển khai. Flyway V1–V9 đã áp dụng theo xác nhận của chủ dự án, với 12 bảng nghiệp vụ. Cấu hình Service JWT (`Q03`/`Q11a`) tiếp tục **PENDING DECISION** cho giai đoạn bổ sung xác thực service sau. ID cũ được giữ nguyên để không đứt liên kết. Xem tổng quan tại [docs/README.md](../README.md), [OpenAPI/Swagger UI](../api/openapi.md) và lịch sử tại [changelog.md](../changelog.md).

## Các phần đã chốt

**2026-12-08 — triển khai V11 tiếp theo:** chủ dự án yêu cầu [tạo V11 theo thiết kế](confirmed-decisions.md#membership-purchase-v11-implementation). Đã có SQL/kiểm thử migration trên PostgreSQL biệt lập, chưa áp dụng DB dự án hoặc triển khai API VIP/IPN chung. Các mốc chốt phía dưới giữ trạng thái tại thời điểm tương ứng.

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

UC03 reuse, UC04 logout và retention đã chốt: đọc [reuse](confirmed-decisions.md#refresh-reuse), [logout](confirmed-decisions.md#logout), [lưu giữ refresh token](confirmed-decisions.md#refresh-retention). Q04 không còn mở về lựa chọn introspection hoặc không cache active ở giai đoạn đầu; chưa triển khai không đồng nghĩa chưa chọn cơ chế.

## PENDING DECISION trong V1

Mỗi hàng nêu phần cần chốt trước khi triển khai hoặc tích hợp phần bị ảnh hưởng. Không cần giải quyết toàn bộ bảng để sửa docs; không tự bổ sung endpoint hoặc schema để lấp khoảng trống.

**Cập nhật ngày 2026-11-10:** theo [quyết định của chủ dự án](confirmed-decisions.md#deferred-service-auth), Q03/Q11a vẫn PENDING DECISION nhưng chỉ cần chốt trước bước bổ sung Service JWT **sau khi hoàn tất tất cả chức năng**. Các service mặc định tin tưởng nhau trong giai đoạn code chức năng; hai API nội bộ và introspection không bị chặn bởi cấu hình Service JWT chưa chốt. Xác thực user/phiên và actor ADMIN vẫn áp dụng. Các quyết định còn mở khác vẫn cần được xử lý trước phần chức năng bị ảnh hưởng.

| ID | Phần còn cần xác nhận | UC/API bị ảnh hưởng và thời điểm cần chốt |
| --- | --- | --- |
| Q03 (cấu hình JWT) | Thuật toán, issuer/audience/subject, TTL, tập claim và phân phối/rotation khóa Service JWT Admin/Borrow | Chốt trước bước bổ sung xác thực service sau khi hoàn tất chức năng; không chặn hai API nội bộ trong giai đoạn mặc định tin tưởng service. Service JWT/quyền vẫn là thiết kế đích; X-Admin-Access-Token vẫn bắt buộc cho actor trong giai đoạn chức năng |
| Q06 (môi trường) | Nhà cung cấp/tài khoản SMTP, host/port, TLS, thông tin xác thực và timeout thực tế | UC01, UC05 và UC09 dùng chung adapter SMTP và có kiểm thử với SMTP giả lập. Chốt thông số và cấp secret theo môi trường trước khi gửi thư thật. [Cấu hình OTP/SMTP](../guides/local-development.md#cau-hinh-otp-smtp) |
| <a id="q07"></a>Q07 (môi trường) | Giá trị Google client ID dùng làm audience và presenter cho từng môi trường | Cấp trước khi bật UC08. [Cấu hình UC08](../features/user-google-auth.md#xác-minh-và-cấu-hình) |
| <a id="q09"></a>Q09 | Tình huống/mã/chi tiết ngoài danh mục đã xác nhận | Áp dụng [schema JSON](../api/json-schema.md), [API phiên/introspection](../api/sessions.md) và [HTTP/lỗi](../api/http-errors.md), gồm hai mã SERVICE_TOKEN_INVALID/ADMIN_ACTOR_INVALID và thứ tự kiểm tra API nội bộ đã chốt ngày 2026-10-31. Không mở lại hành vi SMTP/quản trị đã chốt; cấu hình JWT vẫn mở |
| <a id="q11a"></a>Q11a | Bên phát Service JWT Gateway, thuật toán, issuer/audience/subject, TTL, tập claim và phân phối/rotation khóa | Chốt trước bước bổ sung xác thực service sau khi hoàn tất chức năng; không chặn triển khai introspection kiểm tra user token/phiên. Quyền tokens:introspect vẫn là thiết kế đích, chưa thực thi trong giai đoạn tin tưởng service. Không suy ra thuật toán từ RS256 của user token |
| <a id="q15"></a>Q15 | Thời gian lưu/xóa UserSessions | Chốt trước khi xây tác vụ dọn phiên. Retention refresh token đã chốt không cho phép suy ra thời điểm xóa bản ghi phiên |

Q13–Q15 được tập hợp khi bàn giao docs ngày 2026-10-22; Q13 đã chốt ngày 2026-10-25, Q14 chốt ngày 2026-10-31, Q15 vẫn mở. Mã lý do khóa đã chốt ACCOUNT_BANNED ngày 2026-11-17; chính sách cập nhật LastSeenAt chung vẫn cần thống nhất khi hoàn thiện thiết kế tương ứng; xem [schema](../design/data-model.md#migration-v6-quản-lý-phiên) và [API phiên](../api/sessions.md#danh-sách-phiên-của-chính-mình), không tự coi ví dụ là enum SQL hoặc cấu hình đã chốt.

Không coi RS256/TTL 5 phút, bảng định danh issuer/audience/subject mẫu, kid hoặc phương án public key/JWKS/rotation dành cho Service JWT trong đề xuất là đã xác nhận. Việc giữ Q03/Q11a mở không ảnh hưởng cấu hình user access token Q14 và introspection không cache đã chốt.

Sau quyết định hoãn cấu hình JWT ban đầu, chủ dự án chốt riêng toàn bộ phần đề xuất user access token theo [Q14 bổ sung](confirmed-decisions.md#access-token-key-pair), điều chỉnh issuer thành urn:library:user-service dùng chung. Không mở lại Q14; phần user JWT đã triển khai theo yêu cầu 2026-11-10. Service JWT tiếp tục theo Q03/Q11a chưa chốt cấu hình.

<a id="user-wallet-pending"></a>

## PENDING DECISION cho Wallet

Chủ dự án đã [xác nhận phạm vi mở rộng](confirmed-decisions.md#user-wallet-expansion) và [duyệt thiết kế schema lõi](../design/data-model.md#user-wallet-schema). Cần chốt các chi tiết dưới đây trước khi thiết kế hoặc triển khai phần bị ảnh hưởng. [Phạm vi Wallet](../design/user-wallet-scope.md)

| Nhóm | Phần còn cần xác nhận |
| --- | --- |
| <a id="wallet-topup-pending"></a>Nạp tiền — môi trường và chuyển đổi dữ liệu nếu có | D01–D12 đã [chốt ngày 2026-12-06](confirmed-decisions.md#wallet-topup-sandbox-decision); [P01–P06 chốt ngày 2026-12-07](confirmed-decisions.md#wallet-topup-adapter-decision) đã giải quyết adapter/query/chữ ký, bằng chứng thời điểm, mapping kết quả/`RspCode`, ngoại lệ/đối soát thủ công và giới hạn bằng chứng. Tên biến cấu hình và tác vụ hết hạn đã có implementation; ba API nạp có kiểm thử tự động, chưa thử sandbox thật. Còn cấp merchant/secret, URL HTTPS IPN, Return URL, cấu hình proxy tin cậy khi dùng proxy/tunnel và DB demo trước thử xuyên suốt; không đưa secret vào docs. Không chặn viết kiểm thử tự động bằng cấu hình giả lập. V10 có SQL và chỉ chạy khi WalletTopUps rỗng, không backfill. Nếu có yêu cầu cũ, dừng và thống nhất phương án chuyển đổi riêng, không xóa để vượt guard. Production, QUERYDR tự động và kho đối soát bền vững chưa thuộc đợt sandbox. [Hợp đồng](../api/user-wallet-topups.md) · [V10](../design/data-model.md#wallet-topup-v10-design). |
| <a id="membership-purchase-pending"></a>Mua và gia hạn VIP — phối hợp triển khai/môi trường | [P01–P05 đã chốt ngày 2026-12-08](confirmed-decisions.md#membership-purchase-contract-decision), không mở lại kiểu packageId, hợp đồng Admin, cổng/IPN, schema/mã, vòng đời, xử lý BANNED/Admin chỉnh hạng hoặc lưu hạng hết hạn. Còn phối hợp triển khai API gói phía Admin và base URL môi trường; merchant/secret/HTTPS IPN chung/Return URL/DB demo trước thử xuyên suốt. Chưa có bằng chứng API Admin đã triển khai. [V11](../design/data-model.md#membership-purchase-v11-design) đã có SQL/kiểm thử migration theo yêu cầu tiếp; chưa kiểm tra bảng hoặc chạy migration trên DB dự án. Nếu bảng MembershipPurchases có dữ liệu, dừng và thống nhất chuyển đổi riêng, không xóa/backfill giả. Không chặn test Admin/VNPAY giả lập. |
| <a id="internal-membership-pending"></a>Tích hợp hội viên nội bộ | PATCH hội viên đã [chốt và triển khai](confirmed-decisions.md#internal-admin-membership-update), gồm hạ FREE giữ hạn và mã phản hồi. Còn chốt quyền Service JWT cho E-Reading/các API quản trị mới và hợp đồng báo cáo (số VIP hiệu lực, doanh thu đơn `SUCCEEDED`, tổng cọc đang giữ). [Quyết định tích hợp](confirmed-decisions.md#internal-membership-decision) · [Hợp đồng nội bộ](../api/internal-membership.md). |
| Phạm vi quản trị tài khoản | Cần xác nhận đợt mở rộng Wallet có bao gồm quản lý role, vô hiệu hóa và đặt lại mật khẩu bởi Admin hay không. Repo hiện có `ACTIVE`/`BANNED`, còn API quản lý role nằm ngoài phạm vi V1. |

## Ngoài phạm vi V1

Quy tắc thay thế hay thêm/gỡ role, cơ chế gán/thu hồi ADMIN và hiệu lực access token sau đổi role thuộc phiên bản mở rộng. Không dùng các câu hỏi này làm điều kiện bổ sung API quản lý role vào 20 API hiện tại. [Migration V7](../design/data-model.md#user-wallet-schema) ghi schema lõi cho phần Wallet.
