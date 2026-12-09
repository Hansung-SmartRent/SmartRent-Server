package kr.ac.hansung.smartrent.domain.auth.config;

import kr.ac.hansung.smartrent.domain.auth.EmailPolicy;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** 서버를 켤 때 가입·인증에 허용할 학교 이메일 도메인을 설정값에서 읽어 EmailPolicy에 넣음 */
@Configuration
@EnableConfigurationProperties(EmailPolicyProperties.class)
public class EmailPolicyConfig {

	public EmailPolicyConfig(EmailPolicyProperties properties) {
		EmailPolicy.configure(properties.allowedEmailDomains());
	}
}
