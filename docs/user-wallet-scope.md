# Phạm vi User & Wallet Service theo đặc tả LibHub

**Có migration schema lõi ngày 2026-11-29.** Flyway V7 bổ sung hạng hội viên và các bảng ví tiền cọc, đưa schema lên 10 bảng sau khi áp dụng. Repo có 20 API đã triển khai. Các API và luồng nghiệp vụ mới dưới đây chưa triển khai. [Quyết định mở rộng](confirmed-decisions.md#user-wallet-expansion) · [Migration V7](data-model.md#user-wallet-schema) · [Bản đồ API hiện hành](api/README.md)

## Đăng ký và hồ sơ

| Nghiệp vụ | Yêu cầu | Use case và API liên quan |
| --- | --- | --- |
| Đăng ký tài khoản | Tài khoản `READER` mới có `MembershipTier = FREE`, `VipExpiredAt = NULL` và ví có số dư khả dụng, số dư đang giữ đều bằng `0`. | Áp dụng cho đăng ký Local (UC01) và hoàn tất đăng ký Google (UC08). |
| Xem hồ sơ | Hiển thị hạng hội viên hiện tại, ngày hết hạn VIP và số dư ví cọc. | `GET /api/v1/users/me` (UC06). |

Hạng hội viên phục vụ quyền lợi đọc và mượn sách. Role `READER`, `LIBRARIAN`, `ADMIN` phục vụ phân quyền tài khoản. [Luồng UC01–UC12](use-cases.md) · [Quyết định về role](confirmed-decisions.md#roles)

## Ví tiền cọc và gói VIP

- **Nạp tiền (`TOPUP`).** Cộng tiền vào `Wallets.AvailableBalance` và ghi giao dịch vào `WalletTransactions`. Độc giả xem số dư khả dụng, số tiền cọc đang tạm giữ và lịch sử giao dịch ví.
- **Mua hoặc gia hạn VIP.** Sau khi thanh toán gói, cập nhật `MembershipTier = VIP` và gia hạn `VipExpiredAt`. Admin quản lý cấu hình `MembershipPackages`, gồm giá, thời hạn, số sách và số ngày được mượn, tỷ lệ giảm cọc và giới hạn đọc thử theo hạng.

## Tích hợp với các service

User & Wallet Service cung cấp ba thao tác ví nội bộ cho Borrow. Đường dẫn API dưới đây chờ chốt trong hợp đồng tích hợp.

| API dự kiến | Thời điểm Borrow gọi | Tác động lên ví |
| --- | --- | --- |
| `POST /wallet/hold` | UC08 của Borrow, trước khi lưu phiếu mượn `PENDING` | Tạm giữ tiền cọc. Khi số dư không đủ, báo lỗi để yêu cầu độc giả nạp thêm. |
| `POST /wallet/release` | UC09 của Borrow, khi phiếu `REJECTED` hoặc `RETURNED` | Hoàn tiền cọc đang giữ về số dư khả dụng của độc giả. |
| `POST /wallet/deduct` | UC10 của Borrow, khi phiếu chuyển `OVERDUE` | Khấu trừ phí quá hạn do Borrow tính từ khoản cọc đang tạm giữ. |

| Service | Dữ liệu hoặc thao tác cần phối hợp |
| --- | --- |
| Borrow & Return | Dùng hạng hội viên từ User Service và quy định từ Admin để tính cọc và giới hạn mượn. Tài khoản `FREE` cọc 100% `DepositPrice` và mượn ít cuốn hơn. `VIP` được giảm hoặc miễn cọc và mượn nhiều cuốn hơn. |
| Book Catalog & E-Reading | Cần biết hạng hội viên và VIP còn hiệu lực hay đã hết hạn để đối chiếu với `AccessLevel`. Với Ebook VIP, tài khoản `FREE` hoặc đã hết hạn VIP chỉ được đọc thử theo giới hạn. |
| System Admin & Analytics | Cần xem trạng thái VIP và số dư ví cọc của độc giả, hỗ trợ nâng/hạ hạng thủ công, và thống kê số hội viên VIP, doanh thu bán gói, tổng tiền cọc đang giữ. Cách lấy dữ liệu cần được thống nhất giữa các service. |

API tra cứu user nội bộ hiện trả `id`, `userName`, `fullName`, `status` và `roles`. Hợp đồng dữ liệu hội viên/ví, xác thực và quyền gọi thuộc [quyết định còn mở](open-decisions.md#user-wallet-pending). [Tích hợp nội bộ hiện hành](api/internal-integration.md#tra-cứu-user)
