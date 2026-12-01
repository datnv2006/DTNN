# fake-sms-gateway — gateway SMS GIẢ cho DEV

Đóng vai một nhà cung cấp SMS brandname: nhận tin qua HTTP, **không gửi đi đâu**. Mỗi tin được ghi
thành một dòng JSON vào file `sms-yyyy-MM-dd.jsonl`, để bên tích hợp kiểm lại được tin của mình.

- Trang xem tin: <http://10.15.24.72:8105/>
- notify-service gọi qua mạng `dtnn-net`: `http://fake-sms-gateway-api:8105/api/v1/messages`
- File nằm trong volume Docker `fake-sms-data` (mount `/data`), giữ lại qua các lần deploy.

## API

| Method | Path | Ghi chú |
|---|---|---|
| POST | `/api/v1/messages` | Body JSON bất kỳ. Số lấy từ `to\|phone\|msisdn`, nội dung từ `message\|content\|text`, brandname từ `brandname\|sender` |
| GET | `/api/v1/messages?date=&phone=&requestId=&q=&limit=` | Tin của một ngày (mặc định hôm nay), mới nhất trước |
| GET | `/api/v1/messages/file?date=` | Tải nguyên file JSONL |

Phản hồi thành công: `{"code":0,"message":"OK…","data":{"messageId":"FAKE-…","status":"ACCEPTED"}}`.

## Giả lập lỗi theo số điện thoại

| Số kết thúc | Kết quả | notify-service ghi |
|---|---|---|
| `0000` | HTTP 200, `code=1`, không có `data` | FAILED (RESULT_CHECK `$.data.messageId` rỗng) |
| `9999` | HTTP 503 | FAILED |
| thiếu số / nội dung | HTTP 400, `code=2` | FAILED |

Đổi hậu tố bằng `FAKE_SMS_FAIL_SUFFIX` / `FAKE_SMS_UNAVAILABLE_SUFFIX`.

## Khai cho notify-service

Điểm kết nối `FAKE_SMS_GATEWAY` (ITG_ENDPOINT, loại `EXTERNAL_SEND`):

```json
{
  "code": "FAKE_SMS_GATEWAY",
  "baseUrl": "http://fake-sms-gateway-api:8105",
  "path": "/api/v1/messages",
  "httpMethod": "POST",
  "contentType": "application/json",
  "headerTemplate": "{\"X-Request-Id\":\"${input.requestId}\"}",
  "requestTemplate": "{\"brandname\":\"DTNN\",\"to\":\"${input.phone}\",\"message\":\"${input.content?json_string}\"}",
  "responseExtract": "{\"providerMessageId\":\"$.data.messageId\",\"providerStatus\":\"$.data.status\"}",
  "resultCheck": "$.data.messageId"
}
```

Thêm dòng `AP_DOMAIN` `NOTIFY_SMS_ENDPOINT` = `FAKE_SMS_GATEWAY` để hiện trong ô *Đường gửi* của template.

**Không dùng ngoài DEV**: không xác thực, ai gọi được cổng 8105 đều đọc được mọi tin.
