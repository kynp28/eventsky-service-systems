# งาน response-error (REQ-1 / F01 Response และ Error มาตรฐาน)

Branch: `feature/REQ-1-response-error` | สถานะ: merge เข้า develop แล้ว (PR #2, 58a5751)

## ตัดสินใจแล้ว
- สำเร็จ `{success, data, meta}` ผิดพลาด `{success, error:{code, message, detail, traceId}}` ไม่แสดง stack trace
- key ใช้เอกพจน์ตามกฎ persona: `detail`, `totalItem`, `totalPage` (api-design.md ยังเขียน details, totalItems, totalPages)
- ตัด field `timestamp` ออก
- traceId มาจาก MDC ที่ `TraceIdFilter` ตั้งก่อน Security chain (รับ X-Trace-Id จาก client เมื่อเป็นรูปแบบปลอดภัย)
- `GlobalExceptionHandler` สืบทอด `ResponseEntityExceptionHandler` เพื่อให้ 404, 405, 415, JSON พัง ไม่ตกเป็น 500

## ที่ทำแล้ว
- ApiResponse, ApiMeta, ApiError, ApiErrorDetail, TraceConstant, TraceIdFilter, GlobalExceptionHandler (BaseException, validation รายฟิลด์, ConstraintViolation, 401, 403, 5xx พร้อม log traceId)
- เทสต์: ApiResponseTest, TraceIdFilterTest, GlobalExceptionHandlerTest
- แก้ตามรีวิว: log เมื่อ Spring ตอบ 5xx ผ่าน handler, ลบเทสต์ที่แค่ตรวจ getter ของ record

## ตาราง commit
| commit | ข้อความ |
|---|---|
| 2e773a1 | feat(response): เปลี่ยน ApiResponse เป็นโครง meta และ error พร้อม traceId (REQ-1) |
| 1dd8113 | feat(config): เพิ่ม TraceIdFilter สร้างและส่ง traceId ทุก response (REQ-1) |
| da2122e | feat(exception): ให้ GlobalExceptionHandler แปลง error ทุกชนิดเป็นโครง error พร้อม detail รายฟิลด์ (REQ-1) |
| e58ca72 | fix(exception): เขียน log เมื่อ Spring ตอบ error 5xx ผ่าน handler พร้อม traceId (issue-review) |
| 267cdbc | test(response): ลดเทสต์ ApiResponse ที่แค่ตรวจ getter ของ record (issue-review) |

## ค้าง/ความเสี่ยง
| ข้อ | รายละเอียด | ผู้ทำ |
|---|---|---|
| 1 | 401 และ 403 ที่เกิดใน Security filter chain ยังเป็นรูปแบบเริ่มต้นของ Spring Security ไม่ใช่ ApiResponse (ต้องเพิ่ม authenticationEntryPoint และ accessDeniedHandler) | REQ-5 |
| 2 | 403 ของ AccessDeniedException ตอบ 403 เสมอ ผู้ใช้ที่ยังไม่ล็อกอินบน endpoint permitAll ที่มี @PreAuthorize จะได้ 403 แทน 401 | ตอนทำโมดูล auth |
| 3 | ConstraintViolationException ส่ง propertyPath (ชื่อ method และ argument) ออกไปหา client | เมื่อมี endpoint ใช้จริง |
| 4 | HandlerMethodValidationException ตอบ 400 แต่ไม่มี detail รายฟิลด์ | เมื่อมี endpoint ใช้จริง |
| 5 | รหัส error ใน GlobalExceptionHandler (UNAUTHORIZED, FORBIDDEN, INTERNAL_ERROR) ยังเป็นข้อความตรงๆ ไม่ใช่ค่าคงที่ | ไม่เร่ง |

## env ที่ต้องมี (ชื่อเท่านั้น)
ไม่มี

## ไทม์ไลน์
- 12-01: เขียนโค้ด รีวิว แก้ตามรีวิว (5 commit) | 12-02: merge PR #2 เข้า develop, CI ผ่านตามที่ผู้ใช้แจ้ง (บน PR ของ REQ-3 ซึ่งรวมโค้ดนี้)
