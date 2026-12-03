package kr.ac.hansung.smartrent.domain.user.dto;

import java.time.LocalDateTime;

import kr.ac.hansung.smartrent.domain.user.entity.Approval;
import kr.ac.hansung.smartrent.domain.user.entity.Role;
import kr.ac.hansung.smartrent.domain.user.entity.User;

/** openapi.yaml StaffMember(B1-27): 관리자 권한 요청자 또는 관리자 한 명. createdAt은 가입 시각, requestedAt은 마지막 권한 요청 시각(B1-28) */
public record StaffResponse(Long id, Role role, String name, String department, String email, Approval approval,
	String rejectReason, LocalDateTime requestedAt, LocalDateTime createdAt) {

	public static StaffResponse of(User user) {
		return new StaffResponse(user.getId(), user.getRole(), user.getName(), user.getDepartment(), user.getEmail(),
			user.getApproval(), user.getRejectReason(), user.getStaffRequestedAt(), user.getCreatedAt());
	}
}
