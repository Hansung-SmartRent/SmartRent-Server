package kr.ac.hansung.smartrent.domain.recommendation.client;

import java.util.Base64;
import java.util.List;
import java.util.Map;

import kr.ac.hansung.smartrent.domain.recommendation.config.AiProperties;
import kr.ac.hansung.smartrent.global.exception.BusinessException;
import kr.ac.hansung.smartrent.global.exception.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Gemini API REST 호출(외부 연결 3절). 키는 머리글 x-goog-api-key로만 보내고 로그에 남기지 않습니다.
 * 시간 초과(기본 20초)·키 오류·한도 초과(429)·서버 오류는 모두 AI_UNAVAILABLE이고 자동으로 다시 부르지 않습니다.
 */
@Slf4j
public class GeminiClient implements AiClient {

	private final RestClient restClient;
	private final AiProperties properties;
	private final JsonMapper jsonMapper;

	public GeminiClient(AiProperties properties, JsonMapper jsonMapper) {
		this.properties = properties;
		this.jsonMapper = jsonMapper;
		var http = java.net.http.HttpClient.newBuilder().connectTimeout(properties.timeout()).build();
		var factory = new JdkClientHttpRequestFactory(http);
		factory.setReadTimeout(properties.timeout());
		this.restClient = RestClient.builder().baseUrl(properties.baseUrl()).requestFactory(factory).build();
	}

	@Override
	public String generate(String prompt) {
		return send(List.of(Map.of("text", prompt)));
	}

	/** 사진은 base64로 요청 본문에 넣어 보냄(inline_data). 사진과 지시문 순서 */
	@Override
	public String generate(String prompt, byte[] image, String mimeType) {
		return send(List.of(
			Map.of("inline_data", Map.of("mime_type", mimeType, "data", Base64.getEncoder().encodeToString(image))),
			Map.of("text", prompt)));
	}

	private String send(List<? extends Map<String, ?>> parts) {
		Map<String, Object> body = Map.of(
			"contents", List.of(Map.of("parts", parts)),
			"generationConfig", Map.of("responseMimeType", "application/json"));
		try {
			String raw = restClient.post()
				.uri("/v1beta/models/{model}:generateContent", properties.modelId())
				.header("x-goog-api-key", properties.apiKey())
				.contentType(MediaType.APPLICATION_JSON)
				.body(body)
				.retrieve()
				.body(String.class);
			JsonNode text = jsonMapper.readTree(raw).path("candidates").path(0).path("content").path("parts").path(0).path("text");
			if (!text.isString()) {
				throw new BusinessException(ErrorCode.AI_UNAVAILABLE);
			}
			return text.asString();
		}
		catch (RestClientResponseException e) {
			// Google이 거절한 경우: 응답 번호(429 사용량 초과, 403 권한·결제 등)와 Google의 오류 종류(RESOURCE_EXHAUSTED 등)만 남긴다.
			// 오류 설명 문장은 남기지 않는다(외부 서비스 문장이라 무엇이 들어올지 보장할 수 없다)
			log.warn("Gemini 호출 실패: {} {}", e.getStatusCode().value(), googleReason(e.getResponseBodyAsString()));
			throw new BusinessException(ErrorCode.AI_UNAVAILABLE);
		}
		catch (RestClientException | tools.jackson.core.JacksonException e) {
			log.warn("Gemini 호출 실패: {}", e.getClass().getSimpleName());
			throw new BusinessException(ErrorCode.AI_UNAVAILABLE);
		}
	}

	/** Google 오류 응답 {"error":{"status":"RESOURCE_EXHAUSTED",...}}에서 오류 종류 이름만 꺼낸다. 대문자·밑줄 40자가 아니면 남기지 않는다 */
	private String googleReason(String body) {
		try {
			String status = jsonMapper.readTree(body).path("error").path("status").asString("");
			return status.matches("[A-Z_]{1,40}") ? status : "";
		}
		catch (RuntimeException e) {
			return "";
		}
	}
}
