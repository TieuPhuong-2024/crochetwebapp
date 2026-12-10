# Architecture & Refactoring Guide — `crochetwebapp`

Tài liệu này mô tả kiến trúc mục tiêu **Modular Monolith (12 module)** của backend Tiểu Phương Crochet (`org.crochet`), luồng xử lý request, các quy ước đặt tên/validation, và lộ trình tái cấu trúc theo từng giai đoạn (Phase 0–5).

---

## 1. Kiến trúc mục tiêu: Modular Monolith (12 Modules)

Hiện tại codebase đang tổ chức theo kỹ thuật (layer-first: `controller/`, `service/`, `repository/`, `model/`, `payload/`, `mapper/`, ...). Kiến trúc mục tiêu chuyển dần sang **package-by-feature / Modular Monolith** với **12 module** có ranh giới trách nhiệm rõ ràng, giúp giảm coupling giữa các nghiệp vụ mà vẫn giữ lợi thế triển khai đơn khối (single deployable JAR, local ACID transaction):

| # | Module | Trách nhiệm chính | Thực thể / Thành phần tiêu biểu |
| --- | --- | --- | --- |
| 1 | `auth` | Đăng ký, đăng nhập, xác thực email, quên/đổi mật khẩu, JWT access/refresh token, token blacklist | `AuthController`, `AuthService`, `JwtTokenService`, `RefreshToken`, `ConfirmationToken`, `PasswordResetToken`, `TokenBlacklist` |
| 2 | `user` | Quản lý tài khoản người dùng, hồ sơ cá nhân (`UserProfile`), phân quyền role | `UserController`, `UserProfileController`, `User`, `UserProfile`, `PermissionService` |
| 3 | `catalog` | Danh mục sản phẩm/chart, FreePattern, Pattern trả phí, Product, Collection và liên kết Collection–FreePattern | `Category`, `FreePattern`, `Pattern`, `Product`, `Collection`, `CollectionFreePattern`, custom filter/specification |
| 4 | `blog` | Danh mục bài viết và bài viết blog | `BlogCategory`, `BlogPost`, `BlogController`, `BlogCategoryController` |
| 5 | `engagement` | Tương tác cộng đồng: bình luận, lượt thích, thông báo | `Comment`, `Like`, `Notification`, `InteractionController` |
| 6 | `payment` | Thanh toán PayPal, quản lý gói đăng ký (`Subscription`) và lịch sử giao dịch | `PaymentController`, `PaymentTransaction`, `Subscription`, `PayPalConfig` |
| 7 | `media` | Upload file qua Cloudflare R2 (presigned URL), quản lý vòng đời `UploadAsset`, đối chiếu & dọn dẹp file mồ côi | `UploadController`, `UploadAsset`, `File`, `UploadLifecycleService`, `UploadReservationService`, `UploadCleanupService`, `R2Storage` |
| 8 | `content` | Nội dung trang chủ & cấu hình hiển thị: Banner, BannerType, Setting, VideoPopupList/Clip, Home aggregation | `HomeController`, `Banner`, `BannerType`, `Setting`, `VideoPopupList`, `VideoPopupClip` |
| 9 | `security` | Spring Security filter chain, JWT authentication filter, Google OAuth2 login handlers, RoleHierarchy, entry points | `SecurityConfig`, `TokenAuthenticationFilter`, `CustomUserDetailsService`, `CustomOAuth2UserService`, OAuth2 handlers |
| 10 | `config` | Cấu hình hạ tầng Spring & third-party beans | `OpenAPIConfig`, `CacheConfig`, `AsyncConfig`, `JpaAuditingConfig`, `@ConfigurationProperties` |
| 11 | `common` | Thành phần dùng chung không phụ thuộc nghiệp vụ cụ thể: base entity, response wrapper, exception hierarchy, global exception handler, constants, enums, pure utils | `BaseEntity`, `AuditTable`, `ResponseData`, `ApiExceptionHandler`, `AppConstant`, `MessageConstant` |
| 12 | `infrastructure` | Tích hợp hệ thống ngoài & tác vụ nền: email (Brevo REST API v3 / Gmail SMTP), Cloudflare R2 client, scheduled jobs, domain events | `BrevoEmailService`, `EmailService`, `R2StorageClient`, `schedule/`, `event/` |

### Nguyên tắc ranh giới module

- **Không gọi chéo Repository của module khác**: Module A cần dữ liệu từ module B phải gọi qua Service/Facade public của module B (hoặc dùng domain event cho side-effect bất đồng bộ).
- **Tránh vòng phụ thuộc (no cyclic dependencies)**: `common` không phụ thuộc vào module nghiệp vụ; `infrastructure` và `security` chỉ cung cấp capability cho các module nghiệp vụ; `content` (ví dụ `HomeController`) chỉ đóng vai trò tổng hợp đọc từ `catalog`/`blog`/`content`.
- **Bảo toàn API & Database contract**: Trong toàn bộ quá trình tách module, giữ nguyên đường dẫn `/api/v1/**`, cấu trúc JSON response, và tên bảng/cột trong DB (`@Table`, `@Column`).

---

## 2. Luồng xử lý Request & Phân tầng (Request / Layer Flow)

```text
HTTP Request
   │
   ▼
[Security Filter Chain]
   ├─ CORS & Security Headers (CSP, Referrer-Policy, Permissions-Policy)
   ├─ TokenAuthenticationFilter (JWT validation + TokenBlacklist check)
   └─ OAuth2 Filter (Google login flow)
   │
   ▼
[Controller Layer]  (/api/v1/**)
   ├─ @Valid Bean Validation trên Request DTO
   ├─ @PreAuthorize / Role check
   └─ Ủy quyền cho Service, bọc kết quả bằng ResponseData<T>
   │
   ▼
[Service Layer]  (@Transactional boundary)
   ├─ Nghiệp vụ, kiểm tra quyền sở hữu (PermissionService)
   ├─ Mapping Entity <-> DTO qua MapStruct
   ├─ Gắn/thu hồi UploadAsset trong transaction (UploadLifecycleService)
   └─ Phát domain event hoặc gọi adapter trong infrastructure (Email, PayPal, R2)
   │
   ▼
[Repository Layer]  (Spring Data JPA + Custom Fragments / Specifications)
   └─ MySQL 8 (HikariCP, open-in-view=false, batching enabled)
   │
   ▼
[Global Exception Handling]  (ApiExceptionHandler)
   └─ Chuẩn hóa mọi lỗi (Validation, Domain Exception, Security, ResponseStatusException)
      thành ResponseData<Object> thống nhất kèm HTTP status chuẩn
```

**Lưu ý quan trọng về transaction & persistence:**

- `spring.jpa.open-in-view=false` được bật mặc định ở `application.yml`. Mọi truy cập lazy association phải hoàn tất bên trong `@Transactional` ở tầng Service (hoặc fetch tường minh qua EntityGraph / JOIN FETCH / DTO projection) trước khi trả về Controller.
- `spring.datasource.hikari.auto-commit=false` kết hợp batching Hibernate (`batch_size: 50`, `order_inserts: true`, `order_updates: true`, `rewriteBatchedStatements=true`) để tối ưu ghi hàng loạt.

---

## 3. Quy ước đặt tên & Validation

### Quy ước đặt tên (Naming Conventions)

- **Entity (`model/`)**: Danh từ số ít, rõ nghĩa, không viết tắt khó hiểu (ví dụ `Setting` thay cho `Settings`, `CollectionFreePattern` thay cho `ColFrep`), luôn giữ `@Table(name = "...")` khớp chính xác schema Liquibase.
- **Repository (`repository/`)**: Luôn dùng hậu tố `*Repository` (không dùng `*Repo`), ví dụ `BannerRepository`, `SettingRepository`, `CollectionFreePatternRepository`. Custom fragment tuân theo chuẩn Spring Data JPA (`*RepositoryCustom` / `*RepositoryImpl`).
- **Service (`service/` & `service/impl/`)**: Interface `<Domain>Service`, implementation `<Domain>ServiceImpl`. Tên method mô tả đầy đủ hành động và đối tượng (ví dụ `getFreePatternsByCollectionId` thay cho `getFrepsByCollectionId`).
- **DTO (`payload/request/`, `payload/response/`)**: Tách riêng `<Domain>Request` và `<Domain>Response` — không trả trực tiếp JPA `@Entity` ra HTTP response.
- **Mapper (`mapper/`)**: `<Domain>Mapper` dùng MapStruct; tránh map thủ công rải rác trong Service hoặc Controller.

### Quy ước Validation & Exception Handling

- Mọi endpoint nhận `@RequestBody` là Request DTO phải gắn `@Valid` tại Controller.
- Đặt constraint Jakarta Bean Validation (`@NotBlank`, `@NotNull`, `@Size`, `@Email`, `@Positive`, ...) trực tiếp trên các trường bắt buộc của Request DTO. Với DTO dùng chung cho cả tạo mới và cập nhật, chỉ ràng buộc các trường luôn bắt buộc ở cả hai luồng để không phá vỡ hành vi cập nhật.
- Toàn bộ exception REST được gom tập trung tại một `@RestControllerAdvice` duy nhất (`ApiExceptionHandler`), bao gồm cả `ResponseStatusException`, validation errors (`MethodArgumentNotValidException`), domain errors (`BadRequestException`, `ResourceNotFoundException`, ...) và security errors.

---

## 4. Lộ trình tái cấu trúc (Phase 0–5 Roadmap)

| Phase | Phạm vi | Mục tiêu chính | Trạng thái |
| --- | --- | --- | --- |
| **Phase 0** | Build, Config & Onboarding Docs | Dọn `build.gradle` (chuyển H2 sang `testImplementation`, bỏ PostgreSQL dư, dùng BOM cho `spring-security-test`), gom cấu hình JPA/HikariCP/Liquibase về `application.yml`, tạo `.env.example`, viết lại `README.md` và `docs/ARCHITECTURE.md` | Đang thực hiện |
| **Phase 1** | Dead Code, Validation & Naming | Xóa code chết (`CategoryRequest`, `getUserIdFromToken`), gộp `UploadStatusExceptionHandler` vào `ApiExceptionHandler`, bổ sung `@Valid` & Bean Validation, chuẩn hóa toàn bộ `*Repo` → `*Repository`, `ColFrep` → `CollectionFreePattern`, `Settings` → `Setting` | Đang thực hiện |
| **Phase 2** | Service Layer & Transaction Hygiene | Rà soát ranh giới `@Transactional(readOnly = true)` cho truy vấn đọc, loại bỏ N+1 query, tách logic tổng hợp quá tải trong các Service lớn, chuẩn hóa DTO projection | Kế hoạch |
| **Phase 3** | Security & Resilience Hardening | Siết chặt rule phân quyền trong `SecurityConfig`, rà soát rate-limiting cho các endpoint nhạy cảm, chuẩn hóa audit logging và quản lý cấu hình `@ConfigurationProperties` có `@Validated` | Kế hoạch |
| **Phase 4** | Package-by-Feature Modularization | Di chuyển dần mã nguồn sang cấu trúc 12 module (`auth`, `user`, `catalog`, `blog`, `engagement`, `payment`, `media`, `content`, `security`, `config`, `common`, `infrastructure`) và kiểm tra ranh giới phụ thuộc (ArchUnit / Spring Modulith) | Kế hoạch |
| **Phase 5** | Test Coverage & Observability | Nâng độ phủ integration test (Testcontainers / H2) cho các luồng cốt lõi (auth, catalog, payment, upload lifecycle), bổ sung metrics & structured logging sẵn sàng vận hành | Kế hoạch |
