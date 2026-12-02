# Eventsky Service Systems — Standard การพัฒนา

โปรเจกต์ backend อยู่ที่ `backend/` (Spring Boot 4 / Java 21 / Maven / PostgreSQL + Flyway)
ทุกครั้งที่ implement ให้ทำตามไฟล์นี้ทั้งหมด และตาม `.claude/software_engineering_ipo_agent_persona.md`

## 1. ตั้งชื่อ branch

แตกจาก `develop` เสมอ รูปแบบ `<ชนิด>/<ชื่อ-branch>` (งานตาม requirement ใช้ `<ชนิด>/REQ-<เลข>-<รายละเอียด>`)

| ชนิด | ใช้เมื่อ |
|---|---|
| `feature/` | api ใหม่ |
| `update/` | อัปเดต api เดิม |
| `defect/` | api พัง / แก้ defect |
| `refactor/` | รื้อโครงสร้าง |

merge เข้า `develop` ผ่าน Pull Request เท่านั้น (ต้องผ่าน CI unit-test)

## 2. ขั้นตอนทำ endpoint (ครบ 7 ข้อ ห้ามข้าม)

1. **รับคำสั่ง** — อ่านสิ่งที่ผู้ใช้สั่งให้ครบ
2. **ตั้งคำถามจน clear** — ถามเรื่องที่ตัดสินใจเองไม่ได้ (role ที่เรียกได้, validation, ข้อมูลที่คืน, กรณี error, ต้องมี migration ไหม) ห้ามเดา
3. **Implement endpoint** ตามหัวข้อ 3
4. **Unit test ให้ผ่าน** ตามหัวข้อ 4 (`scripts/test-modules.sh <module>`)
5. **Swagger UI** ตามหัวข้อ 5
6. **Commit** ตามหัวข้อ 6 (ผู้ใช้ตรวจแล้ว commit เอง)
7. **เขียนเอกสาร** `docs/endpoints/<module>.md` ตามหัวข้อ 7

## 3. มาตรฐานโค้ด

โครง package: `com.eventsky.app.modules.<module>/{controller,service,repository,entity,dto,constant,mapper,event,config}`
ส่วนใช้ร่วม: `config/` (SecurityConfig, OpenApiConfig, filter, handler ของ security) และ `common/` (response, exception, idempotency, ratelimit, pagination, audit, security, constant)

- **เขียนน้อยที่สุด / ใช้ซ้ำ** — หาของเดิมก่อนเขียนใหม่ (`ApiResponse`, `PageQuery`, `BusinessException`, `@Idempotent`, `AuditService`)
  ถ้าโค้ดเดียวกันโผล่ครั้งที่ 2 ให้ดึงเป็น method/utility ใน `common/` ห้าม copy
- **แยกตามงาน** — หนึ่งงาน (use case) ต่อหนึ่ง service เมื่อ logic ยาว ถ้า service ใหญ่ให้แยกงานย่อยเป็น service เล็ก (เช่น `AuthService` เรียง `UserService` + `VerificationTokenService`) เหมือน module ใน Homglai
- **Controller บาง** — รับ request, validate, เรียก service, ห่อด้วย `ApiResponse.ok(...)` ไม่มี logic
- **Service** — logic ทั้งหมด, `@Transactional(readOnly = true)` สำหรับ read, ผิดกติกาให้ throw `BusinessException`
- **Lombok** — ใช้ `@Getter`, `@NoArgsConstructor(access = PROTECTED)` กับ entity และ `@RequiredArgsConstructor` กับ service/controller ที่มี constructor เดียว (ตั้งค่า annotation processor ใน `pom.xml` แล้ว)
- **Dto เป็น `record`** + annotation validation ไม่ส่ง entity ออก API แปลง entity เป็น DTO ด้วย `static from(...)` ใน record
- **Logic อยู่ใน Java** — ไม่เขียน business logic ด้วย PL/pgSQL (ยกเว้น `reject_modification()` ที่กัน audit/ledger ถูกแก้)
- **สไตล์เดียวกันทั้งโปรเจกต์** — ตรงไปตรงมา: for/if ธรรมดา ตัวแปรชื่อเต็ม หลีกเลี่ยง stream ซ้อนหลายชั้น, ternary ซ้อน
- **ชื่อ** — class `PascalCase` เอกพจน์ entity ไม่ต่อท้าย Entity (`Event`, `User`) service ต่อท้าย Service (`OrderService`), method/ตัวแปร `camelCase`, constant `UPPER_SNAKE` ห้ามตัวย่อสั้น ๆ
- **Security** — ทุก controller ใส่ `@PreAuthorize` ระบุ role, อย่าเชื่อ input จาก client
- **ฐานข้อมูล** — แก้ schema ด้วย Flyway `V<n>__ชื่อ.sql` เท่านั้น ห้ามแก้ไฟล์ migration ที่ merge แล้ว
- **Comment** — ประโยคสั้น ๆ บอกว่า class / method / block ทำอะไร ไม่อธิบายซ้ำสิ่งที่โค้ดบอกอยู่แล้ว

## 4. Unit test

- ทุก endpoint ต้องมี test ที่ `backend/src/test/java/com/eventsky/app/modules/<module>/{controller,service}/`
- `XControllerTest` (MockMvc standalone, mock service): ตรวจ status, รูป response, validation ผิด, error จาก service
- `XControllerSecurityTest` (แยกไฟล์): ตรวจสิทธิ์ role ถูก/ผิด และไม่ล็อกอิน
- Service test: ตรวจ logic ทั้งทางสำเร็จและทาง error
- ใช้ fixture ร่วมถ้ามี อย่าสร้างข้อมูลซ้ำ ๆ
- รัน: `scripts/test-modules.sh <module>` (`core` = common, config, db) ต้องผ่านก่อน commit (pre-commit รันให้เอง)
- ลง hook ครั้งแรก: `scripts/install-hooks.sh`

## 5. Swagger UI

ทุก endpoint ต้องอ่านเข้าใจได้จากหน้า Swagger โดยไม่ต้องเปิดโค้ด
- เขียนคำอธิบายทุกอย่างใน Swagger (`summary`, `description`, `@Schema(description)`, `@ApiResponse`) เป็นภาษาไทย ส่วนชื่อ field, `code` ของ error และ `example` คงเป็นอังกฤษ
- Controller: `@Tag(name = "...")`
- แต่ละ method: `@Operation(summary = "...")`, `@ApiResponse` ของ status ที่เป็นไปได้
- `@Parameter(description = "...")` ให้ query/path param ที่ไม่สื่อความหมายในตัวเอง
- Dto: `@Schema(description = "...", example = "...")` ที่ field
- error 400/401/403/404/429/500, header `Idempotency-Key` และ param `page/size/sort` ถูกเติมให้อัตโนมัติโดย `OpenApiConfig`

## 6. Commit

- แยก commit ตามขั้นตอน (migration → entity → service → controller → test → docs) แต่ละ commit ต้อง compile ได้
- รูปแบบ: `<type>(<scope>): <สรุปสั้น> (REQ-xx)` — type: `feat` `fix` `refactor` `test` `docs` `chore` `style`
- **ห้ามมีชื่อ Claude / AI / Co-Authored-By ในข้อความ commit และ PR**
- ห้าม `git add .` — add เฉพาะไฟล์ที่ตั้งใจ, ห้าม commit `.env` / secret

## 7. เอกสาร endpoint

ไฟล์ `docs/endpoints/<module>.md` (หนึ่งไฟล์ต่อ module) กติกากลางอยู่ที่ `docs/endpoints/common.md` เพิ่มหัวข้อต่อ endpoint ตามแม่แบบ:

```
## <METHOD> <path>
- ทำอะไร: ...
- สิทธิ์: role ที่เรียกได้
- Request: query / path / body (ตาราง field, ชนิด, จำเป็นไหม)
- Response: ตัวอย่าง JSON
- Error: status + code + เงื่อนไข
- REQ: REQ-xx
```
