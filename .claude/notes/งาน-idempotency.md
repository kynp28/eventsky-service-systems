# งาน idempotency (REQ-3 / F03 Idempotency-Key)

Branch: `feature/REQ-3-idempotency-key` | สถานะ: merge เข้า develop แล้ว (PR #4, 1b86d54) CI ผ่านตามที่ผู้ใช้แจ้ง

## ตัดสินใจแล้ว
- header `Idempotency-Key` บังคับ (ไม่ส่ง 400) ต้องเป็น UUID คีย์เก็บ 24 ชั่วโมง แปลงเป็นตัวพิมพ์เล็ก
- body ต่างกันตอบ 422 `IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_BODY` ยังทำงานอยู่ตอบ 409 `IDEMPOTENCY_KEY_IN_PROGRESS` ตรวจ body ก่อนตรวจ in-progress
- เก็บเฉพาะผล 2xx (4xx และ 5xx ส่งใหม่ด้วยคีย์เดิมได้) ส่งซ้ำตอบผลเดิมพร้อม `Idempotent-Replayed: true`
- ตารางกลาง `idempotency_record` ผ่าน `V2__idempotency_record.sql` ขอบเขตคีย์ = ผู้ใช้ + method + path + key
- ติด endpoint ด้วย `@Idempotent` ผ่าน `IdempotencyFilter` (เก็บ body และ response เฉพาะ POST/PUT/PATCH/DELETE ที่เป็น JSON หรือไม่ระบุ Content-Type, body เกิน 1 MB ตอบ 413) และ `IdempotencyInterceptor`
- `orders.idempotency_key` ใน V1 คงไว้เป็นอีกชั้นหนึ่ง
- ยังไม่มีผู้ใช้ล็อกอิน: ขอบเขตผู้ใช้เป็นค่าว่างเมื่อไม่ล็อกอิน

## ที่ทำแล้ว
- `common/idempotency/`: Idempotent, IdempotencyStatus, IdempotencyKeyRef, IdempotencyRecord, IdempotencyRecordRepository, IdempotencyService, CachedBodyRequest, IdempotencyFilter, IdempotencyInterceptor
- แก้ WebMvcConfig, ErrorCodeConstant, เพิ่ม IdempotencyConstant, V2 migration
- เทสต์ 45 เคส (Service 12, Filter 7, Interceptor 15, Endpoint 9, WebMvcConfig 2) พร้อม InMemoryIdempotencyRecordRepository
- แก้ตามรีวิว: filter ข้าม body ที่ไม่ใช่ JSON และ GET, ตอบ 415 แทน 500, คีย์ตัวพิมพ์เล็ก
- ข้อผิดพลาดของผม: import `InvalidMediaTypeException` ผิด package (ที่ถูกคือ `org.springframework.http`) ทำให้ CI compile ไม่ผ่าน แก้แล้วใน bc6b373

## ตาราง commit
| commit | ข้อความ |
|---|---|
| ef07388 | feat: Implement idempotency handling for requests (ผู้ใช้ commit) |
| bc6b373 | fix(idempotency): remove unused import for InvalidMediaTypeException (ผู้ใช้ commit) |

## ค้าง/ความเสี่ยง
| ข้อ | รายละเอียด | ผู้ทำ |
|---|---|---|
| 1 | ผลไม่ atomic กับงานจริง ถ้า complete() ล้ม แอปดับ หรือ handler นานเกิน 5 นาที ส่งซ้ำจะทำงานซ้ำ ต้องใช้ `orders.idempotency_key` (UNIQUE) เป็นด่านสุดท้ายใน service ของ POST /orders | ตอนสร้าง endpoint orders |
| 2 | ยังไม่มี endpoint จริงที่ใช้ @Idempotent (POST /orders, /orders/{id}/payments, /orders/{id}/refunds) | REQ ของ orders |
| 3 | ไม่มีงานลบรายการหมดอายุ ตารางโตเรื่อยๆ | ต้องมี scheduler |
| 4 | ขอบเขตผู้ใช้ที่ไม่ล็อกอินเป็นค่าว่าง สอง client ใช้คีย์และ body เดียวกันจะได้ผลของกันและกัน (ยังไม่กระทบ เพราะ endpoint เป้าหมายต้องล็อกอิน) | ตอนทำ auth |
| 5 | `response_body` เก็บข้อความธรรมดา (อาจมี QR หรือ URL ชำระเงิน) | ตัดสินใจภายหลัง |
| 6 | query string ไม่อยู่ในขอบเขตคีย์ และค่ายาวเกินคอลัมน์ (scope_user 150, request_path 300) ถูกฐานข้อมูลปฏิเสธเป็น 500 | ไม่เร่ง |
| 7 | Swagger ไม่แสดง header Idempotency-Key | งาน Swagger ต่อไป |
| 8 | ยังไม่ยืนยันว่า V2 รันและ entity ตรงตารางบนฐานข้อมูลจริง (Hibernate validate) | ผู้ใช้เมื่อเริ่มแอป |
| 9 | ใน branch REQ-4: `IdempotencyFilter` ถูกย้ายจาก bean ระดับ container ไปอยู่ใน Security chain หลัง `AuthorizationFilter` (ไม่เป็น `@Component` แล้ว) ยังไม่พิสูจน์ด้วยการเริ่มแอปว่า replay ยังทำงาน | ผู้ใช้ทดสอบเมื่อมี endpoint @Idempotent |

## env ที่ต้องมี (ชื่อเท่านั้น)
ไม่มี

## ไทม์ไลน์
- 12-01: ตกลง 3 ข้อ เขียนโค้ด | 12-02: รีวิว 2 รอบ, CI ล้มที่ import แล้วแก้, merge PR #4 เข้า develop
