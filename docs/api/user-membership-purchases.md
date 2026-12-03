# Mua và gia hạn VIP

**Thiết kế đã xác nhận ngày 2026-11-29, chưa triển khai.** Mua mới và gia hạn dùng chung một luồng. User Service quản lý đơn, còn Admin Service quản lý cấu hình gói. Hai API dành cho Web/Android dùng Bearer của người dùng và envelope JSON chung. [Quyết định đã chốt](../decisions/confirmed-decisions.md#membership-purchase-flow) · [OpenAPI thiết kế](user-wallet-design.yaml)

<a id="membership-purchase-create"></a>

## POST /api/v1/users/me/membership/purchases

Request bắt buộc có `packageId` khác null. Ví dụ dưới đây minh họa bằng chuỗi. Kiểu ID thực tế theo hợp đồng lấy gói từ Admin đang chờ chốt.

```json
{
  "packageId": "vip-30"
}
```

User Service lấy người mua từ phiên đăng nhập và lấy giá, thời hạn gói từ Admin. Lưu mã gói dạng `TEXT`, giá VND và thời hạn theo số ngày cố định vào đơn `PENDING` trong `MembershipPurchases`. Khi cấu hình gói thay đổi, các đơn đã tạo vẫn dùng giá và thời hạn đã lưu. Response thiết kế dùng HTTP 201. `data` gồm `purchaseId` là UUID do User Service cấp, `status: PENDING` và `payment`. Cấu trúc `payment` phụ thuộc cổng thanh toán.

<a id="membership-purchase-get"></a>

## GET /api/v1/users/me/membership/purchases/{purchaseId}

Tra cứu bằng `purchaseId` và người mua từ phiên đăng nhập. Response thiết kế dùng HTTP 200 với `data.purchaseId` và `data.status`. `SUCCEEDED` có nghĩa hạn VIP đã được cập nhật và transaction đã commit. Client đọc hạng hiệu lực và hạn hiện tại từ [GET hồ sơ](user-wallet-reads.md#wallet-profile-get).

Ví dụ phản hồi đơn đã áp dụng. Mã `MEMBERSHIP_PURCHASE_GET_SUCCESS` dùng để minh họa.

```json
{
  "success": true,
  "messageCode": "MEMBERSHIP_PURCHASE_GET_SUCCESS",
  "message": "Lấy trạng thái đơn mua VIP thành công",
  "data": {
    "purchaseId": "79d2ce9c-b394-49a5-aeb8-37a174887e3c",
    "status": "SUCCEEDED"
  }
}
```

## Xác nhận thanh toán và tính hạn

1. Xác minh kết quả thanh toán thành công trên backend. Có thể dùng chung cơ chế xác minh với nạp tiền, đồng thời đối chiếu mục đích mua VIP, mã đơn, giá đã lưu và VND. Đơn VIP dùng luồng thanh toán riêng với ví cọc.
2. Khóa đơn và user trong cùng transaction. Nếu đơn đã `SUCCEEDED` và nhận lại xác nhận của giao dịch đã áp dụng, dùng kết quả đã ghi. Một đơn chỉ được áp dụng một lần.
3. Xác định mốc tính hạn sau khi khóa. Nếu `MembershipTier = VIP` và `VipExpiredAt` còn trong tương lai, cộng thời hạn gói vào hạn hiện tại. Với hạng `FREE` hoặc hạn VIP đã qua hay vừa chạm mốc hết hạn, cộng thời hạn gói từ thời điểm áp dụng giao dịch. Ví dụ VIP còn 10 ngày và mua thêm gói 30 ngày thì còn 40 ngày.
4. Cập nhật `MembershipTier = VIP`, lưu `VipExpiredAt` mới, ghi mã tham chiếu thanh toán và chuyển đơn sang `SUCCEEDED` trong cùng transaction.

Hồ sơ trả hạng hiệu lực `FREE` sau khi VIP hết hạn và hiển thị ngày hết hạn đã lưu. [Hợp đồng hồ sơ](user-wallet-reads.md#wallet-profile-get)

Hợp đồng lấy gói từ Admin, báo cáo doanh thu, chi tiết xác minh thanh toán và hợp đồng endpoint callback/webhook (bổ sung vào [OpenAPI thiết kế](user-wallet-design.yaml) sau khi chọn cổng), mã phản hồi và trạng thái thất bại hoặc hết hạn thuộc [quyết định còn mở](../decisions/open-decisions.md#membership-purchase-pending). [Mô hình lưu đơn](../design/data-model.md#membership-purchase-storage)
