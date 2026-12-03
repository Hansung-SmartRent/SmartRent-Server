package kr.ac.hansung.smartrent.domain.equipment;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.OffsetDateTime;

import kr.ac.hansung.smartrent.TestcontainersConfiguration;
import kr.ac.hansung.smartrent.domain.user.repository.UserRepository;
import kr.ac.hansung.smartrent.support.TestTokens;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** B1-26 서버 구현 후 확인할 것 6행: AI_ENABLED=false면 사진 인식은 503(대체 결과 없음) */
@SpringBootTest(properties = "smartrent.ai.enabled=false")
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Import(TestcontainersConfiguration.class)
class RecognitionDisabledApiTest {

	static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};

	@Autowired
	MockMvc mvc;
	@Autowired
	JwtEncoder jwtEncoder;
	@Autowired
	UserRepository users;

	@Test
	void B1_26_6_AI가_꺼져_있으면_503() throws Exception {
		String token = TestTokens.bearer(jwtEncoder, users.findByEmail("demo@hansung.ac.kr").orElseThrow().getId(), "STUDENT",
			Instant.now().plusSeconds(1800));
		mvc.perform(multipart("/api/v1/models/recognition").file(new MockMultipartFile("image", "photo.png", "image/png", PNG))
			.header("Authorization", token))
			.andExpect(status().isServiceUnavailable())
			.andExpect(jsonPath("$.errorCode").value("AI_UNAVAILABLE"));
	}
}
