package kr.ac.hansung.smartrent.domain.auth;

import static org.assertj.core.api.Assertions.assertThat;

import kr.ac.hansung.smartrent.domain.auth.config.EmailPolicyConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** 허용 도메인을 설정값(smartrent.auth.allowed-email-domains)으로 바꿀 수 있는지. DB 없이 설정 클래스만 띄움 */
class EmailPolicyConfigTest {

	private final ApplicationContextRunner runner = new ApplicationContextRunner()
		.withUserConfiguration(EmailPolicyConfig.class);

	/** 허용 도메인은 서버 전체가 함께 쓰는 값이라 다른 시험에 남지 않게 기본값으로 되돌림 */
	@AfterEach
	void 기본값으로_되돌림() {
		EmailPolicy.configure(null);
	}

	@Test
	void AUTH_01_설정이_없으면_기본_세_도메인() {
		runner.run(context -> {
			assertThat(EmailPolicy.allowedDomains()).containsExactlyInAnyOrderElementsOf(EmailPolicy.DEFAULT_DOMAINS);
			assertThat(EmailPolicy.isSchoolEmail("demo@hansung.ac.kr")).isTrue();
			assertThat(EmailPolicy.isSchoolEmail("a@alpha.ac.kr")).isFalse();
		});
	}

	@Test
	void AUTH_01_설정을_바꾸면_그_도메인만_허용() {
		runner.withPropertyValues("smartrent.auth.allowed-email-domains=alpha.ac.kr, Alpha.EDU").run(context -> {
			assertThat(EmailPolicy.isSchoolEmail("a@alpha.ac.kr")).isTrue();
			assertThat(EmailPolicy.isSchoolEmail("A@ALPHA.edu")).isTrue();
			assertThat(EmailPolicy.isSchoolEmail("a@myalpha.ac.kr")).isFalse();
			assertThat(EmailPolicy.isSchoolEmail("demo@hansung.ac.kr")).isFalse();
		});
	}

	@Test
	void AUTH_01_빈_설정은_기본값으로() {
		runner.withPropertyValues("smartrent.auth.allowed-email-domains=").run(context ->
			assertThat(EmailPolicy.allowedDomains()).containsExactlyInAnyOrderElementsOf(EmailPolicy.DEFAULT_DOMAINS));
	}
}
