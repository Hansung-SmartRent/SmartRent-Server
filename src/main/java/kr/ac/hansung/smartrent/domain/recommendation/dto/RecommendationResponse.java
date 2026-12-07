package kr.ac.hansung.smartrent.domain.recommendation.dto;

import java.util.List;

/**
 * openapi.yaml Recommendation. 추천 기자재(items)와 도우미가 쓴 답(message, B1-31).
 * message는 AI가 꺼져 있거나 답에 없으면 null입니다.
 */
public record RecommendationResponse(List<Item> items, boolean modelIdVerified, String message) {

	public record Item(Long modelId, String name, String reason) {
	}
}
