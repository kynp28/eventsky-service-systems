# งาน run-local (รัน Spring Boot บนเครื่องไม่ได้)

สถานะ: ปิดแล้ว ผู้ใช้แจ้งว่ารันได้

## ตัดสินใจแล้ว
- สาเหตุ: `DB_HOST=postgres` (ชื่อ service ใน Docker network) ใช้ได้เฉพาะเมื่อแอปรันในคอนเทนเนอร์ รันบนเครื่องต้องเป็น `localhost`
- `docker-compose.yml` ตั้ง `DB_HOST: postgres` ให้คอนเทนเนอร์ backend ไว้เองแล้ว จึงแก้ `.env` และ `.env.example` เป็น `localhost` ได้โดยไม่กระทบการรันผ่าน Docker

## ที่ทำแล้ว
- แก้ `DB_HOST` ใน `.env.example` เป็น `localhost` พร้อมคอมเมนต์ (ยังไม่ commit, ค้างใน working tree) และใน `.env` (ผู้ใช้อนุญาต แก้เฉพาะบรรทัดเดียว)
- พบรอบสองที่ล้มเพราะพอร์ต 8080 ถูกอินสแตนซ์เดิมจับ (java.exe ที่ Maven เปิด) ไม่ใช่โค้ด

- 12-02 (รอบสอง): รันไม่ได้อีก สาเหตุไม่ใช่โค้ด: container `eventsky-postgres` ทำงานแต่หลุดจาก network (Networks ว่าง) และไม่เปิดพอร์ต 5432 ต่อจากเครื่องไม่ได้ ส่วน container `eventsky-backend` (restart: always) วนตายด้วย UnknownHostException: postgres แก้ด้วย `docker compose down` (ไม่ใส่ `-v` เพื่อคง volume) แล้ว `docker compose up -d postgres` (ไม่เปิด backend เพราะชนพอร์ต 8080 กับแอปที่รันบนเครื่อง) ผู้ใช้แจ้งว่ารันได้แล้ว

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
| 4 | Docker Desktop อาจทำ container หลุด network อีกหลังเครื่องหลับหรือรีสตาร์ต WSL อาการ: localhost:5432 ต่อไม่ได้ทั้งที่ docker ps เห็น Up ตรวจด้วย `docker compose ps` ว่าคอลัมน์ PORTS มี 0.0.0.0:5432->5432 | ผู้ใช้ (ใช้คำสั่งในหัวข้อไทม์ไลน์) |
| 5 | container `eventsky-backend` ของ compose ตั้ง restart: always ถ้าเปิดไว้จะชนพอร์ต 8080 กับแอปบนเครื่อง ตอนพัฒนาใช้ `docker compose up -d postgres` เท่านั้น | ผู้ใช้ |

## env ที่ต้องมี (ชื่อเท่านั้น)
SPRING_PROFILES_ACTIVE, SERVER_PORT, DB_HOST, DB_PORT, DB_NAME, DB_USER, DB_PASSWORD, DB_HOST_PORT, TZ

## ไทม์ไลน์
- 12-01: ผู้ใช้รันไม่ได้ ผมอ่าน log พบ UnknownHostException แก้ `.env.example` และ `.env`, รันได้ ต่อมารอบที่ล้มเพราะพอร์ตชน
