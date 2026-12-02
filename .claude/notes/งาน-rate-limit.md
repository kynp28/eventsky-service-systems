# งาน rate-limit (REQ-4 / F04 Rate limit)

Branch: `feature/REQ-4-rate-limit` (แตกจาก develop 99cb2c6) | สถานะ: เขียนเสร็จ ยังไม่ commit ยังไม่ได้รันเทสต์

## ตัดสินใจแล้ว
- หมวด AUTH = `/api/v1/auth/**` 10 ครั้ง/นาที/IP, PUBLIC_SEARCH = GET `/api/v1/events/**` และ GET `/api/v1/categories` 60 ครั้ง/นาที/IP, DEFAULT = ที่เหลือ 300 ครั้ง/นาที ต่อผู้ใช้ที่ล็อกอิน (ไม่ล็อกอินนับต่อ IP)
- IP อ่านจาก `getRemoteAddr()` ไม่เชื่อ X-Forwarded-For
- ตัวนับอยู่ในหน่วยความจำ (token bucket) หลายอินสแตนซ์นับแยกกัน
- ตั้งจำนวนใน `application.yml` ที่ `eventsky.rate-limit.*` ปิดได้ด้วย `enabled: false`
- เกินขีดจำกัด: 429 `RATE_LIMITED` + `Retry-After`, `X-RateLimit-Limit`, `X-RateLimit-Remaining` ผ่าน `BaseException` ให้ `GlobalExceptionHandler` เรนเดอร์
- ข้อยกเว้น: `/actuator/**`, `/swagger-ui/**`, `/v3/api-docs/**`
- ต่างจากที่ตกลงไว้: ตัว filter อยู่ใน Security chain หลัง `AnonymousAuthenticationFilter` ไม่ใช่ก่อน Security chain เพราะ "นับต่อผู้ใช้" ต้องรู้ตัวผู้ใช้

## ที่ทำแล้ว
- `common/ratelimit/`: RateLimitCategory, RateLimitProperty, RateLimitResult, RateLimiter, RateLimitFilter
- แก้ `SecurityConfig` (ใส่ filter), `ErrorCodeConstant` (RATE_LIMITED), `application.yml`
- แก้ตามรีวิวรอบแรก: ถ้า resolver เรนเดอร์ 429 ไม่ได้ ตอบ `sendError(429)` แทน 200 ว่าง, เพิ่มเทสต์ที่ใช้ resolver ตัวจริงกับ `GlobalExceptionHandler`, เปลี่ยนชื่อ `RateLimitProperties` เป็น `RateLimitProperty` ตามกฎเอกพจน์
- รีวิวรอบ 2: แก้การยกเว้น path ให้ตรงชื่อหรือตามด้วย `/` (กัน `/actuator-admin` หลุดจากการจำกัด)
- ลำดับ filter: `IdempotencyFilter` ไม่เป็น bean แล้ว `SecurityConfig` เพิ่มหลัง `AuthorizationFilter` (บัฟเฟอร์ body เฉพาะ request ที่ผ่านการจำกัดและสิทธิ์แล้ว) เหลือ `TraceIdFilter` เป็น filter ระดับ container ตัวเดียว
- log WARN เมื่อปฏิเสธ 429 ครั้งแรกของช่วงที่ถูกปฏิเสธต่อเนื่อง (`RateLimitResult.firstRejection`) ไม่ log ทุก request
- เทสต์ 27 เคส: RateLimiterTest 7, RateLimitFilterTest 16, RateLimitPropertyTest 2, RateLimitResponseTest 2

## ตาราง commit
| commit | ข้อความ |
|---|---|
| f6ba854 | Implement rate limiting functionality with RateLimitFilter, RateLimiter, and associated classes (ผู้ใช้ commit) |

หมายเหตุ: แอปเริ่มได้บนเครื่องผู้ใช้ (ผู้ใช้แจ้ง 12-02 หลังแก้ Docker ที่หลุด network ดู `งาน-run-local.md`) แปลว่าการเพิ่ม filter สองตัวใน SecurityConfig ไม่ทำให้แอปเริ่มไม่ได้ ยังไม่เห็นผลเทสต์ 27 เคสและผลยิง curl ของ 429

## ค้าง/ความเสี่ยง
| ข้อ | รายละเอียด | ผู้ทำ |
|---|---|---|
| 1 | ยังไม่ได้ compile และรันเทสต์ 27 เคส | ผู้ใช้ |
| 2 | ยังไม่เห็นว่าแอปเริ่มได้หลังเพิ่ม filter สองตัวใน SecurityConfig (เสี่ยง circular dependency กับ HandlerExceptionResolver) และ 429 เป็น ApiResponse จริงบนแอปที่รัน กับ replay ของ Idempotency-Key ยังทำงานหลังย้ายลำดับ filter | ผู้ใช้ทดสอบด้วย curl |
| 3 | ตัวนับไม่มีเพดานจำนวนคีย์ ผู้โจมตีหมุน IP (IPv6) ทำให้ map โตได้ก่อนรอบกวาด 1 นาที | ตัดสินใจภายหลัง |
| 4 | GET `/api/v1/events/**` ของผู้จัดที่ล็อกอิน (manage, orders, reports) ถูกนับ 60 ครั้ง/นาที/IP ตามที่ตกลง ผู้ใช้หลัง NAT ใช้โควตาร่วมกัน | ตัดสินใจภายหลัง |
| 5 | หลัง reverse proxy ทุกคนจะเป็น IP ของ proxy ต้องตั้ง forward headers อย่างปลอดภัยก่อนใช้จริง | ก่อน deploy |
| 6 | Swagger ไม่แสดง response 429 (ต้องแก้ OpenApiConfig และ OpenApiConfigTest) | งานต่อไป |
| 7 | ตัวนับหายเมื่อรีสตาร์ต และไม่ใช้ร่วมกันข้ามอินสแตนซ์ | ยอมรับตามที่ตกลง |
| 8 | log เมื่อปฏิเสธมี key ซึ่งมี IP หรือชื่อผู้ใช้ (ข้อมูลส่วนบุคคลตาม PDPA) ต้องตัดสินใจนโยบายเก็บ log | ก่อน deploy |

## env ที่ต้องมี (ชื่อเท่านั้น)
ไม่เพิ่ม env ใหม่ (ตั้งผ่าน `eventsky.rate-limit.enabled`, `public-search-per-minute`, `auth-per-minute`, `default-per-minute` ใน application.yml)

## ไทม์ไลน์
- 12-02: ตกลง 3 ข้อ, รอ merge REQ-1 ถึง REQ-3 เข้า develop, แตก branch และเขียนโค้ด, รีวิวรอบแรก พบ 2 ข้อที่ควรแก้, แก้ตามรีวิวพร้อมเปลี่ยนชื่อเป็นเอกพจน์, รีวิวรอบ 2 พบ 3 ข้อ, ผู้ใช้สั่งแก้ให้ผ่าน แก้ครบ 3 ข้อ (การยกเว้น path, ลำดับ filter, log การปฏิเสธ)
