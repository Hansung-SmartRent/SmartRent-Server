package kr.ac.hansung.smartrent.domain.equipment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import kr.ac.hansung.smartrent.TestcontainersConfiguration;
import kr.ac.hansung.smartrent.domain.equipment.entity.EquipmentModel;
import kr.ac.hansung.smartrent.domain.equipment.repository.EquipmentModelRepository;
import kr.ac.hansung.smartrent.domain.recommendation.client.AiClient;
import kr.ac.hansung.smartrent.domain.user.entity.User;
import kr.ac.hansung.smartrent.domain.user.repository.UserRepository;
import kr.ac.hansung.smartrent.global.exception.BusinessException;
import kr.ac.hansung.smartrent.global.exception.ErrorCode;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * B1-26 서버 구현 후 확인할 것 1~5·7행. 제공자는 시험용 가짜(FakeAi)로 바꿉니다. 6행은 RecognitionDisabledApiTest,
 * 실제 Gemini 호출(8행)은 운영 서버 실제 환경 확인으로 따로 기록합니다. 모델 key 48은 Insta360 EVO
 */
@SpringBootTest(properties = {"smartrent.ai.enabled=true", "smartrent.ai.api-key=test-only-key",
	"smartrent.ai.model-id=test-model"})
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Import({TestcontainersConfiguration.class, RecognitionApiTest.Fakes.class})
class RecognitionApiTest {

	static final Instant NOW = OffsetDateTime.parse("2026-10-07T10:05:00+09:00").toInstant();
	static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};

	/** 정해 둔 답을 돌려주고, 받은 지시문·사진 형식과 호출 횟수를 기록하는 가짜 제공자 */
	static class FakeAi implements AiClient {
		Supplier<String> answer = () -> "{\"modelIds\":[]}";
		final List<String> prompts = new ArrayList<>();
		final List<String> mimeTypes = new ArrayList<>();

		@Override
		public String generate(String prompt) {
			throw new AssertionError("사진 인식은 사진과 함께 불러야 합니다");
		}

		@Override
		public String generate(String prompt, byte[] image, String mimeType) {
			prompts.add(prompt);
			mimeTypes.add(mimeType);
			return answer.get();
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
		FakeAi fakeAi() {
			return new FakeAi();
		}
	}

	@Autowired
	MockMvc mvc;
	@Autowired
	JwtEncoder jwtEncoder;
	@Autowired
	UserRepository users;
	@Autowired
	EquipmentModelRepository models;
	@Autowired
	JdbcTemplate jdbc;
	@Autowired
	FakeAi ai;

	@BeforeEach
	void reset() {
		ai.prompts.clear();
		ai.mimeTypes.clear();
		ai.answer = () -> "{\"modelIds\":[]}";
	}

	private ResultActions recognize(MockMultipartFile file) throws Exception {
		String token = TestTokens.bearer(jwtEncoder, users.findByEmail("demo@hansung.ac.kr").orElseThrow().getId(), "STUDENT",
			NOW.plusSeconds(1800));
		var request = multipart("/api/v1/models/recognition");
		if (file != null) {
			request.file(file);
		}
		return mvc.perform(request.header("Authorization", token));
	}

	private static MockMultipartFile png() {
		return new MockMultipartFile("image", "photo.png", "image/png", PNG);
	}

	private EquipmentModel insta() {
		return model("48");
	}

	private EquipmentModel model(String key) {
		return models.findAll().stream().filter(m -> m.getModelKey().equals(key)).findFirst().orElseThrow();
	}

	/** 48이 아닌 운영 중인 모델 id를 n개 */
	private List<Long> others(int n) {
		long insta = insta().getId();
		return models.findAllByArchivedFalseOrderByIdAsc().stream().map(EquipmentModel::getId).filter(id -> id != insta)
			.limit(n).toList();
	}

	@Test
	void B1_26_1_AI가_고른_모델을_그_순서대로() throws Exception {
		long insta = insta().getId();
		long other = others(1).getFirst();
		ai.answer = () -> "{\"modelIds\":[" + insta + "," + other + "]}";
		recognize(png()).andExpect(status().isOk())
			.andExpect(jsonPath("$.data.items.length()").value(2))
			.andExpect(jsonPath("$.data.items[0].id").value(insta))
			.andExpect(jsonPath("$.data.items[0].name").value("Insta360 EVO"))
			.andExpect(jsonPath("$.data.items[0].availableNow").isNumber())
			.andExpect(jsonPath("$.data.items[1].id").value(other));
		assertThat(ai.mimeTypes).containsExactly("image/png");
	}

	@Test
	void B1_26_1_코드_울타리로_감싼_JSON도_읽는다() throws Exception {
		long insta = insta().getId();
		ai.answer = () -> "```json\n{\"modelIds\":[" + insta + "]}\n```";
		recognize(png()).andExpect(status().isOk()).andExpect(jsonPath("$.data.items[0].id").value(insta));
	}

	@Test
	void B1_26_2_AI가_고르지_않으면_404() throws Exception {
		recognize(png()).andExpect(status().isNotFound()).andExpect(jsonPath("$.errorCode").value("NOT_FOUND"));
		assertThat(ai.prompts).hasSize(1);
	}

	@Test
	void B1_26_3_없는_id_운영_종료_겹침을_버리고_최대_5개() throws Exception {
		EquipmentModel archived = model("47");
		List<Long> six = others(7).stream().filter(id -> !id.equals(archived.getId())).limit(6).toList();
		long insta = insta().getId();
		jdbc.update("UPDATE equipment_models SET archived = TRUE, name_key = NULL WHERE id = ?", archived.getId());
		try {
			ai.answer = () -> "{\"modelIds\":[999999," + archived.getId() + "," + insta + "," + insta + ","
				+ String.join(",", six.stream().map(String::valueOf).toList()) + "]}";
			recognize(png()).andExpect(status().isOk())
				.andExpect(jsonPath("$.data.items.length()").value(5))
				.andExpect(jsonPath("$.data.items[0].id").value(insta))
				.andExpect(jsonPath("$.data.items[1].id").value(six.get(0)))
				.andExpect(jsonPath("$.data.items[4].id").value(six.get(3)));

			ai.answer = () -> "{\"modelIds\":[999999," + archived.getId() + "]}";
			recognize(png()).andExpect(status().isNotFound()).andExpect(jsonPath("$.errorCode").value("NOT_FOUND"));
		}
		finally {
			jdbc.update("UPDATE equipment_models SET archived = FALSE, name_key = ? WHERE id = ?",
				EquipmentModel.nameKeyOf(archived.getName()), archived.getId());
		}
	}

	@Test
	void B1_26_4_사진이_없거나_jpg_png가_아니면_400이고_AI를_부르지_않는다() throws Exception {
		recognize(null).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("FILE_INVALID"));
		recognize(new MockMultipartFile("image", "memo.txt", "text/plain", "글자 파일".getBytes()))
			.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("FILE_INVALID"));
		// 이름과 형식만 png인 글자 파일
		recognize(new MockMultipartFile("image", "fake.png", "image/png", "not png".getBytes()))
			.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errorCode").value("FILE_INVALID"));
		assertThat(ai.prompts).isEmpty();
	}

	@Test
	void B1_26_5_AI_호출_실패는_503() throws Exception {
		ai.answer = () -> {
			throw new BusinessException(ErrorCode.AI_UNAVAILABLE);
		};
		recognize(png()).andExpect(status().isServiceUnavailable())
			.andExpect(jsonPath("$.errorCode").value("AI_UNAVAILABLE"));
		ai.answer = () -> "Insta360 EVO 같아요";
		recognize(png()).andExpect(status().isServiceUnavailable())
			.andExpect(jsonPath("$.errorCode").value("AI_UNAVAILABLE"));
		ai.answer = () -> "{\"items\":[]}";
		recognize(png()).andExpect(status().isServiceUnavailable());
		assertThat(ai.prompts).hasSize(3);
	}

	@Test
	void B1_26_7_지시문에는_운영_중인_모델만_있고_계정_정보는_없다() throws Exception {
		EquipmentModel archived = model("47");
		jdbc.update("UPDATE equipment_models SET archived = TRUE, name_key = NULL WHERE id = ?", archived.getId());
		try {
			recognize(png()).andExpect(status().isNotFound());
		}
		finally {
			jdbc.update("UPDATE equipment_models SET archived = FALSE, name_key = ? WHERE id = ?",
				EquipmentModel.nameKeyOf(archived.getName()), archived.getId());
		}
		String prompt = ai.prompts.getFirst();
		User demo = users.findByEmail("demo@hansung.ac.kr").orElseThrow();
		assertThat(prompt).contains("Insta360 EVO").contains("\"modelId\":" + insta().getId())
			.contains("\"category\":").contains("\"purpose\":");
		assertThat(prompt).doesNotContain("\"modelId\":" + archived.getId() + ",");
		assertThat(prompt).doesNotContain(demo.getEmail()).doesNotContain(demo.getName())
			.doesNotContain(demo.getStudentNumber()).doesNotContain("password");
		assertThat(prompt).doesNotContain("availableNow").doesNotContain("normalUnits");
	}

	@Test
	void B1_26_로그인하지_않으면_401() throws Exception {
		mvc.perform(multipart("/api/v1/models/recognition").file(png())).andExpect(status().isUnauthorized());
		assertThat(ai.prompts).isEmpty();
	}
}
