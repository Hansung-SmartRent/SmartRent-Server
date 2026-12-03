package kr.ac.hansung.smartrent.global.port;

/**
 * 직원 가입·관리자 권한 알림(알림 종류 ACCOUNT, B1-27). 직원은 학생 상세 화면으로 열 수 없어 연결 대상(relatedType)을 두지 않습니다.
 * 구현은 NotificationService.
 */
public interface StaffAlert {

	/** 관리자 전원에게(관리자 권한 요청) */
	void staffRequested(String title, String body);

	/** 직원 한 명에게(승인·거절 결과) */
	void toStaff(Long userId, String title, String body);
}
