package kr.ac.hansung.smartrent.domain.equipment.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import kr.ac.hansung.smartrent.domain.equipment.dto.ModelSummaryResponse;
import kr.ac.hansung.smartrent.domain.equipment.dto.RecognitionResponse;
import kr.ac.hansung.smartrent.domain.equipment.entity.EquipmentModel;
import kr.ac.hansung.smartrent.domain.equipment.repository.EquipmentModelRepository;
import kr.ac.hansung.smartrent.domain.recommendation.client.AiClient;
import kr.ac.hansung.smartrent.domain.recommendation.config.AiProperties;
import kr.ac.hansung.smartrent.global.exception.BusinessException;
import kr.ac.hansung.smartrent.global.exception.ErrorCode;
import kr.ac.hansung.smartrent.global.storage.ImageFile;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 사진으로 비슷한 기자재 찾기(B1-26, 외부 연결 3절). 사진과 운영 중인 모델 목록만 보내고 계정 정보는 넣지 않습니다.
 * 사진은 저장하지 않습니다.
 */
@Service
@RequiredArgsConstructor
public class PhotoRecognitionService {

	static final int LIMIT = 5;

	private final AiClient aiClient;
	private final AiProperties properties;
	private final EquipmentModelRepository modelRepository;
	private final ModelQueryService modelQueryService;
	private final JsonMapper jsonMapper;

	/** AI 응답을 기다리는 동안 DB 연결을 잡지 않도록 트랜잭션으로 묶지 않음 */
	public RecognitionResponse recognize(MultipartFile file) {
		ImageFile image = ImageFile.from(file);
		if (!properties.enabled()) {
			throw new BusinessException(ErrorCode.AI_UNAVAILABLE);
		}
		List<EquipmentModel> models = modelRepository.findAllByArchivedFalseOrderByIdAsc();
		List<Long> ids = parse(aiClient.generate(prompt(models), image.content(), image.contentType()));
		List<ModelSummaryResponse> items = modelQueryService.activeSummariesInOrder(ids, LIMIT);
		if (items.isEmpty()) {
			throw new BusinessException(ErrorCode.NOT_FOUND);
		}
		return new RecognitionResponse(items);
	}

	/** 제공자에게 보내는 지시문. 운영 중인 모델 목록(id, 이름, 종류, 활용 방안)만 들어감 */
	String prompt(List<EquipmentModel> models) {
		List<Map<String, Object>> list = new ArrayList<>();
		for (EquipmentModel m : models) {
			Map<String, Object> row = new LinkedHashMap<>();
			row.put("modelId", m.getId());
			row.put("name", m.getName());
			row.put("category", m.getCategory());
			row.put("purpose", m.getPurpose());
			list.add(row);
		}
		return """
			너는 대학교 기자재실의 기자재 찾기 도우미야. 함께 보낸 사진 속 물건을 보고, 아래 "기자재 목록"에서 사진 속 물건과 가장 비슷한 모델을 비슷한 순서로 최대 %d개 골라.
			같은 모델이 아니어도 같은 종류나 비슷한 용도의 기기면 골라도 돼. 목록에 없는 기자재는 말하지 마.
			사진 속 물건이 목록의 어떤 모델과도 비슷하지 않으면 고르지 마.
			반드시 다음 JSON 하나로만 답해: {"modelIds":[숫자, ...]}
			고를 것이 없으면 {"modelIds":[]}로 답해.

			기자재 목록:
			%s
			""".formatted(LIMIT, jsonMapper.writeValueAsString(list));
	}

	/** AI 답(JSON)에서 modelIds를 순서대로 읽음. JSON이 아니거나 modelIds가 배열이 아니면 AI_UNAVAILABLE */
	List<Long> parse(String text) {
		JsonNode ids;
		try {
			ids = jsonMapper.readTree(stripFence(text)).path("modelIds");
		}
		catch (JacksonException e) {
			throw new BusinessException(ErrorCode.AI_UNAVAILABLE);
		}
		if (!ids.isArray()) {
			throw new BusinessException(ErrorCode.AI_UNAVAILABLE);
		}
		List<Long> result = new ArrayList<>();
		for (JsonNode id : ids) {
			if (id.canConvertToLong()) {
				result.add(id.asLong());
			}
		}
		return result;
	}

	/** 답을 ```json ... ``` 으로 감싸 오는 경우만 벗김 */
	private static String stripFence(String text) {
		String t = text == null ? "" : text.trim();
		if (t.startsWith("```")) {
			t = t.replaceFirst("^```[a-zA-Z]*\\s*", "").replaceFirst("\\s*```$", "");
		}
		return t;
	}
}
