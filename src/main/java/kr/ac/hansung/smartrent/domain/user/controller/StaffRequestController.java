package kr.ac.hansung.smartrent.domain.user.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import kr.ac.hansung.smartrent.domain.user.dto.MeResponse;
import kr.ac.hansung.smartrent.domain.user.service.StaffService;
import kr.ac.hansung.smartrent.global.response.ApiResponse;
import kr.ac.hansung.smartrent.global.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 거절된 관리자 권한 요청 다시 하기(B1-27). 직원만 */
@Tag(name = "내 정보")
@RestController
@RequestMapping("/api/v1/users/me/staff-request")
@RequiredArgsConstructor
public class StaffRequestController {

	private final StaffService staffService;

	@Operation(summary = "관리자 권한 다시 요청")
	@PostMapping
	@PreAuthorize("hasRole('STAFF')")
	public ApiResponse<MeResponse> requestAgain() {
		return ApiResponse.ok(staffService.requestAgain(CurrentUser.id()));
	}
}
