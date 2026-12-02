# กติกากลางของทุก endpoint

## รูป response

สำเร็จ:
```json
{ "success": true, "message": "OK", "data": { } }
```

รายการแบ่งหน้า (`data` เป็นหน้าข้อมูล, `page` เริ่มที่ 1):
```json
{ "success": true, "message": "OK", "data": { "items": [ ], "page": 1, "size": 20, "total": 135, "totalPages": 7 } }
```

ผิดพลาด (`code` เป็นรหัสให้หน้าเว็บแยกกรณี ถ้ามีหลาย field ผิดจะรวมใน `message` คั่นด้วย `; `):
```json
{ "success": false, "message": "name: must not be blank", "code": "VALIDATION_ERROR" }
```
trace id อยู่ใน header `X-Trace-Id` และ log

## Error ที่เกิดได้กับทุก endpoint

| status | code | เมื่อ |
|---|---|---|
| 400 | VALIDATION_ERROR | ข้อมูลที่ส่งมาไม่ถูกต้อง |
| 401 | UNAUTHORIZED | ยังไม่ได้ล็อกอิน |
| 403 | FORBIDDEN | ไม่มีสิทธิ์ |
| 404 | NOT_FOUND | ไม่พบข้อมูล |
| 429 | RATE_LIMITED | เรียกถี่เกินกำหนด พร้อม header `Retry-After` |
| 500 | INTERNAL_ERROR | ข้อผิดพลาดของระบบ |

## Pagination

query: `page` (เริ่ม 1, ค่าเริ่มต้น 1), `size` (1-100, ค่าเริ่มต้น 20), `sort` (เฉพาะ endpoint ที่รองรับ)

## Idempotency

endpoint ที่มี `@Idempotent` ต้องส่ง header `Idempotency-Key` (UUID) ส่งซ้ำด้วย body เดิมจะได้ response เดิมพร้อม header `Idempotent-Replayed: true`
- 409 `IDEMPOTENCY_KEY_IN_PROGRESS` คำขอเดิมยังทำงานอยู่
- 422 `IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_BODY` ใช้ key เดิมกับ body ต่างกัน

## Rate limit

header ตอบกลับ `X-RateLimit-Limit`, `X-RateLimit-Remaining`; เกินแล้วได้ 429 พร้อม `Retry-After` (วินาที)
