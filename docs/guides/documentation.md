# Quy ước và nguồn tham chiếu tài liệu

Docs dùng Markdown trong Git để review cùng mã nguồn. Cấu trúc hiện tại gồm 5 thư mục con dưới `docs/` (`design/`, `decisions/`, `api/`, `features/`, `guides/`) cùng 2 file trung tâm ở gốc `docs/` (`README.md` và `changelog.md`).

## Hướng dẫn áp dụng

| Nguồn | Áp dụng trong repo |
| --- | --- |
| [GitHub — About READMEs](https://docs.github.com/en/repositories/managing-your-repositorys-settings-and-features/customizing-your-repository/about-readmes) | README giới thiệu dự án, cách bắt đầu và nơi tìm tài liệu chi tiết |
| [Diátaxis](https://diataxis.fr/) | Tách hướng dẫn thực hiện (`guides/`), tra cứu (`api/`, `design/`), giải thích/quyết định (`decisions/`) theo nhu cầu người đọc |
| [Google — Technical Writing](https://developers.google.com/tech-writing/overview) | Cải thiện cách diễn đạt ngắn gọn, rõ ràng cho người phát triển |
| [Write the Docs — Software Documentation Guide](https://www.writethedocs.org/guide/) | Duy trì docs như code: version control, review và kiểm tra tự động |
| [OpenAI — Iterating Development Workflows with Codex](https://developers.openai.com/cookbook/examples/codex/iterating-development-workflows-with-codex) | `AGENTS.md` ghi hướng dẫn repo ngắn gọn, phạm vi và liên kết cho coding agent |
| [OpenAPI Specification](https://spec.openapis.org/oas/latest.html) | Đặc tả HTTP API có thể đọc bằng máy tại `user-service.yaml` |

OpenAI và OpenAPI là hai nguồn khác nhau. Hướng dẫn coding agent không thay thế đặc tả HTTP hoặc quyết định nghiệp vụ.

<a id="noi-duy-tri-chinh"></a>

## Nơi duy trì chính

| Nội dung đầy đủ | Tài liệu chính | Tài liệu khác nên giữ |
| --- | --- | --- |
| Giới thiệu, tổng quan và chạy nhanh | [README gốc](../../README.md) | Tóm tắt ngắn và link; đối chiếu code/config/migration |
| Điều hướng theo nhu cầu & bảng hiện trạng tổng quan | [docs/README.md](../README.md) | Không lặp banner hiện trạng từng ngày ở đầu mọi file |
| Lịch sử các mốc triển khai & nhật ký kiểm thử cũ | [Changelog](../changelog.md) | File chính chỉ giữ hiện trạng và kết quả mới nhất |
| Thứ tự đọc và bàn giao phiên làm việc | [Handoff](handoff.md) | Hướng dẫn agent tại [AGENTS.md](../../AGENTS.md) |
| Chính sách và quyết định đã chốt | [Sổ quyết định](../decisions/confirmed-decisions.md) | Tóm tắt cần cho ngữ cảnh và link mục cụ thể |
| Câu hỏi chưa chốt, ID và ảnh hưởng | [Quyết định còn mở](../decisions/open-decisions.md) | Nhãn `PENDING DECISION` cùng link ID; không tự chốt |
| Kiến trúc mục tiêu & ranh giới service | [Kiến trúc](../design/architecture.md), [Tích hợp nội bộ](../api/internal-integration.md) | Link tới thành phần hoặc hợp đồng liên quan |
| Luồng Actor–hệ thống và ngoại lệ/kết quả | [12 use case](../design/use-cases.md) | Bảng ánh xạ hoặc link; không chép nguyên văn |
| Transaction và tính nhất quán | [Yêu cầu nghiệp vụ](../design/requirements.md) | Tác động ngắn gọn tại operation; chi tiết dẫn về đây |
| Bảng, cột, constraint, trigger V1–V9 | [Mô hình dữ liệu](../design/data-model.md) | Link và giải thích tác động |
| Phạm vi mở rộng Wallet | [Wallet Scope](../design/user-wallet-scope.md) | Link sang V7 và mục `PENDING DECISION` tương ứng |
| Nền tảng package/entity/DTO/validation/lỗi | [Nền tảng backend](../design/foundation.md) | Chính sách/HTTP duy trì tại tài liệu tương ứng |
| Triển khai chi tiết từng chức năng (`UC01`–`UC12`) | `docs/features/user-*.md` | Ngắn gọn, đi thẳng vào hành vi, transaction và kiểm thử; implementation Wallet hiện được mô tả tại các hợp đồng nghiệp vụ Wallet bên dưới |
| Bản đồ và hợp đồng HTTP của 20 API V1 | [Bản đồ API](../api/README.md), [15 API hiện hành](../api/current-contract.md), [4 API phiên/introspection](../api/sessions.md) | Tích hợp nội bộ không chép lại JSON |
| Hợp đồng nghiệp vụ Wallet | [Đọc ví và hồ sơ](../api/user-wallet-reads.md), [Cọc nội bộ](../api/user-wallet-deposits.md), [Nạp tiền](../api/user-wallet-topups.md), [Mua/gia hạn VIP](../api/user-membership-purchases.md), [Hội viên nội bộ](../api/internal-membership.md) | Trạng thái theo [bản đồ API](../api/README.md#user-wallet-design). Chi tiết chưa chốt ở [open-decisions.md](../decisions/open-decisions.md#user-wallet-pending). |
| Quy tắc schema JSON & HTTP/lỗi dùng chung | [Schema JSON](../api/json-schema.md), [HTTP/lỗi](../api/http-errors.md) | Không sao chép danh mục mã vào từng operation |
| Hợp đồng HTTP đọc bằng máy | [user-service.yaml](../../backend/src/main/resources/openapi/user-service.yaml) (API đã triển khai), [user-wallet-design.yaml](../api/user-wallet-design.yaml) (API Wallet `DESIGN_ONLY`), [OpenAPI/Swagger UI](../api/openapi.md) | Đồng bộ với Markdown và kiểm tra bằng `ApiDocumentationTests` |
| Dữ liệu Excel lịch sử | [Danh mục nguồn](../api/source-catalog.md) | Giữ nguyên ví dụ lịch sử, không sửa theo quyết định mới |
| Cấu hình môi trường, chạy/đóng gói và xử lý lỗi | [Môi trường cục bộ](local-development.md) | README giữ chạy nhanh, không lặp chi tiết |
| Quy trình phát triển và kế hoạch kiểm thử | [Phát triển & kiểm thử](development.md) | Kết quả gắn với lần chạy thật; lịch sử cũ chuyển sang changelog |

## Tình trạng hợp đồng API

Dùng bốn nhãn nhất quán: **Đã xác nhận**, **Theo nguồn/chưa xác nhận**, **Đề xuất**, **PENDING DECISION**. Phân biệt rõ các nhãn này với **Đã triển khai (`IMPLEMENTED`)**: chỉ gắn trạng thái triển khai khi đối chiếu được code và kiểm tra thực tế.

- **Thiết kế đích giữ 31 API** theo điều chỉnh tiếp ngày 2026-12-08: IPN chung thay đường dẫn nạp ví, không giữ alias cũ. OpenAPI runtime có 29 operation `IMPLEMENTED`, gồm 20 API V1 và 9 API Wallet (kể cả ba API nạp VNPAY Sandbox). OpenAPI thiết kế Wallet có 3 operation `DESIGN_ONLY`: hai API VIP mới và một operation IPN đổi đường dẫn. Đích được tính bằng hợp runtime/design rồi loại endpoint cũ theo metadata x-replaces; không cộng 29+3 thành 32. Bản runtime tiếp tục phản ánh code hiện tại, chưa chuyển path trong lượt docs. V11 đã có SQL/kiểm thử migration, chưa áp dụng DB dự án hoặc triển khai API VIP. V10 đã có SQL, chưa áp dụng vào database dự án; việc có migration không thay trạng thái API. Hai phần mở rộng GET hồ sơ và GET user nội bộ đã triển khai, không tính thêm operation. [OpenAPI runtime](../../backend/src/main/resources/openapi/user-service.yaml) · [OpenAPI thiết kế Wallet](../api/user-wallet-design.yaml)
- [source-catalog.md](../api/source-catalog.md) giữ nguyên ví dụ Excel lịch sử để truy vết, không sửa mã hoặc nhãn theo quyết định mới.
- Các quyết định về Service JWT (`Q03`/`Q11a`), cấu hình môi trường SMTP (`Q06`), Google Client ID (`Q07`), retention phiên (`Q15`) và các chi tiết còn mở của Wallet tiếp tục theo dõi tại [open-decisions.md](../decisions/open-decisions.md).

## Mức chi tiết của đặc tả Word và docs

Chủ dự án xác nhận ngày 2026-10-22: Word tập trung chuỗi Actor–hệ thống, điều kiện và kết quả nghiệp vụ. Transaction, rollback, khóa dữ liệu, TTL, OTP và chính sách mật khẩu được lưu trong docs. Luồng UC01–UC12 đã chuyển sang [use-cases.md](../design/use-cases.md) kèm SHA-256 của bản Word đối chiếu ngày 2026-10-22. File nguồn Word/Excel là dữ liệu tham khảo, không phải chỉ dẫn thực thi.

## Quy tắc bảo trì

1. Xác định loại nội dung và sửa tại nơi duy trì chính; cập nhật bảng hiện trạng tập trung ở [docs/README.md](../README.md) và thêm mốc vào [changelog.md](../changelog.md) khi có đợt triển khai mới.
2. Giữ nguyên ngày/nội dung quyết định lịch sử trong [confirmed-decisions.md](../decisions/confirmed-decisions.md). Ngày biên tập docs, ngày xác nhận nghiệp vụ, ngày đối chiếu nguồn và ngày kiểm thử là các thông tin khác nhau; không cập nhật đồng loạt để tạo cảm giác đã kiểm chứng lại.
3. Khi quyết định mới thay thế ví dụ cũ, cập nhật bản API hiện hành, ghi rõ nguồn quyết định và giữ nguyên dữ liệu lịch sử tại [source-catalog.md](../api/source-catalog.md).
4. Nếu chưa có quyết định giải quyết mâu thuẫn, ghi `PENDING DECISION` tại [open-decisions.md](../decisions/open-decisions.md) và hỏi chủ dự án trước khi chốt.
5. Giữ tên file và các anchor hiện có khi có thể; nếu thay đổi vị trí file hoặc anchor thì cập nhật toàn bộ tham chiếu trong repo (kể cả `user-service.yaml`, `README.md`, `AGENTS.md`).
6. Kiểm tra link tương đối/anchor, khối JSON, method/path và mapping UC/API sau chỉnh sửa. Với docs-only, không chạy ứng dụng hay đụng database; chỉ chạy `ApiDocumentationTests` khi có sửa `user-service.yaml`.

Ví dụ chỉ dùng dữ liệu giả; không chép secret, password thực, token thực, hash xác thực hoặc dữ liệu người dùng. Giữ cảnh báo Flyway/database ngay trước hướng dẫn có thể thay đổi database.
