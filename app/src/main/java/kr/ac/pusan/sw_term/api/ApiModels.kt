package kr.ac.pusan.sw_term.api

import com.squareup.moshi.Json

data class MistralChatRequest(
    val model: String,
    val messages: List<MistralMessage>,
    val temperature: Double = 0.2,
    @Json(name = "max_tokens") val maxTokens: Int = 512,
    @Json(name = "response_format") val responseFormat: MistralResponseFormat = MistralResponseFormat()
)

data class MistralResponseFormat(
    val type: String = "json_object"
)

data class MistralMessage(
    val role: String,
    val content: String
)

data class MistralChatResponse(
    val choices: List<MistralChoice> = emptyList()
)

data class MistralChoice(
    val message: MistralMessage? = null
)

data class MistralFeedbackPayload(
    val summary: String = "",
    @Json(name = "detailed_feedback") val detailedFeedback: String = "",
    @Json(name = "accepted_seconds") val acceptedSeconds: Long = 0L
)

data class KakaoLocalKeywordResponse(
    val documents: List<KakaoPlaceDocument> = emptyList(),
    val meta: KakaoLocalMeta = KakaoLocalMeta()
)

data class KakaoLocalMeta(
    @Json(name = "total_count") val totalCount: Int = 0,
    @Json(name = "pageable_count") val pageableCount: Int = 0,
    @Json(name = "is_end") val isEnd: Boolean = true
)

data class KakaoPlaceDocument(
    val id: String = "",
    @Json(name = "place_name") val placeName: String = "",
    @Json(name = "category_name") val categoryName: String = "",
    @Json(name = "category_group_code") val categoryGroupCode: String = "",
    @Json(name = "category_group_name") val categoryGroupName: String = "",
    val phone: String = "",
    @Json(name = "address_name") val addressName: String = "",
    @Json(name = "road_address_name") val roadAddressName: String = "",
    val x: String = "",
    val y: String = "",
    @Json(name = "place_url") val placeUrl: String = "",
    val distance: String = ""
)
