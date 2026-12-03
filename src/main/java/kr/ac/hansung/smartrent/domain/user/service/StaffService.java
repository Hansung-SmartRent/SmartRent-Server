package kr.ac.hansung.smartrent.domain.user.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

import kr.ac.hansung.smartrent.domain.user.dto.MeResponse;
import kr.ac.hansung.smartrent.domain.user.dto.StaffListResponse;
import kr.ac.hansung.smartrent.domain.user.dto.StaffResponse;
import kr.ac.hansung.smartrent.domain.user.entity.Approval;
import kr.ac.hansung.smartrent.domain.user.entity.Role;
import kr.ac.hansung.smartrent.domain.user.entity.User;
import kr.ac.hansung.smartrent.domain.user.repository.UserRepository;
import kr.ac.hansung.smartrent.global.audit.AuditLogService;
import kr.ac.hansung.smartrent.global.exception.BusinessException;
import kr.ac.hansung.smartrent.global.exception.ErrorCode;
import kr.ac.hansung.smartrent.global.port.StaffAlert;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 직원의 관리자 권한 요청과 승인·거절(B1-27, 기획안 1장). 아무 관리자나 처리하고, 승인되면 관리자(ADMIN)가 됩니다.
 * 직원은 토큰 새로 받기로 바뀐 역할의 토큰을 받습니다. 승인·거절·다시 요청은 계정 행을 잠그고 처리합니다(B1-28).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StaffService {

	public static final String REQUEST_TITLE = "관리자 권한 요청";
	/** 관리 기록의 action(API 명세 3절 관리자 묶음) */
	public static final String APPROVE_STAFF = "APPROVE_STAFF";
	public static final String REJECT_STAFF = "REJECT_STAFF";

	private final UserRepository userRepository;
	private final AuditLogService auditLogService;
	private final StaffAlert staffAlert;
	private final MeAssembler meAssembler;
	private final Clock clock;

	public static String requestBody(User user) {
		return user.getName() + "(" + user.getDepartment() + ") 님이 관리자 권한을 요청했습니다.";
	}

	/** 승인 대기 직원은 마지막으로 요청한 순서대로(B1-28), 관리자는 가입 순서대로 */
	public StaffListResponse list() {
		Comparator<User> byCreated = Comparator.comparing(User::getCreatedAt, Comparator.nullsFirst(Comparator.naturalOrder()))
			.thenComparing(User::getId);
		Comparator<User> byRequested = Comparator.comparing(User::getStaffRequestedAt,
			Comparator.nullsFirst(Comparator.naturalOrder())).thenComparing(User::getId);
		List<StaffResponse> requests = userRepository.findAllByRole(Role.STAFF).stream()
			.filter(u -> u.getApproval() == Approval.PENDING)
			.sorted(byRequested)
			.map(StaffResponse::of)
			.toList();
		List<StaffResponse> admins = userRepository.findAllByRole(Role.ADMIN).stream()
			.sorted(byCreated)
			.map(StaffResponse::of)
			.toList();
		return new StaffListResponse(requests, admins);
	}

	@Transactional
	public StaffResponse approve(Long id, Long adminId) {
		User user = loadPending(id);
		user.approveStaff();
		auditLogService.record(APPROVE_STAFF, "관리자 권한 승인(사용자 id " + id + ", " + user.getName() + ")", adminId);
		staffAlert.toStaff(id, "관리자 권한 승인", "이제 관리자 화면을 쓸 수 있습니다.");
		return StaffResponse.of(userRepository.saveAndFlush(user));
	}

	@Transactional
	public StaffResponse reject(Long id, String reason, Long adminId) {
		User user = loadPending(id);
		String trimmed = reason.trim();
		user.rejectStaff(trimmed);
		auditLogService.record(REJECT_STAFF, "관리자 권한 거절(사용자 id " + id + ", " + user.getName() + "): " + trimmed, adminId);
		staffAlert.toStaff(id, "관리자 권한 요청 거절", trimmed);
		return StaffResponse.of(userRepository.saveAndFlush(user));
	}

	/** 거절된 직원만 다시 요청. 승인 대기로 돌리고 관리자 전원에게 다시 알림 */
	@Transactional
	public MeResponse requestAgain(Long userId) {
		User user = userRepository.findByIdForUpdate(userId).orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
		if (user.getRole() != Role.STAFF) {
			throw new BusinessException(ErrorCode.FORBIDDEN);
		}
		if (user.getApproval() != Approval.REJECTED) {
			throw new BusinessException(ErrorCode.APPROVAL_NOT_PENDING);
		}
		user.requestStaffAgain(LocalDateTime.now(clock));
		staffAlert.staffRequested(REQUEST_TITLE, requestBody(user));
		return meAssembler.toMe(userRepository.saveAndFlush(user));
	}

	private User loadPending(Long id) {
		User user = userRepository.findByIdForUpdate(id)
			.filter(u -> u.getRole() == Role.STAFF || isApprovedStaff(u))
			.orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
		if (user.getRole() != Role.STAFF || user.getApproval() != Approval.PENDING) {
			throw new BusinessException(ErrorCode.APPROVAL_NOT_PENDING);
		}
		return user;
	}

	/** 직원으로 가입해 이미 승인된 관리자. 동시에 승인하면 뒤 요청은 이 상태를 보고 409 */
	private boolean isApprovedStaff(User user) {
		return user.getRole() == Role.ADMIN && user.getStaffRequestedAt() != null;
	}
}
