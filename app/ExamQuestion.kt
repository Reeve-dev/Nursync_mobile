package com.example.nursync

data class ExamQuestion(
    val id: Int,
    val category: String,
    @SerializedName("competency_area") val competencyArea: String? = null,
    @SerializedName("sub_area") val subArea: String? = null,
    val question: String,
    @SerializedName("choice_a") val choiceA: String? = null,
    @SerializedName("choice_b") val choiceB: String? = null,
    @SerializedName("choice_c") val choiceC: String? = null,
    @SerializedName("choice_d") val choiceD: String? = null,
    @SerializedName("correct_answer") val correctAnswer: String? = null,
    val explanation: String? = null,
    @SerializedName("created_at") val createdAt: String
)