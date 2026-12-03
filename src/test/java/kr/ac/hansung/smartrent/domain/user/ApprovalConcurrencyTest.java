package kr.ac.hansung.smartrent.domain.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import com.jayway.jsonpath.JsonPath;
import kr.ac.hansung.smartrent.TestcontainersConfiguration;
import kr.ac.hansung.smartrent.domain.auth.service.VerificationCodeGenerator;
import kr.ac.hansung.smartrent.domain.notification.repository.NotificationRepository;
import kr.ac.hansung.smartrent.domain.user.entity.Approval;
import kr.ac.hansung.smartrent.domain.user.entity.Role;
import kr.ac.hansung.smartrent.domain.user.entity.User;
import kr.ac.hansung.smartrent.domain.user.repository.UserRepository;
import kr.ac.hansung.smartrent.domain.user.service.AdminStudentService;
import kr.ac.hansung.smartrent.domain.user.service.StaffService;
import kr.ac.hansung.smartrent.global.audit.AuditLogRepository;
import kr.ac.hansung.smartrent.global.exception.BusinessException;
import kr.ac.hansung.smartrent.global.exception.ErrorCode;
import kr.ac.hansung.smartrent.global.mail.CodeMailer;
import kr.ac.hansung.smartrent.support.FakeMailer;
import kr.ac.hansung.smartrent.support.MutableClock;
import kr.ac.hansung.smartrent.support.TestTokens;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** B1-28 서버 구현 후 확인할 것 1~3행. 동시 처리는 두 스레드가 같은 순간에 서비스를 부르게 해서 확인 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Import({TestcontainersConfiguration.class, ApprovalConcurrencyTest.Fakes.class})
class ApprovalConcurrencyTest {

	static final Instant NOW = OffsetDateTime.parse("2026-10-07T10:00:00+09:00").toInstant();
	static final String CODE = "483920";
	static final AtomicInteger SEQ = new AtomicInteger();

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
	JwtEncoder jwtEncoder;
	@Autowired
	UserRepository users;
	@Autowired
	NotificationRepository notifications;
	@Autowired
	AuditLogRepository auditLogs;
	@Autowired
	StaffService staffService;
	@Autowired
	AdminStudentService adminStudentService;

	@BeforeEach
	void reset() {
		clock.set(NOW);
	}

	private long adminId() {
		return users.findByEmail("admin@hansung.ac.kr").orElseThrow().getId();
	}

	private User newStaff(String name) {
		return users.saveAndFlush(User.builder().role(Role.STAFF).email("lock-staff" + SEQ.incrementAndGet() + "@hansung.ac.kr")
			.passwordHash("x").name(name).department("기자재실").approval(Approval.PENDING)
			.staffRequestedAt(LocalDateTime.ofInstant(NOW, ZoneId.of("Asia/Seoul"))).build());
	}

	private User newPendingStudent(String name) {
		int n = SEQ.incrementAndGet();
		return users.saveAndFlush(User.builder().role(Role.STUDENT).email("lock-student" + n + "@hansung.ac.kr")
			.passwordHash("x").name(name).studentNumber(String.valueOf(2098000000L + n)).approval(Approval.PENDING).build());
	}

	/** 두 작업을 같은 순간에 시작해 결과(성공은 "OK", 실패는 오류 코드)를 모음 */
	private List<String> race(Callable<?> first, Callable<?> second) throws Exception {
		ExecutorService pool = Executors.newFixedThreadPool(2);
		CountDownLatch start = new CountDownLatch(1);
		try {
			List<Future<String>> futures = new ArrayList<>();
			for (Callable<?> task : List.of(first, second)) {
				futures.add(pool.submit(() -> {
					start.await();
					try {
						task.call();
						return "OK";
					}
					catch (BusinessException e) {
						return e.getErrorCode().name();
					}
				}));
			}
			start.countDown();
			List<String> results = new ArrayList<>();
			for (Future<String> f : futures) {
				results.add(f.get(30, TimeUnit.SECONDS));
			}
			return results;
		}
		finally {
			pool.shutdownNow();
		}
	}

	private long notificationsTo(long userId) {
		return notifications.findAll().stream().filter(n -> n.getUserId().equals(userId)).count();
	}

	private long auditsAbout(String action, long userId) {
		return auditLogs.findAll().stream()
			.filter(a -> a.getAction().equals(action) && a.getDetail().contains("id " + userId)).count();
	}

	@Test
	void B1_28_1_직원_요청을_동시에_승인하면_한_건만() throws Exception {
		long admin = adminId();
		User staff = newStaff("동시승인직원");
		List<String> results = race(() -> staffService.approve(staff.getId(), admin), () -> staffService.approve(staff.getId(), admin));
		assertThat(results).containsExactlyInAnyOrder("OK", ErrorCode.APPROVAL_NOT_PENDING.name());
		assertThat(users.findById(staff.getId()).orElseThrow().getRole()).isEqualTo(Role.ADMIN);
		assertThat(notificationsTo(staff.getId())).isEqualTo(1);
		assertThat(auditsAbout(StaffService.APPROVE_STAFF, staff.getId())).isEqualTo(1);
	}

	@Test
	void B1_28_1_직원_요청을_동시에_승인과_거절하면_한_건만() throws Exception {
		long admin = adminId();
		User staff = newStaff("승인거절직원");
		List<String> results = race(() -> staffService.approve(staff.getId(), admin),
			() -> staffService.reject(staff.getId(), "사유", admin));
		assertThat(results).containsExactlyInAnyOrder("OK", ErrorCode.APPROVAL_NOT_PENDING.name());
		assertThat(notificationsTo(staff.getId())).isEqualTo(1);
		assertThat(auditsAbout(StaffService.APPROVE_STAFF, staff.getId()) + auditsAbout(StaffService.REJECT_STAFF, staff.getId()))
			.isEqualTo(1);
	}

	@Test
	void B1_28_2_학생_가입을_동시에_승인과_반려하면_한_건만() throws Exception {
		long admin = adminId();
		User student = newPendingStudent("동시처리학생");
		List<String> results = race(() -> adminStudentService.approve(student.getId(), admin),
			() -> adminStudentService.reject(student.getId(), "사유", admin));
		assertThat(results).containsExactlyInAnyOrder("OK", ErrorCode.APPROVAL_NOT_PENDING.name());
		assertThat(notificationsTo(student.getId())).isEqualTo(1);
		assertThat(auditsAbout(AdminStudentService.APPROVE_STUDENT, student.getId())
			+ auditsAbout(AdminStudentService.REJECT_STUDENT, student.getId())).isEqualTo(1);
	}

	private String signupStaff(String name) throws Exception {
		String email = "order-staff" + SEQ.incrementAndGet() + "@hansung.ac.kr";
		mvc.perform(post("/api/v1/auth/email-codes").contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"" + email + "\",\"purpose\":\"SIGNUP\"}")).andExpect(status().isOk());
		return mvc.perform(post("/api/v1/auth/signup/staff").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"" + email + "\",\"code\":\"" + CODE + "\",\"password\":\"staffPass1\",\"name\":\"" + name
					+ "\",\"department\":\"기자재실\"}"))
			.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
	}

	@Test
	void B1_28_3_다시_요청하면_마지막_요청_순서로() throws Exception {
		String admin = TestTokens.bearer(jwtEncoder, adminId(), "ADMIN", NOW.plusSeconds(3600));
		String a = signupStaff("순서A");
		long aId = ((Number) JsonPath.read(a, "$.data.user.id")).longValue();
		mvc.perform(post("/api/v1/admin/staff/" + aId + "/reject").header("Authorization", admin)
			.contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"다시\"}")).andExpect(status().isOk());
		clock.set(NOW.plusSeconds(60));
		long bId = ((Number) JsonPath.read(signupStaff("순서B"), "$.data.user.id")).longValue();
		clock.set(NOW.plusSeconds(120));
		mvc.perform(post("/api/v1/users/me/staff-request").header("Authorization", "Bearer " + JsonPath.read(a, "$.data.accessToken")))
			.andExpect(status().isOk());

		String body = mvc.perform(get("/api/v1/admin/staff").header("Authorization", admin)).andExpect(status().isOk())
			.andReturn().getResponse().getContentAsString();
		List<Integer> ids = JsonPath.read(body, "$.data.requests[*].id");
		assertThat(ids.indexOf((int) bId)).isNotNegative().isLessThan(ids.indexOf((int) aId));
		List<String> aRequestedAt = JsonPath.read(body, "$.data.requests[?(@.id == " + aId + ")].requestedAt");
		assertThat(aRequestedAt).containsExactly("2026-10-07T10:02:00+09:00");
	}
}
