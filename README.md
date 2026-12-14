# BITAmin 홈페이지 백엔드

데이터·AI 학회 BITAmin 홈페이지의 회원·프로젝트 API 서버.

- 회원: 가입 → 운영진 승인 → 로그인(JWT), 멤버 소개·프로필 사진
- 프로젝트: 프로젝트 정보·썸네일·발표 자료(PPT/PDF) 등록·조회

## 기술 스택

| 구분 | 사용 기술 |
|---|---|
| 언어·프레임워크 | Java 17, Spring Boot 3.2, Spring Security, Spring Data JPA |
| 인증 | JWT(jjwt), Redis(refresh 토큰·로그아웃 토큰 차단) |
| DB·캐시 | MySQL(RDS), Caffeine(로컬 캐시) |
| 파일 | AWS S3(Presigned URL), CloudFront, Ghostscript(PDF 압축), Thumbnailator(이미지 축소) |
| 배포 | Docker, GitHub Actions → Docker Hub → EC2 |
| 테스트 | JUnit 5, Spring Security Test, H2, k6(부하 테스트) |

## 아키텍처

```mermaid
flowchart LR
    B[브라우저] --> FE[Next.js FE 서버]
    FE --> API[Spring Boot API<br/>EC2 · Docker]
    B -- Presigned URL 업로드 --> S3[(S3)]
    B -- 이미지·문서 조회 --> CF[CloudFront] --> S3
    API --> DB[(MySQL)]
    API --> R[(Redis<br/>refresh 토큰)]
    API --> S3
```

## 주요 설계

### 대용량 파일 직접 업로드
- `/api/project/upload-url`로 Presigned URL 발급 → 브라우저가 S3에 직접 업로드 → `/upload-complete`로 연결
- 서버 메모리·대역폭을 쓰지 않음, 경로 조작(`..`) 차단·크기 제한·완료 시 S3 실제 크기 확인
- 10MB 초과 PDF는 연결 후 `@Async` 단일 스레드 큐에서 Ghostscript로 압축, 큐 포화 시 원본 유지

### 조회 성능
- 공개 목록(멤버 소개·프로젝트 목록)에 Caffeine 캐시, 서버 시작 시 미리 채우기
- 목록용 컬럼만 조회(DTO Projection), 조회 조건 컬럼 인덱스 보장(`DbIndexInitializer`)
- `k6/` 스크립트로 부하 테스트

### 소형 서버 운영
- 512MB EC2 기준 JVM(SerialGC, C1), Tomcat 스레드, HikariCP 커넥션 수 조정
- 컨테이너 메모리 제한 + 자동 재시작, 스왑 확보

## API 요약

| 경로 | 설명 | 권한 |
|---|---|---|
| `POST /api/auth/register`, `/login` | 가입(승인 대기), 로그인(refresh 토큰은 HttpOnly 쿠키) | 공개 |
| `POST /api/auth/reissue`, `/logout` | 토큰 재발급(refresh 토큰 교체), 로그아웃 | 공개(쿠키·토큰 기준) |
| `GET /api/members/all` | 멤버 소개 목록 | 공개 |
| `GET·PUT /api/members/{id}`, 프로필 사진 | 회원 정보 조회·수정 | 본인·운영진 |
| `GET /api/members`, `PUT /status/{id}`, `DELETE /{id}` | 회원 목록·승인·삭제 | 운영진 |
| `GET /api/project/**` | 프로젝트 목록·상세·발표 자료 | 공개 |
| `POST·PUT·DELETE /api/project/**` | 프로젝트 등록·수정·삭제·파일 업로드 | 운영진 |

- 인증 실패는 401, 권한 부족은 403. 오류 응답의 `code`로 원인 구분(예: 501 = access 토큰 만료 → 재발급)
- 상세 명세: 서버 실행 후 `/swagger-ui/index.html`

## 로컬 실행

1. MySQL·Redis 실행
2. `src/main/resources/application.properties` 작성(git 제외). 필요한 값:
   - `spring.datasource.*`, `spring.redis.host`, `spring.redis.port`
   - `jwt.secret`
   - `cloud.aws.credentials.access-key`, `cloud.aws.credentials.secret-key`, `cloud.aws.region.static`, `cloud.aws.s3.bucket`
   - (선택) `CDN_BASE_URL`
3. 실행·테스트

```bash
./gradlew bootRun
./gradlew test
```

## 배포

- PR → `ci.yaml`: 빌드·테스트
- `main` push → `docker.yaml`: 빌드·테스트 → Docker 이미지 푸시(`latest`, 커밋 SHA 태그) → EC2 SSH 배포 → 헬스체크(최대 6분)
- 롤백: Actions → Docker Build & Push → Run workflow → `rollback_tag`에 이전 커밋 SHA 입력
- 서버 설정 파일은 EC2에만 두고 컨테이너에 마운트

## 폴더 구조

```
src/main/java/BITAmin/BE
├── global      # 보안(JWT), 설정(캐시·비동기·CORS·S3), 공통 응답·예외, 유틸
├── member      # 인증·회원
└── project     # 프로젝트·파일 업로드
k6/             # 부하 테스트 스크립트
```
