-- B1-28 직원이 관리자 권한을 마지막으로 요청한 시각. 승인 대기 목록을 이 순서로 보여 줍니다.
ALTER TABLE users ADD COLUMN staff_requested_at DATETIME NULL AFTER department;
UPDATE users SET staff_requested_at = created_at WHERE role = 'STAFF' OR (role = 'ADMIN' AND department IS NOT NULL);
