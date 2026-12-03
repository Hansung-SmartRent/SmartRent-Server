package kr.ac.hansung.smartrent.domain.user.dto;

import java.util.List;

/** openapi.yaml StaffList(B1-27): 승인 대기 중인 관리자 권한 요청(요청 순서)과 지금 관리자 */
public record StaffListResponse(List<StaffResponse> requests, List<StaffResponse> admins) {
}
