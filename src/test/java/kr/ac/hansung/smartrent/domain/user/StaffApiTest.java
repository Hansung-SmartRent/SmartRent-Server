package kr.ac.hansung.smartrent.domain.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import com.jayway.jsonpath.JsonPath;
import kr.ac.hansung.smartrent.TestcontainersConfiguration;
import kr.ac.hansung.smartrent.domain.auth.service.VerificationCodeGenerator;
import kr.ac.hansung.smartrent.domain.notification.entity.Notification;
import kr.ac.hansung.smartrent.domain.notification.repository.NotificationRepository;
import kr.ac.hansung.smartrent.domain.user.entity.Role;
import kr.ac.hansung.smartrent.domain.user.entity.User;
import kr.ac.hansung.smartrent.domain.user.repository.UserRepository;
import kr.ac.hansung.smartrent.global.audit.AuditLog;
import kr.ac.hansung.smartrent.global.audit.AuditLogRepository;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** B1-27 서버 구현 후 확인할 것 1~9행. 메일은 시험용 FakeMailer, 인증번호는 483920. 10행은 운영 서버 실제 환경 확인 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Import({TestcontainersConfiguration.class, StaffApiTest.Fakes.class})
class StaffApiTest {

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

	/** 가입 응답: 토큰 두 개와 사용자 id */
	record Signed(long id, String access, String refresh) {
		String bearer() {
			return "Bearer " + access;
		}
	}

	@BeforeEach
	void reset() {
		clock.set(NOW);
	}

	private static String newEmail() {
		return "staff" + SEQ.incrementAndGet() + "@hansung.ac.kr";
	}

	private ResultActions json(MockHttpServletRequestBuilder request, String body) throws Exception {
		return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private ResultActions signupStaff(String email, String code, String name, String department) throws Exception {
		return json(post("/api/v1/auth/signup/staff"), "{\"email\":\"" + email + "\",\"code\":\"" + code
			+ "\",\"password\":\"staffPass1\",\"name\":\"" + name + "\",\"department\":\"" + department + "\"}");
	}

	private void sendCode(String email) throws Exception {
		json(post("/api/v1/auth/email-codes"), "{\"email\":\"" + email + "\",\"purpose\":\"SIGNUP\"}")
			.andExpect(status().isOk());
	}

	private Signed newStaff(String name) throws Exception {
		String email = newEmail();
		sendCode(email);
		String body = signupStaff(email, CODE, name, "공학관 기자재실").andExpect(status().isCreated())
			.andReturn().getResponse().getContentAsString();
		return new Signed(((Number) JsonPath.read(body, "$.data.user.id")).longValue(), JsonPath.read(body, "$.data.accessToken"),
			JsonPath.read(body, "$.data.refreshToken"));
	}

	private String admin() {
		return TestTokens.bearer(jwtEncoder, users.findByEmail("admin@hansung.ac.kr").orElseThrow().getId(), "ADMIN",
			NOW.plusSeconds(1800));
	}

	private String student() {
		return TestTokens.bearer(jwtEncoder, users.findByEmail("demo@hansung.ac.kr").orElseThrow().getId(), "STUDENT",
			NOW.plusSeconds(1800));
	}

	private ResultActions approve(long id) throws Exception {
		return mvc.perform(post("/api/v1/admin/staff/" + id + "/approve").header("Authorization", admin()));
	}

	private ResultActions reject(long id, String reason) throws Exception {
		return json(post("/api/v1/admin/staff/" + id + "/reject").header("Authorization", admin()),
			"{\"reason\":\"" + reason + "\"}");
	}

	private ResultActions requestAgain(String bearer) throws Exception {
		return mvc.perform(post("/api/v1/users/me/staff-request").header("Authorization", bearer));
	}

	private List<Notification> notificationsOf(long userId) {
		return notifications.findAll().stream().filter(n -> n.getUserId().equals(userId)).toList();
	}

	private List<Long> adminIds() {
		return users.findAllByRole(Role.ADMIN).stream().map(User::getId).toList();
	}

	private long staffRequestAlerts(String name) {
		return notifications.findAll().stream()
			.filter(n -> adminIds().contains(n.getUserId()) && n.getBody().startsWith(name + "(")).count();
	}

	private AuditLog lastAudit() {
		return auditLogs.findAll().getLast();
	}

	@Test
	void B1_27_1_직원_가입은_승인_대기_STAFF이고_관리자_전원에게_알림() throws Exception {
		String email = newEmail();
		sendCode(email);
		signupStaff(email, CODE, "김직원", "  공학관 기자재실 ").andExpect(status().isCreated())
			.andExpect(jsonPath("$.data.accessToken").isString())
			.andExpect(jsonPath("$.data.user.role").value("STAFF"))
			.andExpect(jsonPath("$.data.user.approval").value("PENDING"))
			.andExpect(jsonPath("$.data.user.name").value("김직원"))
			.andExpect(jsonPath("$.data.user.department").value("공학관 기자재실"))
			.andExpect(jsonPath("$.data.user.studentNumber").doesNotExist());
		List<Notification> alerts = notifications.findAll().stream()
			.filter(n -> n.getBody().equals("김직원(공학관 기자재실) 님이 관리자 권한을 요청했습니다.")).toList();
		assertThat(alerts).extracting(Notification::getUserId).containsExactlyInAnyOrderElementsOf(adminIds());
		assertThat(alerts).allSatisfy(n -> {
			assertThat(n.getTitle()).isEqualTo("관리자 권한 요청");
			assertThat(n.getKind().name()).isEqualTo("ACCOUNT");
			assertThat(n.getRelatedType()).isNull();
			assertThat(n.getRelatedId()).isNull();
		});
	}

	@Test
	void B1_27_2_가입_오류() throws Exception {
		signupStaff("demo@hansung.ac.kr", CODE, "김직원", "기자재실").andExpect(status().isConflict())
			.andExpect(jsonPath("$.errorCode").value("EMAIL_ALREADY_USED"));
		String email = newEmail();
		sendCode(email);
		signupStaff(email, "000000", "김직원", "기자재실").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errorCode").value("OTP_INVALID"));
		signupStaff("staff@gmail.com", CODE, "김직원", "기자재실").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errorCode").value("EMAIL_DOMAIN_NOT_ALLOWED"));
		signupStaff(email, CODE, " ", "기자재실").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
		signupStaff(email, CODE, "김직원", "").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
		assertThat(users.findByEmail(email)).isEmpty();
	}

	@Test
	void B1_27_3_목록은_승인_대기_직원을_요청_순서대로_관리자와_함께() throws Exception {
		Signed first = newStaff("먼저요청");
		clock.set(NOW.plusSeconds(60));
		Signed second = newStaff("나중요청");
		Signed rejected = newStaff("거절될직원");
		reject(rejected.id(), "소속 확인 불가").andExpect(status().isOk());
		String body = mvc.perform(get("/api/v1/admin/staff").header("Authorization", admin())).andExpect(status().isOk())
			.andReturn().getResponse().getContentAsString();
		List<Integer> requestIds = JsonPath.read(body, "$.data.requests[*].id");
		List<String> approvals = JsonPath.read(body, "$.data.requests[*].approval");
		List<String> adminRoles = JsonPath.read(body, "$.data.admins[*].role");
		assertThat(approvals).containsOnly("PENDING");
		assertThat(requestIds).doesNotContain((int) rejected.id());
		assertThat(requestIds.indexOf((int) first.id())).isLessThan(requestIds.indexOf((int) second.id()));
		assertThat(adminRoles).isNotEmpty().containsOnly("ADMIN");
		List<String> adminEmails = JsonPath.read(body, "$.data.admins[*].email");
		assertThat(adminEmails).contains("admin@hansung.ac.kr");
	}

	@Test
	void B1_27_4_승인하면_관리자가_되고_토큰_새로_받기로_관리자_API를_쓴다() throws Exception {
		Signed staff = newStaff("승인될직원");
		mvc.perform(get("/api/v1/admin/staff").header("Authorization", staff.bearer())).andExpect(status().isForbidden());
		approve(staff.id()).andExpect(status().isOk())
			.andExpect(jsonPath("$.data.role").value("ADMIN"))
			.andExpect(jsonPath("$.data.approval").value("APPROVED"));
		assertThat(lastAudit().getAction()).isEqualTo("APPROVE_STAFF");
		assertThat(lastAudit().getDetail()).contains("승인될직원");
		assertThat(notificationsOf(staff.id())).extracting(Notification::getTitle).contains("관리자 권한 승인");
		assertThat(notificationsOf(staff.id())).allSatisfy(n -> assertThat(n.getRelatedType()).isNull());

		String body = json(post("/api/v1/auth/token/refresh"), "{\"refreshToken\":\"" + staff.refresh() + "\"}")
			.andExpect(status().isOk()).andExpect(jsonPath("$.data.user.role").value("ADMIN"))
			.andReturn().getResponse().getContentAsString();
		String adminToken = "Bearer " + JsonPath.read(body, "$.data.accessToken");
		mvc.perform(get("/api/v1/admin/staff").header("Authorization", adminToken)).andExpect(status().isOk());
		mvc.perform(get("/api/v1/models").header("Authorization", adminToken)).andExpect(status().isOk());
	}

	@Test
	void B1_27_5_거절하면_사유가_내_정보에_보인다() throws Exception {
		Signed staff = newStaff("거절직원");
		reject(staff.id(), "  기자재실 직원 명단에 없음 ").andExpect(status().isOk())
			.andExpect(jsonPath("$.data.approval").value("REJECTED"))
			.andExpect(jsonPath("$.data.role").value("STAFF"));
		mvc.perform(get("/api/v1/users/me").header("Authorization", staff.bearer())).andExpect(status().isOk())
			.andExpect(jsonPath("$.data.approval").value("REJECTED"))
			.andExpect(jsonPath("$.data.rejectReason").value("기자재실 직원 명단에 없음"));
		assertThat(lastAudit().getAction()).isEqualTo("REJECT_STAFF");
		assertThat(notificationsOf(staff.id())).extracting(Notification::getTitle, Notification::getBody)
			.contains(tuple("관리자 권한 요청 거절", "기자재실 직원 명단에 없음"));
		reject(staff.id(), " ").andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
	}

	@Test
	void B1_27_6_거절된_직원이_다시_요청하면_승인_대기로_돌아가고_다시_알린다() throws Exception {
		Signed staff = newStaff("다시요청직원");
		reject(staff.id(), "소속을 정확히").andExpect(status().isOk());
		assertThat(staffRequestAlerts("다시요청직원")).isEqualTo(adminIds().size());
		requestAgain(staff.bearer()).andExpect(status().isOk())
			.andExpect(jsonPath("$.data.approval").value("PENDING"))
			.andExpect(jsonPath("$.data.rejectReason").doesNotExist());
		assertThat(staffRequestAlerts("다시요청직원")).isEqualTo(adminIds().size() * 2L);
		approve(staff.id()).andExpect(status().isOk());
		approve(staff.id()).andExpect(status().isConflict()).andExpect(jsonPath("$.errorCode").value("APPROVAL_NOT_PENDING"));
		// B1-29 2행: 이미 승인된 직원을 거절해도 409
		reject(staff.id(), "사유").andExpect(status().isConflict()).andExpect(jsonPath("$.errorCode").value("APPROVAL_NOT_PENDING"));
	}

	@Test
	void B1_27_7_상태가_맞지_않으면_거절() throws Exception {
		Signed staff = newStaff("상태확인직원");
		requestAgain(staff.bearer()).andExpect(status().isConflict())
			.andExpect(jsonPath("$.errorCode").value("APPROVAL_NOT_PENDING"));
		reject(staff.id(), "사유").andExpect(status().isOk());
		approve(staff.id()).andExpect(status().isConflict()).andExpect(jsonPath("$.errorCode").value("APPROVAL_NOT_PENDING"));
		reject(staff.id(), "사유").andExpect(status().isConflict())
			.andExpect(jsonPath("$.errorCode").value("APPROVAL_NOT_PENDING"));
		long demo = users.findByEmail("demo@hansung.ac.kr").orElseThrow().getId();
		approve(demo).andExpect(status().isNotFound()).andExpect(jsonPath("$.errorCode").value("NOT_FOUND"));
		approve(999999).andExpect(status().isNotFound());
	}

	@Test
	void B1_27_8_직원_토큰은_허용한_API만() throws Exception {
		Signed staff = newStaff("권한확인직원");
		String b = staff.bearer();
		mvc.perform(get("/api/v1/models").header("Authorization", b)).andExpect(status().isForbidden())
			.andExpect(jsonPath("$.errorCode").value("FORBIDDEN"));
		mvc.perform(get("/api/v1/rentals/me").header("Authorization", b)).andExpect(status().isForbidden());
		json(post("/api/v1/reservations").header("Authorization", b), "{}").andExpect(status().isForbidden());
		mvc.perform(get("/api/v1/admin/students").header("Authorization", b)).andExpect(status().isForbidden());
		mvc.perform(get("/api/v1/notices").header("Authorization", b)).andExpect(status().isForbidden());
		// B1-29 3행: 사진 찾기는 학생·관리자만
		mvc.perform(post("/api/v1/models/recognition").header("Authorization", b)).andExpect(status().isForbidden())
			.andExpect(jsonPath("$.errorCode").value("FORBIDDEN"));

		mvc.perform(get("/api/v1/users/me").header("Authorization", b)).andExpect(status().isOk())
			.andExpect(jsonPath("$.data.role").value("STAFF"));
		mvc.perform(get("/api/v1/notifications").header("Authorization", b)).andExpect(status().isOk());
		mvc.perform(post("/api/v1/notifications/read-all").header("Authorization", b)).andExpect(status().isOk());
		json(post("/api/v1/auth/logout").header("Authorization", b), "{\"refreshToken\":\"" + staff.refresh() + "\"}")
			.andExpect(status().isOk());
	}

	@Test
	void B1_27_9_학생은_다시_요청할_수_없고_학생_목록에_직원이_없다() throws Exception {
		Signed staff = newStaff("학생목록확인직원");
		requestAgain(student()).andExpect(status().isForbidden());
		String body = mvc.perform(get("/api/v1/admin/students").param("size", "100").header("Authorization", admin()))
			.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
		List<Integer> ids = JsonPath.read(body, "$.data.items[*].id");
		assertThat(ids).doesNotContain((int) staff.id());
		mvc.perform(get("/api/v1/admin/students/" + staff.id()).header("Authorization", admin()))
			.andExpect(status().isNotFound());
	}
}
