# งาน run-local (รัน Spring Boot บนเครื่องไม่ได้)

สถานะ: ปิดแล้ว ผู้ใช้แจ้งว่ารันได้

## ตัดสินใจแล้ว
- สาเหตุ: `DB_HOST=postgres` (ชื่อ service ใน Docker network) ใช้ได้เฉพาะเมื่อแอปรันในคอนเทนเนอร์ รันบนเครื่องต้องเป็น `localhost`
- `docker-compose.yml` ตั้ง `DB_HOST: postgres` ให้คอนเทนเนอร์ backend ไว้เองแล้ว จึงแก้ `.env` และ `.env.example` เป็น `localhost` ได้โดยไม่กระทบการรันผ่าน Docker

## ที่ทำแล้ว
- แก้ `DB_HOST` ใน `.env.example` เป็น `localhost` พร้อมคอมเมนต์ (ยังไม่ commit, ค้างใน working tree) และใน `.env` (ผู้ใช้อนุญาต แก้เฉพาะบรรทัดเดียว)
- พบรอบสองที่ล้มเพราะพอร์ต 8080 ถูกอินสแตนซ์เดิมจับ (java.exe ที่ Maven เปิด) ไม่ใช่โค้ด

## ตาราง commit
| commit | ข้อความ |
|---|---|
| (ยังไม่มี) | `.env.example` ยังไม่ถูก commit |

## ค้าง/ความเสี่ยง
| ข้อ | รายละเอียด | ผู้ทำ |
|---|---|---|
| 1 | `.vscode/launch.json` มี configuration ที่ 2 และ 3 ของโปรเจกต์เก่า (`com.event.backend.BackendApplication`, projectName `backend`) | ผู้ใช้ตัดสินใจลบ |
| 2 | `.env.example` ที่แก้ยังไม่ commit | ผู้ใช้ |
| 3 | log มี "Using generated security password" เพราะ SecurityConfig ยังไม่มี user (ตั้งใจ รอโมดูล auth) | ตอนทำ auth |

## env ที่ต้องมี (ชื่อเท่านั้น)
SPRING_PROFILES_ACTIVE, SERVER_PORT, DB_HOST, DB_PORT, DB_NAME, DB_USER, DB_PASSWORD, DB_HOST_PORT, TZ

## ไทม์ไลน์
- 12-01: ผู้ใช้รันไม่ได้ ผมอ่าน log พบ UnknownHostException แก้ `.env.example` และ `.env`, รันได้ ต่อมารอบที่ล้มเพราะพอร์ตชน
