# Phạm vi Wallet theo đặc tả LibHub

**Đã áp dụng schema V7–V9 (12 bảng nghiệp vụ) vào DB dự án theo xác nhận ngày 2026-11-30.** Flyway V7 bổ sung hạng hội viên và 3 bảng ví tiền cọc. V8 thêm `WalletTopUps` và V9 thêm `MembershipPurchases`. GET hồ sơ đã trả hạng hội viên và số dư ví trong 20 API V1 đang chạy. [Quyết định mở rộng](../decisions/confirmed-decisions.md#user-wallet-expansion) · [Migration V7](data-model.md#user-wallet-schema) · [Trạng thái từng API Wallet](../api/README.md#user-wallet-design)

## Đăng ký và hồ sơ

| Nghiệp vụ | Yêu cầu | Use case và API liên quan |
| --- | --- | --- |
| Đăng ký tài khoản | Tài khoản `READER` mới có `MembershipTier = FREE`, `VipExpiredAt = NULL` và ví có số dư khả dụng, số dư đang giữ đều bằng `0`. | Áp dụng cho đăng ký Local (UC01) và hoàn tất đăng ký Google (UC08). |
| Xem hồ sơ | Hiển thị hạng hội viên hiệu lực, ngày hết hạn VIP và hai số dư ví cọc. | [Mở rộng GET hồ sơ (UC06)](../api/user-wallet-reads.md#wallet-profile-get) |
| Xem lịch sử ví | Đọc các giao dịch ví của chính mình theo trang. | [GET lịch sử ví](../api/user-wallet-reads.md#wallet-transactions-get) |

Hạng hội viên phục vụ quyền lợi đọc và mượn sách. Role `READER`, `LIBRARIAN`, `ADMIN` phục vụ phân quyền tài khoản. [Luồng UC01–UC12](use-cases.md) · [Quyết định về role](../decisions/confirmed-decisions.md#roles)

## Ví tiền cọc và gói VIP

- **Demo nạp tiền chốt ngày 2026-12-06:** [VNPAY Sandbox với thẻ test NCB](../api/user-wallet-topups.md), chưa dùng tiền thật hoặc bắt buộc QR. Thêm IPN nhận kết quả và duyệt phạm vi V10; ba API nạp và tác vụ hết hạn đã triển khai ngày 2026-12-07, chưa thử giao dịch sandbox thật; [V10](data-model.md#wallet-topup-v10-design) đã áp dụng vào DB dự án theo xác nhận ngày 2026-12-09.
- **Nạp tiền (`TOPUP`).** [Migration V8](data-model.md#wallet-topup-storage) tạo bảng `WalletTopUps` để User Service lưu yêu cầu nạp. Theo thiết kế API, khi thanh toán được xác nhận, service cộng tiền vào `Wallets.AvailableBalance` và ghi giao dịch vào `WalletTransactions`. Độc giả có thể tra cứu yêu cầu của mình, xem hai số dư và lịch sử giao dịch ví. [Hợp đồng nạp tiền](../api/user-wallet-topups.md) · [Chi tiết nạp tiền còn mở](../decisions/open-decisions.md#wallet-topup-pending)
- **Mua hoặc gia hạn VIP — IMPLEMENTED.** [P01–P05](../decisions/confirmed-decisions.md#membership-purchase-contract-decision) đã triển khai với hai API VIP, tác vụ hết hạn và IPN chung. V11 đã áp dụng vào DB dự án theo xác nhận ngày 2026-12-09. [Hợp đồng VIP](../api/user-membership-purchases.md)
- **Lưu đơn VIP.** [Migration V9](data-model.md#membership-purchase-storage) tạo bảng `MembershipPurchases`. Theo thiết kế API, User Service cập nhật `MembershipTier` cùng `VipExpiredAt` sau khi xác minh thanh toán. Admin quản lý cấu hình `MembershipPackages`, gồm giá, thời hạn, số sách và số ngày được mượn, tỷ lệ giảm cọc và giới hạn đọc thử theo hạng. [Hợp đồng VIP](../api/user-membership-purchases.md)

## Tích hợp với các service

Các API giữ, hoàn và khấu trừ cọc đã triển khai. [Hợp đồng API cọc](../api/user-wallet-deposits.md)

| API | Thời điểm Borrow gọi | Tác động lên ví |
| --- | --- | --- |
| [GET /api/v1/internal/users/{id}/wallet](../api/internal-membership.md#internal-admin-wallet-get) | Khi cần tra cứu số dư, dùng chung với Admin | Chỉ đọc số dư khả dụng và đang giữ. Có thể gọi `hold` trực tiếp để giữ cọc. |
| [POST /api/v1/internal/wallet/hold](../api/user-wallet-deposits.md#deposit-hold) | UC08 của Borrow, trước khi lưu phiếu mượn `PENDING` | Tạm giữ tiền cọc. Khi số dư không đủ, báo lỗi để yêu cầu độc giả nạp thêm. |
| [POST /api/v1/internal/wallet/release](../api/user-wallet-deposits.md#deposit-release) | UC09 của Borrow, khi phiếu `REJECTED` hoặc `RETURNED`. Cũng dùng khi hủy tạo phiếu sau khi đã giữ cọc. | Hoàn toàn bộ tiền cọc còn giữ về số dư khả dụng. |
| [POST /api/v1/internal/wallet/deduct](../api/user-wallet-deposits.md#deposit-deduct) | UC10 của Borrow, khi phiếu chuyển `OVERDUE` | Khấu trừ số tiền Borrow yêu cầu trong giới hạn cọc đang giữ. |

| Service | Dữ liệu hoặc thao tác cần phối hợp |
| --- | --- |
| Borrow & Return | Dùng hạng hội viên từ User Service và quy định từ Admin để tính cọc và giới hạn mượn. Tài khoản `FREE` cọc 100% `DepositPrice` và mượn ít cuốn hơn. `VIP` được giảm hoặc miễn cọc và mượn nhiều cuốn hơn. |
| Book Service | Khi xử lý yêu cầu đọc sách điện tử, Book Service lấy trạng thái và hạng hội viên hiệu lực qua [GET user nội bộ](../api/internal-membership.md#internal-membership-get) rồi đối chiếu với `AccessLevel`. Với sách dành cho VIP, tài khoản `FREE` hoặc đã hết hạn VIP chỉ được đọc thử theo giới hạn. |
| System Admin & Analytics | Tra cứu hội viên, xem số dư ví và nâng/hạ hạng thủ công. [Hai GET thống kê hội viên và doanh thu VIP](../api/internal-statistics.md) đã chốt thiết kế, chưa triển khai. Cách lấy tổng cọc đang giữ còn mở. |

API tra cứu user nội bộ đã trả `membershipTier` và `vipExpiredAt` cùng các trường V1. Admin và Borrow dùng chung API xem số dư ví. Admin có thể chỉnh hạng thủ công qua PATCH. [Hợp đồng hội viên nội bộ](../api/internal-membership.md) · [Quyền gọi và báo cáo tổng cọc còn mở](../decisions/open-decisions.md#internal-membership-pending)
