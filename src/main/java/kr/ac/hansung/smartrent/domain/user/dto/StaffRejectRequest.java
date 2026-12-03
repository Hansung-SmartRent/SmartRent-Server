package kr.ac.hansung.smartrent.domain.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** openapi.yaml StaffRejectRequest(B1-27): 직원에게 보여 줄 거절 사유 */
public record StaffRejectRequest(
	@NotBlank(message = "거절 사유를 입력해 주세요.") @Size(max = 200, message = "거절 사유는 200자 이하로 입력해 주세요.") String reason) {
}
