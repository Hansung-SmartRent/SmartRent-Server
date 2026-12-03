-- B1-27 직원 가입: users.role에 STAFF(관리자 권한을 요청한 직원)를 더하고 소속 칸을 둡니다. role은 VARCHAR(10)이라 그대로 둡니다.
ALTER TABLE users ADD COLUMN department VARCHAR(50) NULL AFTER student_number;
