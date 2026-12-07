package kr.ac.hansung.smartrent.domain.recommendation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import kr.ac.hansung.smartrent.domain.recommendation.client.GeminiClient;
import kr.ac.hansung.smartrent.domain.recommendation.config.AiProperties;
import kr.ac.hansung.smartrent.global.exception.BusinessException;
import kr.ac.hansung.smartrent.global.exception.ErrorCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.databind.json.JsonMapper;

/**
 * B1-21 서버 구현 후 확인할 것 4·7행을 실제 HTTP 호출로 확인합니다. Gemini 대신 이 시험이 띄운 작은 서버에 붙입니다.
 * 키 오류·한도 초과(429)·시간 초과·답 모양 오류는 모두 AI_UNAVAILABLE이고 한 번만 부릅니다.
 * B1-30: Google이 거절하면 응답 번호와 오류 종류만 로그에 남고 설명 문장·키는 남지 않습니다.
 */
@ExtendWith(OutputCaptureExtension.class)
class GeminiClientTest {

	HttpServer server;
	final AtomicInteger hits = new AtomicInteger();
	final AtomicReference<String> lastPath = new AtomicReference<>();
	final AtomicReference<String> lastKeyHeader = new AtomicReference<>();
	volatile int statusCode = 200;
	volatile int firstStatusCode = 0;
	volatile String responseBody = "";
	volatile long delayMillis = 0;

	@BeforeEach
	void start() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/", this::handle);
		server.start();
	}

	@AfterEach
	void stop() {
		server.stop(0);
	}

	private void handle(HttpExchange ex) throws IOException {
		hits.incrementAndGet();
		lastPath.set(ex.getRequestURI().toString());
		lastKeyHeader.set(ex.getRequestHeaders().getFirst("x-goog-api-key"));
		ex.getRequestBody().readAllBytes();
		try {
			Thread.sleep(delayMillis);
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
		byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
		ex.getResponseHeaders().add("Content-Type", "application/json");
		int code = hits.get() == 1 && firstStatusCode != 0 ? firstStatusCode : statusCode;
		if (code != statusCode) {
			bytes = "{\"error\":{\"status\":\"UNAVAILABLE\"}}".getBytes(StandardCharsets.UTF_8);
		}
		ex.sendResponseHeaders(code, bytes.length == 0 ? -1 : bytes.length);
		if (bytes.length > 0) {
			ex.getResponseBody().write(bytes);
		}
		ex.close();
	}

	private GeminiClient client() {
		AiProperties p = new AiProperties(true, "test-only-key", "test-model", false,
			"http://127.0.0.1:" + server.getAddress().getPort(), Duration.ofMillis(800));
		return new GeminiClient(p, JsonMapper.builder().build(), Duration.ofMillis(10));
	}

	private static void assertUnavailable(Runnable call) {
		assertThatThrownBy(call::run).isInstanceOfSatisfying(BusinessException.class,
			e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_UNAVAILABLE));
	}

	@Test
	void B1_21_정상_답은_첫_후보의_글을_돌려주고_키는_머리글로만_보낸다() {
		responseBody = "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"{\\\"items\\\":[]}\"}]}}]}";
		assertThat(client().generate("지시문")).isEqualTo("{\"items\":[]}");
		assertThat(lastPath.get()).isEqualTo("/v1beta/models/test-model:generateContent").doesNotContain("test-only-key");
		assertThat(lastKeyHeader.get()).isEqualTo("test-only-key");
	}

	@Test
	void B1_21_7_한도_초과_429는_503이고_다시_부르지_않는다() {
		statusCode = 429;
		responseBody = "{\"error\":{\"status\":\"RESOURCE_EXHAUSTED\"}}";
		assertUnavailable(() -> client().generate("지시문"));
		assertThat(hits.get()).isEqualTo(1);
	}

	@Test
	void B1_21_4_키_오류는_503() {
		statusCode = 403;
		responseBody = "{\"error\":{\"status\":\"PERMISSION_DENIED\"}}";
		assertUnavailable(() -> client().generate("지시문"));
		assertThat(hits.get()).isEqualTo(1);
	}

	@Test
	void B1_21_4_시간_초과는_503이고_다시_부르지_않는다() {
		delayMillis = 2000;
		responseBody = "{\"candidates\":[]}";
		assertUnavailable(() -> client().generate("지시문"));
		assertThat(hits.get()).isEqualTo(1);
	}

	@Test
	void B1_21_4_후보가_없는_답은_503() {
		responseBody = "{\"candidates\":[]}";
		assertUnavailable(() -> client().generate("지시문"));
		responseBody = "HTML 오류 페이지";
		assertUnavailable(() -> client().generate("지시문"));
	}

	@Test
	void B1_21_켜져_있는데_키나_모델_ID가_비면_이름만_알리고_멈춘다() {
		assertThatThrownBy(() -> new AiProperties(true, "", "", false, "http://x", Duration.ofSeconds(20)))
			.hasMessageContaining("GEMINI_API_KEY").hasMessageContaining("AI_MODEL_ID");
		assertThatThrownBy(() -> new AiProperties(true, "secret-value", " ", false, "http://x", Duration.ofSeconds(20)))
			.hasMessageContaining("AI_MODEL_ID").hasMessageNotContaining("secret-value");
		assertThat(new AiProperties(true, "secret-value", "m", false, "http://x", null).toString()).doesNotContain("secret-value");
	}

	@Test
	void B1_30_1_한도_초과면_응답_번호와_오류_종류만_남고_설명과_키는_남지_않는다(CapturedOutput output) {
		statusCode = 429;
		responseBody = "{\"error\":{\"code\":429,\"status\":\"RESOURCE_EXHAUSTED\",\"message\":\"설명 문장 student@hansung.ac.kr\"}}";
		assertUnavailable(() -> client().generate("지시문"));
		assertThat(hits.get()).isEqualTo(1);
		assertThat(output).contains("Gemini 호출 실패: 429 RESOURCE_EXHAUSTED")
			.doesNotContain("설명 문장").doesNotContain("student@hansung.ac.kr").doesNotContain("test-only-key");
	}

	@Test
	void B1_30_2_오류_종류가_규칙에_안_맞으면_응답_번호만_남긴다(CapturedOutput output) {
		statusCode = 403;
		responseBody = "{\"error\":{\"status\":\"permission denied for user someone\"}}";
		assertUnavailable(() -> client().generate("지시문"));
		assertThat(output).contains("Gemini 호출 실패: 403").doesNotContain("someone");
	}

	@Test
	void B1_30_3_본문이_JSON이_아니어도_응답_번호를_남긴다(CapturedOutput output) {
		statusCode = 500;
		responseBody = "<html>server error</html>";
		assertUnavailable(() -> client().generate("지시문"));
		assertThat(output).contains("Gemini 호출 실패: 500").doesNotContain("<html>");
	}

	@Test
	void B1_31_과부하_503이면_다시_불러_성공한다() {
		firstStatusCode = 503;
		responseBody = "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"{\\\"items\\\":[]}\"}]}}]}";
		assertThat(client().generate("지시문")).isEqualTo("{\"items\":[]}");
		assertThat(hits.get()).isEqualTo(2);
	}

	@Test
	void B1_31_과부하가_이어지면_세_번까지만_부르고_503() {
		statusCode = 503;
		responseBody = "{\"error\":{\"status\":\"UNAVAILABLE\"}}";
		assertUnavailable(() -> client().generate("지시문"));
		assertThat(hits.get()).isEqualTo(3);
	}
}
