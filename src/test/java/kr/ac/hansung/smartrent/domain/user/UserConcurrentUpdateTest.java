package kr.ac.hansung.smartrent.domain.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import com.jayway.jsonpath.JsonPath;
import kr.ac.hansung.smartrent.TestcontainersConfiguration;
import kr.ac.hansung.smartrent.domain.auth.service.VerificationCodeGenerator;
import kr.ac.hansung.smartrent.domain.user.dto.PasswordChangeRequest;
import kr.ac.hansung.smartrent.domain.user.entity.Approval;
import kr.ac.hansung.smartrent.domain.user.entity.Role;
import kr.ac.hansung.smartrent.domain.user.entity.User;
import kr.ac.hansung.smartrent.domain.user.repository.UserRepository;
import kr.ac.hansung.smartrent.domain.user.service.MyInfoService;
import kr.ac.hansung.smartrent.domain.user.service.StaffService;
import kr.ac.hansung.smartrent.global.mail.CodeMailer;
import kr.ac.hansung.smartrent.support.FakeMailer;
import kr.ac.hansung.smartrent.support.MutableClock;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * B1-29 서버 구현 후 확인할 것 1행. 비밀번호 변경이 계정을 읽은 뒤(비밀번호 해시 계산 직전)에 멈춰 세우고,
 * 그 사이에 관리자의 승인을 끝낸 다음 비밀번호 변경을 저장시켜 두 결과가 모두 남는지 확인
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Import({TestcontainersConfiguration.class, UserConcurrentUpdateTest.Fakes.class})
class UserConcurrentUpdateTest {

	static final Instant NOW = OffsetDateTime.parse("2026-10-07T10:00:00+09:00").toInstant();
	static final String CODE = "483920";
	static final String EMAIL = "overlap-staff@hansung.ac.kr";
	static final String OLD_PASSWORD = "staffPass1";
	static final String NEW_PASSWORD = "staffPass2";

	static class FixedCode extends VerificationCodeGenerator {
		@Override
		public String next() {
			return CODE;
		}
	}

	@TestConfiguration
	static class Fakes {
		@Bean
		@Primary
		MutableClock mutableClock() {
			return new MutableClock(NOW);
		}

		@Bean
		@Primary
		CodeMailer fakeMailer() {
			return new FakeMailer();
		}

		@Bean
		@Primary
		FixedCode fixedCode() {
			return new FixedCode();
		}
	}

	@Autowired
	MockMvc mvc;
	@Autowired
	MutableClock clock;
	@Autowired
	UserRepository users;
	@Autowired
	StaffService staffService;
	@Autowired
	MyInfoService myInfoService;
	@MockitoSpyBean
	PasswordEncoder passwordEncoder;

	private void sendCode(String purpose) throws Exception {
		mvc.perform(post("/api/v1/auth/email-codes").contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"" + EMAIL + "\",\"purpose\":\"" + purpose + "\"}")).andExpect(status().isOk());
	}

	private org.springframework.test.web.servlet.ResultActions login(String password) throws Exception {
		return mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"" + EMAIL + "\",\"password\":\"" + password + "\"}"));
	}

	@Test
	void B1_29_1_승인과_비밀번호_변경이_겹쳐도_두_결과가_모두_남는다() throws Exception {
		sendCode("SIGNUP");
		String signed = mvc.perform(post("/api/v1/auth/signup/staff").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"" + EMAIL + "\",\"code\":\"" + CODE + "\",\"password\":\"" + OLD_PASSWORD
					+ "\",\"name\":\"겹침직원\",\"department\":\"기자재실\"}"))
			.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		long staffId = ((Number) JsonPath.read(signed, "$.data.user.id")).longValue();
		long adminId = users.findByEmail("admin@hansung.ac.kr").orElseThrow().getId();
		clock.set(NOW.plusSeconds(120));
		sendCode("PASSWORD_RESET");

		CountDownLatch loaded = new CountDownLatch(1);
		CountDownLatch approved = new CountDownLatch(1);
		doAnswer(call -> {
			loaded.countDown();
			assertThat(approved.await(20, TimeUnit.SECONDS)).isTrue();
			return call.callRealMethod();
		}).when(passwordEncoder).encode(NEW_PASSWORD);

		ExecutorService pool = Executors.newSingleThreadExecutor();
		try {
			Future<?> change = pool.submit(() -> myInfoService.changePassword(staffId, new PasswordChangeRequest(CODE, NEW_PASSWORD)));
			assertThat(loaded.await(20, TimeUnit.SECONDS)).isTrue();
			staffService.approve(staffId, adminId);
			approved.countDown();
			change.get(30, TimeUnit.SECONDS);
		}
		finally {
			pool.shutdownNow();
		}

		User after = users.findById(staffId).orElseThrow();
		assertThat(after.getRole()).isEqualTo(Role.ADMIN);
		assertThat(after.getApproval()).isEqualTo(Approval.APPROVED);
		login(NEW_PASSWORD).andExpect(status().isOk()).andExpect(jsonPath("$.data.user.role").value("ADMIN"));
		login(OLD_PASSWORD).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"));
	}
}
