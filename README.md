# SmartRent Backend

한성대 학생이 학교 기자재를 앱에서 찾고 예약하면, 기자재실 관리자가 기기 코드를 찍어 내주고 돌려받는 **기자재 대여 서비스 SmartRent의 백엔드 API 서버**입니다.

> 서버 코드와 설계 문서가 함께 있습니다. `main`이 운영 서버(https://hansung-smartrent.duckdns.org)에 배포된 버전입니다. 처음이라면 [시작하기](docs/시작하기.md)부터 읽으세요.

> **기능 규칙의 기준본은 이 레포의 [docs/design/기획안.md](docs/design/기획안.md) 하나입니다.** 팀이 쓰던 Word 파일(`SmartRent_서비스기획안_v2.docx`, `SmartRent_서비스기획안.docx`)과 정리 문서(`SmartRent_정리.md`)는 2026-09-28에 옮기기 전의 옛 사본이라 더 고치지 않고, 내용이 다르면 레포의 기획안.md가 맞습니다.

## 주요 기능

기준은 [기획안](docs/design/기획안.md)입니다. 괄호는 기획안 장 번호입니다.

- **가입과 승인**: 학교 메일 인증 → 학생증 제출 → 관리자 승인 뒤 대여 가능, 로그인 5번 실패 시 5분 잠금(1장)
- **내 정보**: 이메일·비밀번호·프로필 사진 변경, 경고 내역, 탈퇴(탈퇴하면 수령 전 예약 자동 취소)(1·7장)
- **기자재 조회**: 목록·검색·상세, 기기 코드로 찾기, 사진으로 비슷한 기자재 찾기(서버가 Gemini로 운영 중인 모델 중 최대 5개를 고름, 2·10장)
- **예약**: 아직 시작하지 않은 시간 칸 여러 개를 한 번에 신청, 동시에 겹치는 대수로 남은 수량 계산, 반출 기자재는 앞뒤 1시간 여유(3장)
- **대여 종류**: 하루 대여, 2일 이상 대여(다음 주 금요일까지), 장기 대여(6개월, 지도교수 승인 메일)(4장)
- **수령·현장 대여·반납**: 관리자가 기기 코드를 찍어 처리, 예약 시작에 내줄 기기가 없으면 경고 없이 즉시 취소(5·6장)
- **연장**: 일반 대여만 한 번(6장)
- **경고와 정지**: 노쇼·연체·파손 경고, 3회면 6개월 정지, 관리자 정정(7장)
- **운영 시간과 휴무일**: 공휴일은 공공데이터에서 자동으로 받고, 관리자는 임시 휴무·공휴일 운영과 운영 시간 변경. 걸리는 예약은 경고 없이 취소(8장)
- **알림**: 반납 전·즉시 반납·예약 취소·노쇼 푸시와 앱 알림함(9장)
- **AI 기자재 추천**: 사용 목적을 쓰면 Gemini가 우리 기자재 중에서 골라 줌(10장)
- **관리자 기능**: 학생 승인·정보 수정, 모델·기기 관리, 공지, 문의·구매 요청 답변, 이용 통계, 관리 기록(11·12장)

**기획안과 앱에 있는 기능은 모두 구현 범위**입니다. 만들지 않는 것은 [기획안 12장](docs/design/기획안.md#12-개발-범위에서-제외한-기능)에 적힌 연체료, 수령·반납 사진, 학생의 반납 신청, 시간 칸 임시 선점, 공간별 권한, 닉네임·학과뿐입니다.

## 문서 안내

`.md`는 **마크다운 파일**입니다. GitHub에서 열면 표와 제목이 정리된 문서로 보입니다. 이 레포의 문서는 모두 이 형식입니다.

| 파일 | 누가 읽나 | 무엇을 말하나 |
|---|---|---|
| **README.md** (이 파일) | 모두 | 레포의 입구. 무엇을 만드는지, 누가 무엇을 맡는지, 어떤 문서가 어디 있는지 |
| [docs/시작하기.md](docs/시작하기.md) | 팀원(사람) | 설치, 레포 받기, `.env` 만들기, 이슈 하나 끝내는 흐름, 브랜치·커밋·PR 규칙, 비밀정보 규칙, 막혔을 때 |
| [docs/CONVENTION.md](docs/CONVENTION.md) | 팀원 | 개발 규칙. 무엇이 기준 문서인지, 코드 규칙(시간·잠금·오류·비밀정보), 담당표, git 규칙(브랜치·커밋·PR·라벨), 규칙이 바뀔 때 함께 고칠 문서 |
| [docs/design/기획안.md](docs/design/기획안.md) | 모두 | **무엇을 만드는지**의 기준. 계정·예약·수령·반납·경고·휴무·알림·AI 추천·관리자 기능의 규칙과 이유, 만들지 않는 것(12장). 팀이 정한 결정도 여기에 바로 적음 |
| [docs/db/README.md](docs/db/README.md) | 백엔드 | **어떻게 저장하는지**. 표 22개와 칸, 삭제·보존, 대수 계산, **대여 상태 전이(기준)**, 판정 작업, 알림 종류 |
| [docs/api/README.md](docs/api/README.md) | 백엔드, 프론트 | API 공통 규칙(날짜·오류·권한·잠금), 오류 코드 52개, API 85개의 담당과 이슈, 헷갈리기 쉬운 업무 규칙 |
| [docs/api/openapi.yaml](docs/api/openapi.yaml) | 백엔드, 프론트, 도구 | API 하나하나의 주소·요청·응답·오류를 기계가 읽는 형식(OpenAPI 3.0)으로. [Swagger Editor](https://editor.swagger.io)에 붙여 넣으면 화면으로 보임 |
| [docs/외부연결.md](docs/외부연결.md) | 백엔드 | Gmail SMTP, FCM, Gemini API, 공휴일 공공데이터, S3의 준비물·환경변수·실패 처리·완료 기준, EC2 배포 요약 |
| [docs/issues/README.md](docs/issues/README.md) | 팀원 | 작업 이슈 44개 목록, 순서(선행 관계), 각자 첫 작업. 이슈마다 파일 하나(`B1-01.md` …) |
| [fixtures/README.md](fixtures/README.md) | 백엔드 | 처음 넣는 데이터(실제 기자재 35종 + 예시 모델 8종, 가짜 계정, 공휴일, 대여 예시)와 **확인 사례 26개** 읽는 법 |
| [.env.example](.env.example) | 팀원 | 필요한 환경변수 이름과 설명. 복사해서 `.env`로 씀(값은 올리지 않음) |
| [.github/pull_request_template.md](.github/pull_request_template.md) | 팀원 | PR을 열면 자동으로 채워지는 양식 |
| [.github/ISSUE_TEMPLATE/](.github/ISSUE_TEMPLATE/) | 팀원 | GitHub에서 새 이슈를 만들 때 고르는 양식 6개(feat, fix, docs, refactor, test, chore). 제목 머리와 라벨이 자동으로 붙음 |

**문서끼리 말이 다르면** 기획안 → DB 설계 → openapi.yaml → API README → 확인 사례 순서로 따르고, 틀린 쪽을 고칩니다. 앱 코드는 참고 자료입니다. 규칙이 바뀔 때 함께 고칠 문서는 [CONVENTION 5절](docs/CONVENTION.md#5-규칙이-바뀔-때-함께-맞출-것).

## 팀원 및 역할

| 담당 | GitHub | 담당 도메인 |
|---|---|---|
| 백엔드 1 | @umckee5696 | 초기 세팅, 인증·유저, 기자재·기기 코드·인식 결과 조회, 운영 시간·휴무일, 사진 저장, 기기 이상 신고, AI 추천, 공지·문의·구매 요청, 통계, 배포 |
| 백엔드 2 | @OSJ99071 | 예약, 수령, 현장 대여, 반납, 연장, 정정, 판정 작업, 경고·정지, 알림(알림함·푸시·설정) |
| 공동 | | ERD 확정, 추천값 확정 |

이슈별 담당은 [이슈 목록](docs/issues/README.md), API별 담당은 [API 명세 2절](docs/api/README.md#2-전체-api-목록과-담당).

## 기술 스택

원칙: **최신 안정판을 씁니다.** 최신이 아닌 것은 "이유"에 왜 그 버전인지 적습니다. 최신 버전은 2026-09-29에 확인했습니다.

| 구분 | 쓰는 것 | 현재 최신 | 이유 | 상태 |
|---|---|---|---|---|
| 언어 | Java 21 (LTS) | 27(2026-09, LTS 아님), 최신 LTS는 25 | 27은 6개월 뒤 지원이 끝나고 Spring Boot 4.1이 26까지만 지원해 제외. 25 대신 21: 라이브러리·배포 이미지·오류 해결 자료가 가장 많이 쌓인 LTS | 확정 |
| 프레임워크 | Spring Boot 4.1.1 | 4.1.1 | 최신 안정판(B1-01에서 2026-10-01 확인). 4.2는 11월 정식 예정인 시험판(M)이라 쓰지 않음 | 확정 |
| 빌드 | Gradle 9.x (Wrapper) | 9.8.0 | 최신. 따로 설치하지 않고 레포의 Wrapper가 같은 버전을 받음 | 확정 |
| DB | MySQL 9.7 LTS | 9.7 LTS (2026-04) | 최신 LTS. 9.x 중간 버전(Innovation)은 다음 버전이 나오면 지원이 끝나 쓰지 않음 | 확정 |
| ORM | Spring Data JPA | Spring Boot가 맞춘 버전 | 버전을 따로 고르지 않고 Spring Boot 4.1이 서로 맞춰 둔 버전을 씀(검증·보안도 같음) | 확정 |
| 검증 | Bean Validation | Spring Boot가 맞춘 버전 | 요청 값 검사를 어노테이션으로 한 곳에서 | 확정 |
| 인증 | Spring Security + JWT | Spring Boot가 맞춘 버전 | 앱이 쿠키 없이 토큰으로 로그인을 유지. refresh 토큰은 해시로 DB에 저장해 로그아웃·강제 만료 가능 | 확정 |
| API 문서 | springdoc-openapi 3.x (Swagger) | 3.1.1 | 최신. Spring Boot 4는 3.x만 지원 | 확정 |
| 푸시 알림 | Firebase Cloud Messaging (FCM) | 서비스라 버전 없음 | 무료, 안드로이드·iOS 모두 보냄 | 확정 |
| 인증 메일 | Gmail SMTP (개발용) | 서비스라 버전 없음 | 무료, 앱 비밀번호만 있으면 바로 씀. 운영용 메일은 배포 전에 다시 정함 | 확정 |
| AI 추천 | Gemini API 무료 등급 | 모델 ID는 B1-21에서 선정·실제 호출 확인 | 비용 없이 시작. 모델은 무료로 지원되는 것 중 최신으로 | 확정 |
| 공휴일 | 공공데이터포털 한국천문연구원 특일 정보 | 서비스라 버전 없음 | 대체공휴일까지 나오는 공식 출처 | 확정 |
| 서버 | AWS EC2 한 대(MySQL 같이 설치), 사진은 S3 | 서비스라 버전 없음 | 비용: RDS 없이 서버 한 대에 DB까지 둠. 사진은 서버 디스크 대신 S3 | 확정 |
| 테스트 | JUnit 6 | 6.x | 최신. Spring Boot 4가 기본으로 씀 | 확정 |

## 프로젝트 구조 (확정, B1-01)

```
src/main/java/kr/ac/hansung/smartrent/
├── global/
│   ├── config/          # 보안, Swagger, Clock, 스케줄러 설정, 필수 설정 검사
│   ├── security/        # JWT 발급·검증
│   ├── exception/       # 공통 예외, 오류 코드, 전역 예외 처리
│   ├── response/        # 공통 응답 형식
│   └── health/          # 배포 확인용 GET /api/v1/health
└── domain/              # 기능별 controller → service → repository → entity → dto
    ├── auth/            # 가입, 인증 메일, 로그인, 로그인 잠금          (백엔드 1)
    ├── user/            # 내 정보, 학생증, 탈퇴, 관리자 학생 관리      (백엔드 1)
    ├── equipment/       # 모델·기기, 기기 코드, 인식 결과 조회          (백엔드 1)
    ├── operation/       # 운영 시간, 휴무일, 공휴일 받기                (백엔드 1)
    ├── upload/          # 사진 저장(S3·로컬)                           (백엔드 1)
    ├── recommendation/  # AI 추천                                      (백엔드 1)
    ├── board/           # 공지, 문의, 구매 요청                         (백엔드 1)
    ├── statistics/      # 이용 통계, 관리 기록 조회                     (백엔드 1)
    ├── rental/          # 예약, 수령, 현장 대여, 반납, 연장, 정정, 판정 작업 (백엔드 2)
    ├── warning/         # 경고, 정지, 탈퇴 경고 보관                    (백엔드 2)
    └── notification/    # 알림함, 푸시, 알림 설정                       (백엔드 2)
```

## 실행과 시험

```bash
cp .env.example .env     # 값 채우기(시작하기 5절)
docker compose up -d mysql
./gradlew bootRun        # 윈도우: .\gradlew.bat bootRun
./gradlew test           # Docker가 켜져 있어야 함(시험용 MySQL을 따로 띄움)
```

- API 주소: http://localhost:8080/api/v1
- Swagger 화면: http://localhost:8080/swagger-ui/index.html
- 모든 응답: `{ "success": true, "message": "...", "data": { }, "errorCode": null }`. 오류 코드 목록은 [API 명세 1-6절](docs/api/README.md#1-6-오류-형식과-상태-코드).

## 브랜치

- `main`: 발표·배포용
- `dev`: 개발 통합(기본으로 일하는 브랜치). 기능 브랜치는 `dev`에서 만들고 PR로 `dev`에 합칩니다.
- 이름·커밋·PR 규칙: [시작하기 8절](docs/시작하기.md#8-브랜치커밋pr-규칙)

## 배포

AWS EC2 한 대에 서버와 MySQL 9.7, 사진은 S3, DB는 매일 `mysqldump`로 S3에 백업(확정). 아래 절차와 설정 파일(`deploy/`)은 이슈 [B1-25](docs/issues/B1-25.md)에서 만들었습니다.

리전은 시드니(`ap-southeast-2`)입니다. EC2도 S3 버킷과 같은 리전에 둡니다.

### 1. AWS에서 준비할 것

| 항목 | 값 |
|---|---|
| OS | Ubuntu Server 24.04 LTS, 64비트(x86). MySQL 9.7 공식 지원 플랫폼 |
| 사양 | `t3.small` (2 vCPU, 메모리 2GB). `t3.micro`(1GB)는 서버와 MySQL을 같이 돌리기에 모자람 |
| 디스크 | 20GB gp3 |
| 월 비용 | 하루 종일 켜 두면 약 25달러 (서버 시간당 0.0264달러로 약 19달러, 디스크와 공인 IP 몇 달러) |

- EC2 한 대를 만듭니다. 보안 그룹은 SSH(22)는 내 IP만, HTTP(80)와 HTTPS(443)는 모두에게 엽니다. 서버 포트(8080)와 MySQL(3306)은 열지 않습니다. 밖에서 오는 요청은 Nginx가 443으로 받아 서버 안에서 8080으로 넘깁니다.
- 탄력적 IP를 할당해 EC2에 연결합니다. 껐다 켜도 주소가 바뀌지 않습니다. EC2를 없앨 때는 탄력적 IP도 같이 해제합니다(연결 안 된 IP는 요금이 나감).
- 도메인(DuckDNS 무료 도메인 `hansung-smartrent.duckdns.org`)이 탄력적 IP를 가리키게 합니다. HTTPS 인증서를 받으려면 도메인이 필요합니다.
- EC2 IAM 역할을 만들어 붙입니다. 이 버킷 하나에 대한 객체 읽기·쓰기·삭제와 목록 보기 권한만 인라인 정책으로 줍니다.
- S3 `backup/`에 수명 주기 규칙을 넣어 오래된 덤프를 지웁니다. 접두사 `backup/`, 객체 생성 7일 뒤 만료로 둡니다(사진이 지워지지 않게 접두사를 꼭 넣음).

### 2. 서버에 설치

Java 21과 MySQL 9.7을 설치합니다. MySQL 9.7은 Ubuntu 기본 저장소에 없어서 MySQL 공식 APT 저장소를 등록합니다. 서명 열쇠 지문은 `BCA4 3417 C3B4 85DD 128E C6D4 B7B3 B788 A8D3 785C`입니다.

```bash
sudo apt-get update
curl -fsSL https://repo.mysql.com/RPM-GPG-KEY-mysql-2025 -o /tmp/mysql.asc
gpg --show-keys --with-fingerprint /tmp/mysql.asc   # 지문 확인
sudo install -d -m 0755 /etc/apt/keyrings
sudo gpg --dearmor -o /etc/apt/keyrings/mysql.gpg /tmp/mysql.asc
echo "deb [signed-by=/etc/apt/keyrings/mysql.gpg] http://repo.mysql.com/apt/ubuntu noble mysql-9.7-lts" \
  | sudo tee /etc/apt/sources.list.d/mysql.list
sudo apt-get update
sudo DEBIAN_FRONTEND=noninteractive apt-get install -y openjdk-21-jre-headless mysql-server
```

MySQL root는 비밀번호 없이 `sudo mysql`로만 들어갑니다. MySQL은 서버 안에서만 받게 하고, 메모리가 2GB라 스왑 2GB를 만듭니다.

```bash
printf "[mysqld]\nbind-address = 127.0.0.1\nmysqlx = OFF\n" | sudo tee /etc/mysql/mysql.conf.d/smartrent.cnf
sudo systemctl restart mysql

sudo fallocate -l 2G /swapfile && sudo chmod 600 /swapfile
sudo mkswap /swapfile && sudo swapon /swapfile
echo "/swapfile none swap sw 0 0" | sudo tee -a /etc/fstab
```

서버를 실행할 사용자와 폴더를 만듭니다.

```bash
sudo useradd --system --create-home --shell /usr/sbin/nologin smartrent
sudo mkdir -p /opt/smartrent /etc/smartrent
sudo chown smartrent:smartrent /opt/smartrent
```

서버 OS 시간대는 UTC 그대로 둡니다. 앱이 시작할 때 JVM 기본 시간대를 `Asia/Seoul`로 맞추고 DB에도 그 시간으로 저장합니다.

### 3. 빈 DB와 스키마

MySQL에 빈 `smartrent` DB와 접속 사용자를 만듭니다. 표는 직접 만들지 않습니다. 서버가 처음 켜질 때 Flyway가 `db/migration`을 순서대로 적용하고 `ddl-auto=validate`로 검사합니다.

```sql
CREATE DATABASE smartrent CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER 'smartrent'@'localhost' IDENTIFIED BY '비밀번호';
GRANT ALL PRIVILEGES ON smartrent.* TO 'smartrent'@'localhost';

-- 백업 전용 사용자(읽기와 덤프에 필요한 권한만)
CREATE USER 'smartrent_backup'@'localhost' IDENTIFIED BY '다른비밀번호';
GRANT SELECT, SHOW VIEW, TRIGGER, EVENT, LOCK TABLES ON smartrent.* TO 'smartrent_backup'@'localhost';
GRANT RELOAD, PROCESS ON *.* TO 'smartrent_backup'@'localhost';
```

서버 사용자에게는 전체 권한(`*.*`)을 주지 않습니다. MySQL 9.7의 `mysqldump --single-transaction`은 전체 권한인 `RELOAD`가 필요해서 백업 사용자를 따로 둡니다.

스키마를 바꾸는 배포 전에는 아래 5번의 백업을 먼저 한 번 실행합니다.

### 4. 서버 올리기

내 컴퓨터에서 `./gradlew bootJar`로 만든 `build/libs/smartrent-0.0.1-SNAPSHOT.jar`를 서버의 `/opt/smartrent/smartrent.jar`로 올립니다.

`/opt/smartrent/.env`는 `.env.example`을 복사해 채우고 서버에만 둡니다(`chmod 600` 소유자 `smartrent`).

| 항목 | 운영 값 |
|---|---|
| `DB_URL` | 포트를 맞춘 EC2의 MySQL 주소 |
| `DB_USERNAME` `DB_PASSWORD` | 3번에서 만든 값 |
| `JWT_SECRET` | 개발용과 다른 32자 이상 임의 문자열 |
| `STORAGE_MODE` `S3_BUCKET` | `s3`와 버킷 이름 |
| `AWS_ACCESS_KEY_ID` `AWS_SECRET_ACCESS_KEY` | **넣지 않음** (EC2 IAM 역할 사용) |
| `HOLIDAY_SYNC_ENABLED` `HOLIDAY_API_KEY` | `true`와 인증키 (노동절·제헌절은 처음 데이터에 없어 자동 받기로 채움) |
| `SEED_PROD_ENABLED` `ADMIN_EMAIL` `ADMIN_PASSWORD` | 기자재와 관리자 계정을 넣을 첫 실행에만 `true`와 관리자 정보. 가짜 학생·대여 데이터는 넣지 않음 |

```bash
sudo cp deploy/smartrent.service /etc/systemd/system/
sudo systemctl daemon-reload
sudo systemctl enable --now smartrent
curl http://localhost:8080/api/v1/health
```

#### HTTPS (Nginx와 Let's Encrypt)

앱은 `https://hansung-smartrent.duckdns.org`로 접속합니다. 휴대폰 앱은 암호화되지 않은 http 접속을 기본으로 막기 때문에 HTTPS가 필요합니다.

```bash
sudo apt install -y nginx certbot python3-certbot-nginx
sudo cp deploy/nginx-smartrent.conf /etc/nginx/sites-available/smartrent
sudo ln -s /etc/nginx/sites-available/smartrent /etc/nginx/sites-enabled/smartrent
sudo rm /etc/nginx/sites-enabled/default
sudo nginx -t && sudo systemctl reload nginx
sudo certbot --nginx -d hansung-smartrent.duckdns.org --redirect
sudo certbot renew --dry-run   # 자동 갱신 시험
```

certbot이 443 설정과 http에서 https로 돌려보내는 설정을 넣습니다. 인증서는 90일짜리이고 `certbot.timer`가 자동으로 갱신합니다. 갱신할 때 80 포트를 쓰므로 보안 그룹에서 80을 닫지 않습니다.

### 5. 매일 백업

백업 스크립트는 AWS CLI를 씁니다. [AWS 공식 설치 안내](https://docs.aws.amazon.com/cli/latest/userguide/getting-started-install.html)의 Linux x86 방법으로 설치합니다(`unzip` 필요).

```bash
sudo cp deploy/backup-db.sh /opt/smartrent/
sudo cp deploy/smartrent-backup.service deploy/smartrent-backup.timer /etc/systemd/system/
```

`/etc/smartrent/backup.env` (S3 위치):

```
S3_BUCKET=버킷이름
AWS_DEFAULT_REGION=ap-southeast-2
```

`/etc/smartrent/backup.cnf` (`chmod 600` 소유자 `smartrent`):

```
[client]
user=smartrent_backup
password=다른비밀번호
```

```bash
sudo systemctl daemon-reload
sudo systemctl enable --now smartrent-backup.timer
sudo systemctl start smartrent-backup.service   # 바로 한 번 실행
```

### 6. 복원

서버를 멈추고 백업 파일을 빈 `smartrent` DB에 넣습니다. 백업 사용자는 읽기 권한만 있어서 복원은 MySQL 관리자(`sudo mysql`)로 합니다.

```bash
sudo systemctl stop smartrent
aws s3 cp s3://버킷이름/backup/파일이름.sql.gz .
gunzip -c 파일이름.sql.gz | sudo mysql smartrent
sudo systemctl start smartrent
```
