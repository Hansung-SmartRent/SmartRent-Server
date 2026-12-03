package kr.ac.hansung.smartrent.domain.user.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kr.ac.hansung.smartrent.domain.user.dto.StaffListResponse;
import kr.ac.hansung.smartrent.domain.user.dto.StaffRejectRequest;
import kr.ac.hansung.smartrent.domain.user.dto.StaffResponse;
import kr.ac.hansung.smartrent.domain.user.service.StaffService;
import kr.ac.hansung.smartrent.global.response.ApiResponse;
import kr.ac.hansung.smartrent.global.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 관리자 관리(B1-27). 관리자만(SecurityConfig /api/v1/admin/**) */
@Tag(name = "관리자 관리")
@RestController
@RequestMapping("/api/v1/admin/staff")
@RequiredArgsConstructor
public class AdminStaffController {

	private final StaffService staffService;

	@Operation(summary = "관리자 권한 요청 목록과 지금 관리자")
	@GetMapping
	public ApiResponse<StaffListResponse> list() {
		return ApiResponse.ok(staffService.list());
	}

	@Operation(summary = "관리자 권한 승인")
	@PostMapping("/{id}/approve")
	public ApiResponse<StaffResponse> approve(@PathVariable Long id) {
		return ApiResponse.ok(staffService.approve(id, CurrentUser.id()));
	}

	@Operation(summary = "관리자 권한 거절")
	@PostMapping("/{id}/reject")
	public ApiResponse<StaffResponse> reject(@PathVariable Long id, @Valid @RequestBody StaffRejectRequest request) {
		return ApiResponse.ok(staffService.reject(id, request.reason(), CurrentUser.id()));
	}
}
