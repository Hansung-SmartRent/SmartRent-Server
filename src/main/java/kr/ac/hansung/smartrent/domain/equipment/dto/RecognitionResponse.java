package kr.ac.hansung.smartrent.domain.equipment.dto;

import java.util.List;

/** openapi.yaml RecognitionResult. 사진과 비슷한 순서의 모델 요약(최대 5개) */
public record RecognitionResponse(List<ModelSummaryResponse> items) {
}
