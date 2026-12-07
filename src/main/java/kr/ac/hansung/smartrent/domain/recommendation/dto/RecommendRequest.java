package kr.ac.hansung.smartrent.domain.recommendation.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * openapi.yaml RecommendRequest. 지금 보낸 말 1~200자(B1-21) + 최근 대화 최대 10개(B1-31, 선택).
 * 대화는 서버에 저장하지 않고 이번 요청에만 씁니다.
 */
public record RecommendRequest(
	@NotBlank(message = "사용 목적을 입력해 주세요.") @Size(max = 200, message = "사용 목적은 200자 이하로 입력해 주세요.") String purpose,
	@Valid @Size(max = 10, message = "최근 대화는 10개까지 보낼 수 있습니다.") List<Turn> history) {

	public record Turn(
		@NotBlank(message = "대화의 말한 사람을 입력해 주세요.") @Pattern(regexp = "user|assistant", message = "대화의 말한 사람은 user 또는 assistant입니다.") String role,
		@NotBlank(message = "대화 내용을 입력해 주세요.") @Size(max = 1000, message = "대화 한 개는 1000자 이하로 보내 주세요.") String text) {
	}

	public List<Turn> historyOrEmpty() {
		return history == null ? List.of() : history;
	}
}
