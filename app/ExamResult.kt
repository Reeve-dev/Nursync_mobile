package com.example.nursync


data class ExamResult(
    @SerializedName("user_id") val userId: Int,
    val category: String?,
    val score: Int?,
    @SerializedName("total_questions") val totalQuestions: Int?,
    val details: String?
)

data class ResultResponse(
    val status: String,
    val message: String
)