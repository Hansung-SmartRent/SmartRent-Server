package kr.ac.hansung.smartrent.domain.recommendation.service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import kr.ac.hansung.smartrent.domain.equipment.entity.EquipmentModel;
import kr.ac.hansung.smartrent.domain.equipment.repository.EquipmentModelRepository;
import kr.ac.hansung.smartrent.domain.recommendation.client.AiClient;
import kr.ac.hansung.smartrent.domain.recommendation.config.AiProperties;
import kr.ac.hansung.smartrent.domain.recommendation.dto.RecommendRequest;
import kr.ac.hansung.smartrent.domain.recommendation.dto.RecommendationResponse;
import kr.ac.hansung.smartrent.domain.recommendation.entity.RecommendationLog;
import kr.ac.hansung.smartrent.domain.recommendation.repository.RecommendationLogRepository;
import kr.ac.hansung.smartrent.global.exception.BusinessException;
import kr.ac.hansung.smartrent.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * AI 기자재 찾기 도우미(B1-21, B1-31, 외부 연결 3절). 고정 안내서(assistant/guide.md), 기자재 정보, 7일 운영일,
 * 이 학생의 진행 중인 예약·대여와 경고·정지 상태, 최근 대화를 넘기고 도우미의 답(message)과 추천(items)을 받습니다.
 * 이메일·이름·학번은 넣지 않습니다. AI가 돌려준 modelId 중 우리 목록에 있는 것만 돌려주고, 요청·결과를 recommendation_logs에 남깁니다.
 */
@Service
@RequiredArgsConstructor
public class RecommendationService {

	/** 대체 추천일 때 recommendation_logs.model_id_used에 남기는 표시 */
	public static final String FALLBACK = "fallback";
	static final int FALLBACK_LIMIT = 3;
	static final int ITEM_LIMIT = 3;
	static final int MESSAGE_LIMIT = 1500;
	private static final String GUIDE = readGuide();

	private final AiClient aiClient;
	private final AiProperties properties;
	private final EquipmentModelRepository modelRepository;
	private final RecommendationLogRepository logRepository;
	private final JsonMapper jsonMapper;
	private final AssistantContext context;

	/** 앞 대화 없이 사용 목적만 보내는 호출 */
	public RecommendationResponse recommend(Long userId, String purpose) {
		return recommend(userId, purpose, List.of());
	}

	/** AI 응답을 기다리는 동안 DB 연결을 잡지 않도록 트랜잭션으로 묶지 않음. 기록 저장은 저장소가 따로 처리 */
	public RecommendationResponse recommend(Long userId, String purpose, List<RecommendRequest.Turn> history) {
		String trimmed = purpose.trim();
		List<EquipmentModel> models = modelRepository.findAllByArchivedFalseOrderByIdAsc();
		RecommendationResponse response;
		String modelIdUsed;
		if (properties.enabled()) {
			String answer = aiClient.generate(prompt(models, trimmed, history, userId));
			response = new RecommendationResponse(parse(answer, models), properties.modelVerified(), message(answer));
			modelIdUsed = properties.modelId();
		}
		else {
			response = new RecommendationResponse(fallback(models, trimmed), false, null);
			modelIdUsed = FALLBACK;
		}
		logRepository.save(RecommendationLog.builder()
			.userId(userId)
			.purpose(trimmed)
			.resultJson(jsonMapper.writeValueAsString(response))
			.modelIdUsed(modelIdUsed)
			.build());
		return response;
	}

	/** 앞 대화·학생 상태 없이 사용 목적만 넣은 지시문 */
	String prompt(List<EquipmentModel> models, String purpose) {
		return prompt(models, purpose, List.of(), null);
	}

	/** 제공자에게 보내는 지시문: 고정 안내서 + 지금 시각 + 기자재 정보 + 7일 운영일 + 학생 상태 + 최근 대화 + 지금 보낸 말 */
	String prompt(List<EquipmentModel> models, String purpose, List<RecommendRequest.Turn> history, Long userId) {
		StringBuilder talk = new StringBuilder();
		for (RecommendRequest.Turn t : history) {
			talk.append("assistant".equals(t.role()) ? "도우미: " : "학생: ").append(t.text().trim()).append('\n');
		}
		Map<String, Object> student = userId == null ? Map.of() : context.student(userId);
		return """
			%s

			# 지금 시각
			%s

			# 기자재 정보(이 목록에 있는 것만 학교 기자재다)
			%s

			# 운영일(오늘부터 7일)
			%s

			# 학생 상태(이 학생 본인의 정보)
			%s

			# 최근 대화
			%s
			# 학생이 지금 보낸 말
			%s

			5절 모양의 JSON 하나로만 답해.
			""".formatted(GUIDE, context.now(), jsonMapper.writeValueAsString(context.models(models)),
			jsonMapper.writeValueAsString(context.days(models)), jsonMapper.writeValueAsString(student),
			talk.isEmpty() ? "(없음)\n" : talk, purpose);
	}

	/** AI 답(JSON)을 읽어 우리 목록에 있는 modelId만 남김(최대 3개). JSON이 아니면 AI_UNAVAILABLE */
	List<RecommendationResponse.Item> parse(String text, List<EquipmentModel> models) {
		Map<Long, EquipmentModel> byId = models.stream().collect(Collectors.toMap(EquipmentModel::getId, Function.identity()));
		JsonNode root;
		try {
			root = jsonMapper.readTree(stripFence(text));
		}
		catch (JacksonException e) {
			throw new BusinessException(ErrorCode.AI_UNAVAILABLE);
		}
		JsonNode items = root.path("items");
		boolean hasMessage = !root.path("message").asString("").isBlank();
		if (!items.isArray()) {
			if (hasMessage && items.isMissingNode()) {
				return List.of();
			}
			throw new BusinessException(ErrorCode.AI_UNAVAILABLE);
		}
		List<RecommendationResponse.Item> result = new ArrayList<>();
		for (JsonNode item : items) {
			EquipmentModel model = item.path("modelId").canConvertToLong() ? byId.get(item.path("modelId").asLong()) : null;
			if (model != null && result.size() < ITEM_LIMIT && result.stream().noneMatch(r -> r.modelId().equals(model.getId()))) {
				result.add(new RecommendationResponse.Item(model.getId(), model.getName(), item.path("reason").asString("")));
			}
		}
		return result;
	}

	/** 답의 message(도우미가 쓴 말). 없거나 비면 null, 너무 길면 자름 */
	String message(String text) {
		try {
			String m = jsonMapper.readTree(stripFence(text)).path("message").asString("").trim();
			if (m.isEmpty()) {
				return null;
			}
			return m.length() > MESSAGE_LIMIT ? m.substring(0, MESSAGE_LIMIT) : m;
		}
		catch (JacksonException e) {
			return null;
		}
	}

	/** 개발용 대체 추천: 모델 이름에 사용 목적의 단어가 들어간 모델 3개까지 */
	List<RecommendationResponse.Item> fallback(List<EquipmentModel> models, String purpose) {
		List<String> words = List.of(purpose.toLowerCase(Locale.ROOT).split("\\s+")).stream().filter(w -> !w.isBlank()).toList();
		return models.stream()
			.filter(m -> words.stream().anyMatch(w -> m.getName().toLowerCase(Locale.ROOT).contains(w)))
			.limit(FALLBACK_LIMIT)
			.map(m -> new RecommendationResponse.Item(m.getId(), m.getName(), "모델 이름에 사용 목적의 단어가 들어 있습니다(개발용 대체 추천)."))
			.toList();
	}

	/** 답을 ```json ... ``` 으로 감싸 오는 경우만 벗김 */
	private static String stripFence(String text) {
		String t = text == null ? "" : text.trim();
		if (t.startsWith("```")) {
			t = t.replaceFirst("^```[a-zA-Z]*\\s*", "").replaceFirst("\\s*```$", "");
		}
		return t;
	}

	private static String readGuide() {
		try (InputStream in = new ClassPathResource("assistant/guide.md").getInputStream()) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
		catch (IOException e) {
			throw new IllegalStateException("assistant/guide.md를 읽지 못했습니다", e);
		}
	}
}
