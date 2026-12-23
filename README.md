# ICPP Fit 백엔드

비교과 공지를 AI가 정리하고, 학생의 시간표에 맞는 프로그램을 판정·추천하는 웹앱의 서버입니다.
화면은 [icppFitFront](https://github.com/heeya1371/icppFitFront)에 있습니다.

> 프로그램 데이터는 모두 시연용으로 만든 **가상 데이터**이며, 점수는 학교 기록이 아닌 본인 기록용입니다.

## 주요 기능

- **AI 공지 분석:** 공지 글에서 제목, 일시, 대상, 점수, 마감, 공인출석 여부를 추출하고 관리자가 확인한 뒤 저장
- **참여 판정:** 가능 / 공인출석 / 확인 필요 / 불가와 사유. AI가 아니라 코드가 판정
- **AI 플래너:** "알바 없는 날 3점" 같은 문장으로 겹치지 않는 조합 추천
- **관심 태그 추천:** 입력한 태그를 등록된 태그와 연결해 추천
- **시간표와 점수 관리**

기술: Java 21, Spring Boot, Spring AI(Google Gemini), MySQL

## 실행 방법

### 1. 준비

- JDK 21
- MySQL 8 (`localhost:3306`, 사용자 `root`)
- Gemini API 키 ([Google AI Studio](https://aistudio.google.com/apikey)에서 발급)

```sql
CREATE DATABASE icppfit CHARACTER SET utf8mb4;
```

테이블과 더미 프로그램은 서버를 처음 켤 때 자동으로 만들어집니다.

### 2. 환경 변수

| 이름 | 값 |
|---|---|
| `DATABASE_PASSWORD` | MySQL `root` 비밀번호 |
| `APIKEY` | Gemini API 키 |

**키와 비밀번호를 `application.properties`에 직접 적어 커밋하지 마세요.**

### 3. 실행

Windows PowerShell:

```powershell
$env:DATABASE_PASSWORD = "DB 비밀번호"
$env:APIKEY = "API 키"
.\gradlew.bat bootRun
```

macOS / Linux:

```bash
DATABASE_PASSWORD="DB 비밀번호" APIKEY="API 키" sh ./gradlew bootRun
```

http://localhost:8080/api/programs 에서 프로그램 목록이 나오면 정상입니다.

### 4. 관리자 계정

회원가입하면 학생 계정이 만들어집니다. 관리자는 가입한 뒤 DB에서 권한을 바꿉니다.

```sql
UPDATE `user` SET role = 'ADMIN' WHERE login_id = '아이디';
```

## API

로그인이 필요한 API에는 `Authorization: Bearer <토큰>` 헤더를 보냅니다.
오류는 `{"code", "message"}` 형식으로 응답합니다.

| 메서드와 경로 | 권한 | 기능 |
|---|---|---|
| `POST /api/auth/signup`, `/api/auth/login` | 없음 | 가입, 로그인 |
| `GET, PUT /api/me` | 로그인 | 프로필 |
| `GET, POST /api/busy-times` · `PUT, DELETE /api/busy-times/{id}` | 로그인 | 시간표 |
| `GET /api/programs` | 없음 | 전체 프로그램 |
| `GET /api/programs/matches`, `/api/programs/{id}` | 로그인 | 내 기준 판정 |
| `POST /api/recommendations` | 로그인 | AI 플래너 |
| `POST /api/recommendations/tags` | 로그인 | 관심 태그 추천 |
| `GET, POST /api/participations` · `PATCH, DELETE /api/participations/{id}` | 로그인 | 신청 예정, 이수 처리, 취소 |
| `POST /api/admin/programs/extract` | 관리자 | 공지 분석(저장하지 않음) |
| `POST /api/admin/programs` · `PUT, DELETE /api/admin/programs/{id}` | 관리자 | 공지 등록, 수정, 삭제 (새 점수는 5~20점) |
| `GET /api/admin/programs/{id}/participations` | 관리자 | 프로그램별 학생 활동 |
| `PATCH /api/admin/participations/{id}` | 관리자 | 학생 활동 상태 변경 |

## 테스트

```powershell
.\gradlew.bat test
```

대부분 메모리 DB(H2)를 쓰지만, `BackendApplicationTests`는 MySQL에 접속하므로 위의 환경 변수가 필요합니다.

AI 추출 정확도는 실제 Gemini를 호출하므로 따로 실행합니다.

```powershell
$env:AI_EVAL = "1"
.\gradlew.bat test --tests "*ExtractionAccuracyTest"
```

결과는 [docs/ai-extraction-report.md](docs/ai-extraction-report.md)에 기록됩니다.
