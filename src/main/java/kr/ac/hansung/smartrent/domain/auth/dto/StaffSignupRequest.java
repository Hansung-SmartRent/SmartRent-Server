package kr.ac.hansung.smartrent.domain.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** openapi.yaml StaffSignupRequest(B1-27). 이메일·인증번호·비밀번호 규칙은 학생 가입과 같음 */
public record StaffSignupRequest(
	@NotBlank(message = "이메일을 입력해 주세요.") @Email(message = "이메일 형식을 확인해 주세요.") String email,
	@NotBlank(message = "인증번호를 입력해 주세요.") @Pattern(regexp = "^[0-9]{6}$", message = "인증번호 6자리를 입력해 주세요.") String code,
	@NotBlank(message = "비밀번호를 입력해 주세요.") @Size(min = 8, max = 64, message = "비밀번호는 8자 이상 64자 이하로 입력해 주세요.") String password,
	@NotBlank(message = "이름을 입력해 주세요.") @Size(max = 30, message = "이름은 30자 이하로 입력해 주세요.") String name,
	@NotBlank(message = "소속을 입력해 주세요.") @Size(max = 50, message = "소속은 50자 이하로 입력해 주세요.") String department) {
}
