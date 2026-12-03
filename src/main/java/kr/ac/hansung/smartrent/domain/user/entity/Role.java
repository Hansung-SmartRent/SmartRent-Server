package kr.ac.hansung.smartrent.domain.user.entity;

/** 사용자 종류 (DB 설계 3절). STAFF는 관리자 권한을 요청한 직원(승인되면 ADMIN, B1-27) */
public enum Role {
	STUDENT, ADMIN, STAFF
}
