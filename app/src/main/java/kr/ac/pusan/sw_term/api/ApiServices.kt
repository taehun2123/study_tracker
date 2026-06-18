package kr.ac.pusan.sw_term.api

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Query

interface MistralService {
    @POST("v1/chat/completions")
    suspend fun createFeedback(
        @Header("Authorization") authorization: String,
        @Body request: MistralChatRequest
    ): MistralChatResponse
}

interface KakaoLocalService {
    @GET("v2/local/search/keyword.json")
    suspend fun searchKeyword(
        @Header("Authorization") authorization: String,
        @Query("query") query: String,
        @Query("x") x: String? = null,
        @Query("y") y: String? = null,
        @Query("radius") radius: Int? = null,
        @Query("page") page: Int = 1,
        @Query("size") size: Int = 10,
        @Query("sort") sort: String = "distance"
    ): KakaoLocalKeywordResponse
}
