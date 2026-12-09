package kr.ac.hansung.smartrent.domain.auth;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import kr.ac.hansung.smartrent.global.exception.BusinessException;
import kr.ac.hansung.smartrent.global.exception.ErrorCode;

/**
 * 학교 이메일만 허용: 소문자로 바꾼 뒤 @ 뒤 전체가 허용 도메인 중 하나와 정확히 같아야 함(기획안 1장, 사례 AUTH-01)
 * 허용 도메인은 서버를 켤 때 설정값(smartrent.auth.allowed-email-domains, .env의 SCHOOL_EMAIL_DOMAINS)으로 정해지고,
 * 설정이 없으면 한성대학교 세 도메인을 씀(EmailPolicyConfig)
 */
public final class EmailPolicy {

	public static final List<String> DEFAULT_DOMAINS = List.of("hansung.ac.kr", "hansung.kr", "hansung.edu");

	private static volatile Set<String> allowedDomains = Set.copyOf(DEFAULT_DOMAINS);

	private EmailPolicy() {
	}

	/** 허용 도메인을 바꿈. 앞뒤 공백과 대소문자는 정리하고, 남는 값이 없으면 기본 세 도메인으로 되돌림 */
	public static void configure(Collection<String> domains) {
		Set<String> cleaned = new LinkedHashSet<>();
		if (domains != null) {
			for (String domain : domains) {
				if (domain != null && !domain.isBlank()) {
					cleaned.add(domain.trim().toLowerCase(Locale.ROOT));
				}
			}
		}
		allowedDomains = cleaned.isEmpty() ? Set.copyOf(DEFAULT_DOMAINS) : Set.copyOf(cleaned);
	}

	public static Set<String> allowedDomains() {
		return allowedDomains;
	}

	public static String normalize(String email) {
		return email.trim().toLowerCase(Locale.ROOT);
	}

	public static boolean isSchoolEmail(String email) {
		String e = normalize(email);
		int at = e.lastIndexOf('@');
		return at > 0 && allowedDomains.contains(e.substring(at + 1));
	}

	/** 학교 이메일이면 소문자로 바꿔 돌려주고, 아니면 EMAIL_DOMAIN_NOT_ALLOWED */
	public static String requireSchoolEmail(String email) {
		if (!isSchoolEmail(email)) {
			throw new BusinessException(ErrorCode.EMAIL_DOMAIN_NOT_ALLOWED);
		}
		return normalize(email);
	}
}
