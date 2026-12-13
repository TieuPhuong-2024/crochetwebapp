# Tiểu Phương Crochet — Backend API (`crochetwebapp`)

Backend REST API cho nền tảng **Tiểu Phương Crochet** (chia sẻ chart móc len miễn phí, bán pattern/sản phẩm, blog, cộng đồng, thanh toán PayPal và quản lý media trên Cloudflare R2).

Tài liệu kiến trúc hệ thống và lộ trình tái cấu trúc xem tại [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

---

## 1. Tech Stack

- **Java**: 21 (bật Virtual Threads qua `spring.threads.virtual.enabled=true`)
- **Framework**: Spring Boot 4.0.6, Spring Security, Spring Data JPA, Spring OAuth2 Client
- **Database**: MySQL 8.x (HikariCP), H2 (in-memory cho test)
- **Migration**: Liquibase (`db/changelog/db.changelog-master.yaml`)
- **Storage**: Cloudflare R2 (AWS SDK v2 S3 client + presigned upload lifecycle)
- **Email**: Brevo REST API v3 (mặc định) hoặc Gmail SMTP
- **Payment**: PayPal Server SDK 2.2.0
- **API Docs**: Springdoc OpenAPI 3 (`springdoc-openapi-starter-webmvc-ui:3.0.2`)
- **Resilience & Cache**: Resilience4j (rate limiter, retry), Caffeine Cache
- **Mapping & Query**: MapStruct 1.6.3, Lombok, Spring Filter (`com.turkraft.springfilter`)
- **Build tool**: Gradle Wrapper (`./gradlew` / `.\gradlew.bat`)

---

## 2. Yêu cầu môi trường (Prerequisites)

- **JDK 21** (khuyến nghị Eclipse Temurin 21)
- **MySQL 8.x** chạy local (hoặc Docker)
- **Docker** (tùy chọn, nếu chạy qua container)
- **Liquibase CLI** (tùy chọn, dùng khi chạy migration thủ công)

Kiểm tra nhanh phiên bản Java:

```bash
java -version
```

---

## 3. Cấu hình biến môi trường

Sao chép file mẫu `.env.example` thành `.env.local` (file `.env.*` đã được `.gitignore` loại trừ):

```bash
cp .env.example .env.local
```

Điền các giá trị cần thiết trước khi khởi động ứng dụng. **Không bao giờ commit secret thật lên Git.**

### Bảng biến môi trường

| Biến | Bắt buộc | Giá trị mặc định | Mô tả |
| --- | --- | --- | --- |
| `ENV` | Không | `dev` | Spring active profile (`local`, `dev`, `prod`) |
| `DB_URL` | `dev` | `jdbc:mysql://localhost:3306/testdb` (`local`) | JDBC URL cho profile `local` và `dev` |
| `DB_DRIVER` | Không | `com.mysql.cj.jdbc.Driver` | JDBC driver class |
| `DB_HOST` | `prod` | — | MySQL host (profile `prod`) |
| `DB_PORT` | `prod` | — | MySQL port (profile `prod`) |
| `DB_NAME` | `prod` | — | Tên database schema (profile `prod`) |
| `DB_USERNAME` | `dev`, `prod` | `root` (`local`) | Tài khoản MySQL |
| `DB_PASSWORD` | `dev`, `prod` | `root` (`local`) | Mật khẩu MySQL |
| `FRONTEND_URL` | Không | `http://localhost:3000` | URL frontend dùng trong email & redirect |
| `ALLOWED_ORIGINS` | Có | — | Danh sách CORS origins (phân tách bằng dấu phẩy) |
| `TOKEN_SECRET` | Có | — | Khóa ký JWT (>= 256-bit / tối thiểu 32 ký tự) |
| `GOOGLE_CLIENT_ID` | Có | — | Google OAuth2 Client ID |
| `GOOGLE_CLIENT_SECRET` | Có | — | Google OAuth2 Client Secret |
| `EMAIL_PROVIDER` | Không | `brevo` | Nhà cung cấp gửi email: `brevo` hoặc `smtp` |
| `BREVO_API_KEY` | Khi dùng `brevo` | *(rỗng)* | API key của Brevo v3 |
| `BREVO_BASE_URL` | Không | `https://api.brevo.com/v3` | Base URL của Brevo API |
| `BREVO_SENDER_EMAIL` | Không | `thamphuong.crochet@gmail.com` | Email người gửi (Brevo) |
| `BREVO_SENDER_NAME` | Không | `Little Crochet` | Tên hiển thị người gửi (Brevo) |
| `EMAIL` | Khi dùng `smtp` | — | Tài khoản Gmail SMTP |
| `APP_PASSWORD` | Khi dùng `smtp` | — | Gmail App Password |
| `R2_ENDPOINT` | Khi dùng upload | *(rỗng)* | Cloudflare R2 S3 endpoint (`https://...`) |
| `R2_ACCESS_KEY` | Khi dùng upload | *(rỗng)* | Cloudflare R2 Access Key |
| `R2_SECRET_KEY` | Khi dùng upload | *(rỗng)* | Cloudflare R2 Secret Key |
| `R2_BUCKET_NAME` | Khi dùng upload | *(rỗng)* | Tên bucket R2 |
| `R2_CDN_URL` | Khi dùng upload | *(rỗng)* | URL CDN public của R2 (`https://...`) |
| `R2_ENVIRONMENT` | Không | `development` (`production` ở `prod`) | Tiền tố thư mục trong bucket (`development` hoặc `production`) |
| `PAYPAL_CLIENT_ID` | Có | — | PayPal REST Client ID |
| `PAYPAL_CLIENT_SECRET` | Có | — | PayPal REST Client Secret |
| `PAYPAL_MODE` | Không | `sandbox` | Chế độ PayPal: `sandbox` hoặc `live` |

---

## 4. Spring Profiles

Cấu hình chung (JPA/Hibernate batching, HikariCP defaults, Liquibase `enabled: false`, OAuth2, Resilience4j, Mail/Brevo, R2, PayPal) nằm tập trung trong `src/main/resources/application.yml`. Mỗi profile chỉ giữ phần ghi đè đặc thù:

- **`local`** (`application-local.yml`): Kết nối MySQL local mặc định (`localhost:3306/testdb`), bật `format_sql` và `use_sql_comments`, pool size `2–10`, leak detection `30s`.
- **`dev`** (`application-dev.yml`, mặc định khi `ENV` không đặt): Nhận `DB_URL` / `DB_USERNAME` / `DB_PASSWORD` từ biến môi trường, bật SQL formatting, pool size `5–15`, leak detection `60s`.
- **`prod`** (`application-prod.yml`): Dựng JDBC URL từ `DB_HOST` / `DB_PORT` / `DB_NAME`, đặt `R2_ENVIRONMENT=production`, tắt SQL formatting và leak detection, pool size `10–20`.

---

## 5. Chạy ứng dụng Local

### Cách 1: Chạy trực tiếp với Gradle Wrapper

**macOS / Linux:**

```bash
set -a && source .env.local && set +a
ENV=local ./gradlew bootRun
```

**Windows (PowerShell):**

```powershell
Get-Content .env.local | ForEach-Object {
    if ($_ -match '^\s*([^#][^=]+)=(.*)$') {
        [Environment]::SetEnvironmentVariable($matches[1].Trim(), $matches[2].Trim(), 'Process')
    }
}
$env:ENV = "local"
.\gradlew.bat bootRun
```

Ứng dụng chạy mặc định tại `http://localhost:8080`.

### Cách 2: Chạy bằng Docker

Dự án sử dụng multi-stage `Dockerfile` (tạo custom JRE tối giản bằng `jlink` từ JDK 21 trên Alpine) và `docker-compose.yml`:

```bash
# Build & chạy qua docker-compose (cần file .env.dev và secrets.txt tương ứng)
docker compose up --build
```

Hoặc build/run image trực tiếp:

```bash
docker build -t tieuphuongcrochet:latest .
docker run --rm -p 8080:8080 --env-file .env.local tieuphuongcrochet:latest
```

### Khởi chạy MinIO local (thay thế Cloudflare R2 khi dev)

Khi phát triển hoặc test upload media ở local mà không dùng Cloudflare R2 thật, chạy MinIO bằng Docker Compose:

```bash
cd crochetwebapp
docker compose -f docker-compose.minio.yml up -d
```

- **S3 API endpoint**: `http://localhost:9000`
- **MinIO Console**: `http://localhost:9001` (tài khoản mặc định: `minioadmin` / `minioadmin`)
- **Bucket mặc định**: `crochet-local` (được `minio-init` tạo tự động với quyền `download` / public read)

Cấu hình tương ứng trong `.env.local`:

```dotenv
R2_ENDPOINT=http://localhost:9000
R2_ACCESS_KEY=minioadmin
R2_SECRET_KEY=minioadmin
R2_BUCKET_NAME=crochet-local
R2_CDN_URL=http://localhost:9000/crochet-local
R2_ENVIRONMENT=development
```

> Lưu ý bảo mật: Giao thức `http` cho `R2_ENDPOINT` và `R2_CDN_URL` chỉ được phép khi `R2_ENVIRONMENT=development` **và** host là loopback (`localhost`, `127.0.0.1`, `[::1]`). Mọi host khác hoặc môi trường `production` bắt buộc dùng `https`.

---

## 6. Database Migration (Liquibase)

Spring Boot **tắt tự động chạy Liquibase khi khởi động** (`spring.liquibase.enabled=false`) để tránh chạy migration ngoài ý muốn trên môi trường production. Toàn bộ changelog nằm tại:

- Master changelog: `db/changelog/db.changelog-master.yaml`
- Các file migration: `db/migration/*.yaml`

Để chạy migration local bằng Liquibase CLI, tạo file `liquibase.properties` (đã nằm trong `.gitignore`, **không commit**) với nội dung mẫu an toàn:

```properties
changeLogFile=db/changelog/db.changelog-master.yaml
url=jdbc:mysql://localhost:3306/testdb
username=root
password=change_me
driver=com.mysql.cj.jdbc.Driver
```

Sau đó chạy:

```bash
liquibase status
liquibase update
```

> Lưu ý: Luôn chạy `liquibase status` trước khi `update` và không bao giờ lưu thông tin đăng nhập môi trường `dev`/`prod` vào file `liquibase.properties` trên đĩa.

---

## 7. API Documentation & Health Check

Sau khi ứng dụng khởi động tại cổng `8080`:

- **Swagger UI**: `http://localhost:8080/swagger-ui/index.html` (hoặc `http://localhost:8080/swagger-ui.html`)
- **OpenAPI JSON**: `http://localhost:8080/v3/api-docs`
- **Actuator Health**: `http://localhost:8080/actuator/health`
- **Actuator Metrics**: `http://localhost:8080/actuator/metrics`

---

## 8. Chạy Test & Build

Chạy toàn bộ unit test và integration test (JUnit 5 + Mockito + H2 in-memory):

```bash
# macOS / Linux
./gradlew clean test

# Windows (PowerShell)
.\gradlew.bat clean test
```

Đóng gói JAR thực thi (bỏ qua test nếu đã chạy trước):

```bash
./gradlew bootJar -x test
```
