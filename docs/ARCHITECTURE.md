# Architecture & Refactoring Guide — `crochetwebapp`

Tài liệu này mô tả kiến trúc **Modular Monolith (12 module)** của backend Tiểu Phương Crochet (`org.crochet`), luồng xử lý request, các quy ước đặt tên/validation, và lộ trình tái cấu trúc theo từng giai đoạn (Phase 0–5).

---

## 1. Kiến trúc hiện tại: Modular Monolith (12 Modules)

Codebase được tổ chức theo mô hình **package-by-feature / Modular Monolith** gồm **12 root module** trực tiếp dưới `org.crochet` (cùng `CrochetApplication.java` ở root), giữ lợi thế triển khai đơn khối (single deployable JAR, local ACID transaction) trong khi phân tách rõ ranh giới nghiệp vụ:

| # | Module | Sub-packages | Trách nhiệm chính |
| --- | --- | --- | --- |
| 1 | `common` | `constant`, `entity`, `dto`, `enums`, `exception`, `mapper`, `util` | Thành phần dùng chung không phụ thuộc nghiệp vụ: `BaseEntity`, `AuditTable`, `File`, `ResponseData`, `PaginationResponse`, `FileResponse`, `ApiExceptionHandler` & exception hierarchy, `AbstractMapper`, `PartialUpdate`, `PaginationMapper`, `FileMapper`, `AppConstant`, shared enums & pure utils |
| 2 | `config` | root, `properties` | Cấu hình hạ tầng Spring & third-party beans (`SecurityConfig`, `OpenAPIConfig`, `CacheConfig`, `AsyncConfig`, `AuditConfig`, `AuditorAwareImpl`, `ObjectMapperConfig`, `PasswordEncoderConfig`, `BrevoConfig`, `PayPalConfig`, `R2Configuration`, `WebMvcConfig`) và `@ConfigurationProperties` (`AppProperties`, `AuthorizeHttpRequestProperties`, `BrevoProperties`, `R2Properties`) |
| 3 | `security` | root, `oauth2` | Xác thực JWT, filter chain components, phân quyền sở hữu & Google OAuth2 (`TokenAuthenticationFilter`, `CustomUserDetailsService`, `CurrentUser`, `SecurityUtils`, `TokenUtils`, `PermissionService`, `RestAuthenticationEntryPoint`, `RestAccessDeniedHandler`, `CustomOAuth2UserService`, OAuth2 handlers & cookie repo) |
| 4 | `infrastructure` | `email` | Adapter tích hợp hệ thống ngoài cho email (`EmailSender`, `BrevoEmailService`, `EmailService`) |
| 5 | `media` | `controller`, `service`, `repository`, `entity`, `dto`, `util` | Upload file qua Cloudflare R2 (presigned URL), vòng đời `UploadAsset`, đối chiếu & dọn dẹp file mồ côi (`UploadController`, `R2Storage`, `R2StorageClient`, `UploadLifecycleService`, `UploadReservationService`, `UploadCleanupService`, `UploadReferenceParser`) |
| 6 | `payment` | `controller`, `service`, `repository`, `entity`, `dto`, `enums`, `schedule` | Thanh toán PayPal, quản lý gói đăng ký (`Subscription`), lịch sử giao dịch (`PaymentTransaction`) và lịch gia hạn/hết hạn (`SubscriptionSchedule`) |
| 7 | `content` | `home`, `banner`, `videopopup`, `setting` | Nội dung trang chủ & cấu hình hiển thị: tổng hợp Home (`HomeController`, `RootController`), `Banner` / `BannerType`, `VideoPopupList` / `VideoPopupClip`, và `Setting` |
| 8 | `blog` | `controller`, `service`, `repository`, `entity`, `mapper`, `dto` | Danh mục bài viết (`BlogCategory`) và bài viết blog (`BlogPost`, `BlogPostSpecifications`) |
| 9 | `engagement` | `comment`, `interaction`, `notification` | Tương tác cộng đồng: bình luận (`Comment`), lượt thích (`Like`, `InteractionController`), thông báo & sự kiện (`Notification`, `CommentCreatedEvent`, `NotificationEventListener`) |
| 10 | `auth` | `controller`, `service`, `repository`, `entity`, `dto`, `enums`, `schedule` | Đăng ký, đăng nhập, xác thực email, quên/đổi mật khẩu, JWT access/refresh token, token blacklist & scheduled cleanup (`AuthService`, `EmailVerificationService`, `PasswordResetService`, `AuthEmailTemplateBuilder`, `ConfirmationToken`, `PasswordResetToken`, `RefreshToken`, `TokenBlacklist`) |
| 11 | `user` | `controller`, `service`, `repository`, `entity`, `mapper`, `dto`, `enums` | Quản lý tài khoản người dùng (`User`), hồ sơ cá nhân (`UserProfile`), và vai trò (`RoleType`) |
| 12 | `catalog` | `category`, `product`, `pattern`, `freepattern`, `collection` | Danh mục (`Category`), sản phẩm (`Product`), chart trả phí (`Pattern`, `ChartStatus`), chart miễn phí (`FreePattern`, custom repository & specifications), bộ sưu tập (`Collection`, `CollectionFreePattern`, `CollectionAvatarService`) |

### Nguyên tắc ranh giới module

- **Không gọi chéo Repository của module khác**: Module A cần dữ liệu từ module B ưu tiên gọi qua Service/Facade public của module B (hoặc dùng domain event cho side-effect bất đồng bộ).
- **Tránh vòng phụ thuộc (no cyclic dependencies)**: `common` không phụ thuộc vào module nghiệp vụ; `infrastructure` và `security` chỉ cung cấp capability cho các module nghiệp vụ; `content.home` chỉ đóng vai trò tổng hợp đọc từ `catalog`/`blog`/`content`.
- **Bảo toàn API & Database contract**: Trong toàn bộ quá trình tái cấu trúc, giữ nguyên đường dẫn `/api/v1/**`, cấu trúc JSON response (`ResponseData<T>`), và tên bảng/cột trong DB (`@Table`, `@Column`, Liquibase migrations).

---

## 2. Luồng xử lý Request & Phân tầng (Request / Layer Flow)

```text
HTTP Request
   │
   ▼
[Security Filter Chain]  (config/SecurityConfig + security/)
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
   ├─ Nghiệp vụ, kiểm tra quyền sở hữu (security.PermissionService)
   ├─ Mapping Entity <-> DTO qua MapStruct (common.mapper.AbstractMapper / PartialUpdate)
   ├─ Gắn/thu hồi UploadAsset trong transaction (media.service.UploadLifecycleService)
   └─ Phát domain event hoặc gọi adapter (infrastructure.email, payment, media)
   │
   ▼
[Repository Layer]  (Spring Data JPA + Custom Fragments / Specifications)
   └─ MySQL 8 (HikariCP, open-in-view=false, batching enabled)
   │
   ▼
[Global Exception Handling]  (common.exception.ApiExceptionHandler)
   └─ Chuẩn hóa mọi lỗi (Validation, Domain Exception, Security, ResponseStatusException)
      thành ResponseData<Object> thống nhất kèm HTTP status chuẩn
```

**Lưu ý quan trọng về transaction & persistence:**

- `spring.jpa.open-in-view=false` được bật mặc định ở `application.yml`. Mọi truy cập lazy association phải hoàn tất bên trong `@Transactional` ở tầng Service (hoặc fetch tường minh qua EntityGraph / JOIN FETCH / DTO projection) trước khi trả về Controller.
- `spring.datasource.hikari.auto-commit=false` kết hợp batching Hibernate (`batch_size: 50`, `order_inserts: true`, `order_updates: true`, `rewriteBatchedStatements=true`) để tối ưu ghi hàng loạt.

---

## 3. Quy ước đặt tên & Validation

### Quy ước đặt tên (Naming Conventions)

- **Entity**: Danh từ số ít, rõ nghĩa, không viết tắt khó hiểu (ví dụ `Setting`, `CollectionFreePattern`), luôn giữ `@Table(name = "...")` khớp chính xác schema Liquibase.
- **Repository**: Luôn dùng hậu tố `*Repository` (không dùng `*Repo`), ví dụ `BannerRepository`, `SettingRepository`, `CollectionFreePatternRepository`. Custom fragment tuân theo chuẩn Spring Data JPA (`*RepositoryCustom` / `*RepositoryImpl`).
- **Service**: Concrete `@Service` classes (`<Domain>Service`, hoặc tách Command/Query/Use-case service khi lớp phình to). Chỉ giữ Service Interface cho các port có nhiều implementation thực tế (`EmailSender`, `PaymentProvider`, `R2Storage`). Tên method mô tả đầy đủ hành động và đối tượng (ví dụ `getFreePatternsByCollectionId`).
- **DTO**: Tách riêng `<Domain>Request` và `<Domain>Response` — không trả trực tiếp JPA `@Entity` ra HTTP response.
- **Mapper**: `<Domain>Mapper` dùng MapStruct kết hợp `AbstractMapper` và `PartialUpdate`; tránh map thủ công rải rác trong Service hoặc Controller.

### Quy ước Validation & Exception Handling

- Mọi endpoint nhận `@RequestBody` là Request DTO phải gắn `@Valid` tại Controller.
- Đặt constraint Jakarta Bean Validation (`@NotBlank`, `@NotNull`, `@Size`, `@Email`, `@Positive`, ...) trực tiếp trên các trường bắt buộc của Request DTO. Với DTO dùng chung cho cả tạo mới và cập nhật, chỉ ràng buộc các trường luôn bắt buộc ở cả hai luồng để không phá vỡ hành vi cập nhật.
- Toàn bộ exception REST được gom tập trung tại một `@RestControllerAdvice` duy nhất (`org.crochet.common.exception.ApiExceptionHandler`), bao gồm cả `ResponseStatusException`, validation errors (`MethodArgumentNotValidException`), domain errors (`BadRequestException`, `ResourceNotFoundException`, ...) và security errors.

---

## 4. Lộ trình tái cấu trúc (Phase 0–5 Roadmap)

| Phase | Phạm vi | Mục tiêu chính | Trạng thái |
| --- | --- | --- | --- |
| **Phase 0** | Build, Config & Onboarding Docs | Dọn `build.gradle` (chuyển H2 sang `testImplementation`, bỏ PostgreSQL dư, dùng BOM cho `spring-security-test`), gom cấu hình JPA/HikariCP/Liquibase về `application.yml`, tạo `.env.example`, viết lại `README.md` và `docs/ARCHITECTURE.md` | Hoàn thành |
| **Phase 1** | Dead Code, Validation & Naming | Xóa code chết (`CategoryRequest`, `getUserIdFromToken`), gộp `UploadStatusExceptionHandler` vào `ApiExceptionHandler`, bổ sung `@Valid` & Bean Validation, chuẩn hóa toàn bộ `*Repo` → `*Repository`, `ColFrep` → `CollectionFreePattern`, `Settings` → `Setting` | Hoàn thành |
| **Phase 2** | Package-by-Feature 12-Module Modular Monolith | Di chuyển toàn bộ mã nguồn main & test sang 12 root module dưới `org.crochet` (`common`, `config`, `security`, `infrastructure`, `media`, `payment`, `content`, `blog`, `engagement`, `auth`, `user`, `catalog`), tách public `PartialUpdate`, cập nhật JPQL DTO FQNs, xóa toàn bộ thư mục layer-first cũ | Hoàn thành |
| **Phase 3** | Cắt God Classes, bỏ Interface/Impl 1-1 & xóa `ObjectUtils` | Gộp 24 cặp Service Interface/Impl 1-1 thành concrete `@Service` (chỉ giữ 3 port đa triển khai `EmailSender`, `PaymentProvider`, `R2Storage`); tách 3 God classes (`FreePatternService` → Command/Query + facade, `CommentService` loại bỏ trùng lặp 3x, `AuthService` → `AuthService` + `EmailVerificationService` + `PasswordResetService` + `AuthEmailTemplateBuilder`); thay thế và xóa bỏ `ObjectUtils` | Hoàn thành |
| **Phase 4** | Java Record DTO & Security Hygiene | Chuyển đổi DTO phù hợp (`auth/dto`, `content/home/HomeResponse`) sang Java `record`, tách `CreatePaymentRequest`/`CapturePaymentRequest` khỏi `PaymentController` sang `payment/dto`, siết chặt `SecurityConfig` theo hướng deny-by-default (allowlist tường minh + `.anyRequest().authenticated()`), bổ sung `@Validated` trên `@ConfigurationProperties` và test tích hợp `SecurityConfigTest` | Hoàn thành |
| **Phase 5** | ArchUnit & Test Coverage | Bổ sung `ArchitectureTest` (ArchUnit) khóa chặt ranh giới 12 module và quy ước kiến trúc trong CI, bổ sung unit tests cốt lõi (`PaymentServiceTest`, `ProductServiceTest`, `InteractionServiceTest`), đồng bộ tài liệu `docs/ARCHITECTURE.md` | Hoàn thành |

---

## 5. Rào chắn Kiến trúc tự động (ArchUnit Guardrails)

Mọi lần chạy `./gradlew test` đều thực thi `org.crochet.ArchitectureTest` (sử dụng `com.tngtech.archunit:archunit`) trên toàn bộ production classes trong `org.crochet..` (loại trừ test classes) để đảm bảo các quy tắc kiến trúc không bị thoái lui:

1. **Controller không gọi trực tiếp Repository**: Các class gắn `@RestController` không được phụ thuộc vào bất kỳ class/interface `*Repository` nào — mọi truy cập dữ liệu phải đi qua tầng Service.
2. **Module `common` thuần túy**: Các class trong `org.crochet.common..` không được phụ thuộc vào 11 module còn lại (`auth`, `user`, `catalog`, `blog`, `engagement`, `payment`, `media`, `content`, `security`, `config`, `infrastructure`).
3. **Quy ước đặt tên (Naming Conventions)**:
   - Mọi class gắn `@RestController` phải có hậu tố `Controller`.
   - Mọi interface kế thừa `org.springframework.data.repository.Repository` phải có hậu tố `Repository`.
   - Cấm tồn tại bất kỳ class `*ServiceImpl` nào trong `org.crochet..` (chỉ dùng concrete `@Service` hoặc port đa triển khai đặt tên theo công nghệ).
4. **Cấm `@Autowired` field injection**: Không field nào trong `org.crochet..` được gắn `@Autowired`; bắt buộc dùng constructor injection.
5. **Kỷ luật 12 root module**: Mọi top-level class dưới `org.crochet..` (ngoại trừ `org.crochet.CrochetApplication`) bắt buộc nằm trong đúng 12 root package đã phê duyệt (`auth`, `blog`, `catalog`, `common`, `config`, `content`, `engagement`, `infrastructure`, `media`, `payment`, `security`, `user`).
