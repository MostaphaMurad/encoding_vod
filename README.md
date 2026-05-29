# Encoding VOD — Self-Hosted Video Transcoding Platform

A **Bitmovien-style** self-hosted video transcoding service built with **Spring Boot 3.x**, **MySQL 8**, and **FFmpeg**.  
Accepts video files via upload, URL, or local path — encodes them into **multi-resolution HLS streams** — and exposes a clean REST API with JWT auth.

---

## 🚀 Quick Start

### Prerequisites

| Tool | Version |
|------|---------|
| Java | 21+ |
| Maven | 3.9+ |
| MySQL | 8.x |
| FFmpeg | 6.x (with `ffprobe`) |

### 1. Configure the database

```sql
CREATE DATABASE encoding_vod CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

### 2. Edit `application.yml`

```yaml
spring.datasource:
  url: jdbc:mysql://localhost:3306/encoding_vod?...
  username: root
  password: YOUR_PASSWORD

app:
  jwt.secret: YOUR_BASE64_SECRET          # 64+ hex chars
  storage.root-dir: ./storage
  storage.upload-dir: ./uploads
  encoding.ffmpeg-path: ffmpeg            # or absolute path
  encoding.ffprobe-path: ffprobe
  encoding.workers: 2
  from-email: noreply@yourdomain.com
  base-url: http://localhost:8080

spring.mail:
  host: smtp.gmail.com
  port: 587
  username: YOUR_EMAIL
  password: YOUR_APP_PASSWORD
```

Or use environment variables:

```bash
export JWT_SECRET=404E635266556A586E...
export MAIL_USERNAME=you@gmail.com
export MAIL_PASSWORD=your-app-password
```

### 3. Run

```bash
mvn spring-boot:run
# or
mvn package -DskipTests && java -jar target/encoding-vod-1.0.0.jar
```

Flyway will automatically create all tables on first startup.

---

## 📡 API Reference

### Authentication

| Method | Path | Description |
|--------|------|-------------|
| `POST` | `/api/auth/register` | Create account → returns JWT |
| `POST` | `/api/auth/login` | Login → returns JWT |
| `GET`  | `/api/auth/me` | Current user info |

**Register:**
```bash
curl -X POST http://localhost:8080/api/auth/register \
  -H "Content-Type: application/json" \
  -d '{"name":"Alice","email":"alice@example.com","password":"secret123"}'
```

**Login:**
```bash
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"alice@example.com","password":"secret123"}'
# → {"token":"eyJ...","tokenType":"Bearer",...}
```

Use `Authorization: Bearer <token>` for all protected endpoints.

---

### Videos

| Method | Path | Description |
|--------|------|-------------|
| `GET`    | `/api/videos` | List all videos (paginated) |
| `GET`    | `/api/videos?myVideos=true` | My videos only |
| `GET`    | `/api/videos/{id}` | Video details + renditions + job |
| `DELETE` | `/api/videos/{id}` | Delete video + all files |
| `POST`   | `/api/videos/upload` | Upload file (multipart) |
| `POST`   | `/api/videos/from-url` | Encode from URL |
| `POST`   | `/api/videos/from-path` | Encode from server path |
| `GET`    | `/api/videos/{id}/status` | Quick status shortcut |

**Upload a file:**
```bash
curl -X POST http://localhost:8080/api/videos/upload \
  -H "Authorization: Bearer $TOKEN" \
  -F "file=@/path/to/video.mp4" \
  -F "title=My Video" \
  -F "priority=5"
```

**From URL:**
```bash
curl -X POST http://localhost:8080/api/videos/from-url \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"url":"https://example.com/video.mp4","title":"Remote Video","priority":0}'
```

**From local path:**
```bash
curl -X POST http://localhost:8080/api/videos/from-path \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"path":"/mnt/nas/raw/movie.mkv","title":"NAS Movie"}'
```

---

### Encoding Jobs

| Method | Path | Description |
|--------|------|-------------|
| `GET`  | `/api/jobs` | List all jobs |
| `GET`  | `/api/jobs?status=RUNNING` | Filter by status |
| `GET`  | `/api/jobs/{id}` | Job details + progress |
| `POST` | `/api/jobs/{id}/cancel` | Cancel job |
| `POST` | `/api/jobs/{id}/retry` | Retry failed/cancelled job |

**Poll progress:**
```bash
watch -n 2 "curl -s http://localhost:8080/api/jobs/1 \
  -H 'Authorization: Bearer $TOKEN' | jq '{status,progress,currentStage}'"
```

---

### Streaming (Public — no auth required)

| Path | Description |
|------|-------------|
| `/stream/{videoId}/master.m3u8` | Master HLS playlist (ABR) |
| `/stream/{videoId}/{res}/index.m3u8` | Rendition playlist |
| `/stream/{videoId}/{res}/{seg}.ts` | TS segment |

**Play in VLC:**
```
vlc http://localhost:8080/stream/{videoId}/master.m3u8
```

**Open browser player:**
```
http://localhost:8080/player.html?v={videoId}
```

---

### Analytics

| Method | Path | Description |
|--------|------|-------------|
| `GET` | `/api/analytics/videos/{id}` | Views + bandwidth per video |
| `GET` | `/api/analytics/dashboard` | Platform-wide stats |

---

## 🎬 Encoding Profiles

| Label | Resolution | Video Bitrate | Audio | Segment |
|-------|-----------|--------------|-------|---------|
| 360p  | 640×360   | 800 kbps     | 96 kbps  | 6s |
| 480p  | 854×480   | 1400 kbps    | 128 kbps | 6s |
| 720p  | 1280×720  | 2800 kbps    | 128 kbps | 6s |
| 1080p | 1920×1080 | 5000 kbps    | 192 kbps | 6s |

> Profiles with target height > source height are automatically skipped.

---

## 🗂️ Storage Layout

```
storage/
└── {videoId}/
    ├── master.m3u8          ← ABR master playlist
    ├── 360p/
    │   ├── index.m3u8
    │   ├── 000.ts
    │   └── 001.ts ...
    ├── 720p/
    │   ├── index.m3u8
    │   └── *.ts
    └── 1080p/
        └── ...

uploads/
└── {videoId}_{filename}     ← temp source files
```

---

## ⚙️ Configuration Reference

| Property | Default | Description |
|----------|---------|-------------|
| `app.encoding.workers` | `2` | Parallel FFmpeg workers |
| `app.encoding.ffmpeg-path` | `ffmpeg` | Path to ffmpeg binary |
| `app.encoding.ffprobe-path` | `ffprobe` | Path to ffprobe binary |
| `app.encoding.segment-duration` | `6` | HLS segment length (seconds) |
| `app.encoding.max-retries` | `3` | Auto-retry limit on failure |
| `app.encoding.delete-source-after-encoding` | `false` | Delete source after encoding |
| `app.storage.root-dir` | `./storage` | HLS output root |
| `app.storage.upload-dir` | `./uploads` | Temp upload directory |
| `app.jwt.expiration-ms` | `86400000` | Token TTL (24h) |

---

## 🏗️ Project Structure

```
src/main/java/com/encodingvod/
├── EncodingVodApplication.java
├── config/          AppProperties, SecurityConfig, ThreadPoolConfig
├── controller/      Auth, Video, Job, Stream, Analytics
├── service/         Auth, Video, Encoding, JobQueue, Storage, Analytics, Email
├── model/           User, Video, EncodingJob, VideoRendition, VideoAnalytics
├── repository/      5 JPA repositories
├── dto/             request/ + response/
├── security/        JwtTokenProvider, JwtAuthenticationFilter, UserDetailsServiceImpl
└── exception/       GlobalExceptionHandler + custom exceptions

src/main/resources/
├── application.yml
├── application-dev.yml
├── db/migration/    V1, V2, V3 Flyway SQL
└── static/player.html
```

---

## 📧 Email Notifications

The platform sends HTML emails via SMTP after:
- ✅ **Encoding complete** — with a direct "Watch Now" link
- ❌ **Encoding failed** — with error details and retry instructions

Configure Gmail with an [App Password](https://myaccount.google.com/apppasswords) in `application.yml`.

---

## 🔒 Security Notes

- All `/api/**` endpoints (except `/api/auth/**`) require `Authorization: Bearer <JWT>`
- Stream endpoints (`/stream/**`) are **publicly accessible** (no auth required)
- BCrypt strength 12 for password hashing
- CORS is open by default — restrict `allowedOriginPatterns` in production

---

## 🧪 Testing

```bash
# Run all tests
mvn test

# Run specific test class
mvn test -Dtest=EncodingServiceTest
```

---

## 📝 License

MIT License — free to use, modify, and distribute.
