package kr.ac.hansung.smartrent.domain.auth.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** application.yml smartrent.auth (.env의 SCHOOL_EMAIL_DOMAINS, 쉼표로 구분). 비어 있으면 기본 세 도메인 */
@ConfigurationProperties(prefix = "smartrent.auth")
public record EmailPolicyProperties(List<String> allowedEmailDomains) {
}
