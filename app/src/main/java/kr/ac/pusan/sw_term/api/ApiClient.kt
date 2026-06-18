package kr.ac.pusan.sw_term.api

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory

object ApiClient {
    private val moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    private val okHttp = OkHttpClient.Builder()
        .addInterceptor(HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        })
        .build()

    val mistral: MistralService by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.mistral.ai/")
            .client(okHttp)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(MistralService::class.java)
    }

    val kakaoLocal: KakaoLocalService by lazy {
        Retrofit.Builder()
            .baseUrl("https://dapi.kakao.com/")
            .client(okHttp)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(KakaoLocalService::class.java)
    }

    fun parseMistralFeedback(content: String): MistralFeedbackPayload? =
        runCatching { moshi.adapter(MistralFeedbackPayload::class.java).fromJson(content) }.getOrNull()
}
