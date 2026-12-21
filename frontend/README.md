# IFD Frontend

Vue 3 + Vite static frontend theo giao diện dashboard/hợp đồng đã duyệt.

## Chạy local

```bash
npm install
npm run dev
```

Mở `http://localhost:5174`.

Bản hiện tại chạy bằng mock data trong `src/mocks/` để review UI trước khi nối backend thật.

Tài khoản mock:

- `admin.demo` / `Demo@12345`
- `leader.team1` / `Demo@12345`
- `member.team1` / `Demo@12345`

## Kiểm tra

```bash
npm run test:unit
npm run build
```

`dist/` là static output để deploy sau reverse proxy `/service` về Spring Boot.
