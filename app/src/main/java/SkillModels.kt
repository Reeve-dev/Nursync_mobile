package com.example.nursync

/* ============================================================
 *   SHARED DATA MODELS FOR SKILL MASTERY
 * ============================================================ */

// For list response
data class SkillChecklistResponse(
    val ok: Boolean,
    val list: List<SkillChecklist>? = null
)

// For detail view (when id is provided)
data class SkillChecklistDetailResponse(
    val ok: Boolean,
    val checklist: SkillChecklist? = null,
    val steps: List<SkillStep>? = null
)

// Updated to match PHP database structure
data class SkillChecklist(
    val id: Int,
    val faculty_id: Int?,
    val title: String,
    val slug: String?,
    val category: String?,
    val skill_area: String?,
    val summary: String?,
    val pre_procedure: String? = null,
    val post_procedure: String? = null,
    val safety_notes: String?,
    val status: String?,
    val created_at: String? = null,
    val updated_at: String?
)

// Shared step model for both list and edit fragments
data class SkillStep(
    val id: Int,
    val checklist_id: Int,
    val step_no: Int,
    val action: String?,
    val rationale: String?,
    val safety_point: String?,
    val created_at: String?,
    val updated_at: String?
)

// For edit fragment - mutable version with extra fields
data class MutableSkillStep(
    var id: Int = 0,
    var stepNo: Int = 1,
    var action: String = "",
    var rationale: String = "",
    var safetyPoint: String = "",
    var isMarkedForDeletion: Boolean = false
) {
    // Convert to immutable version if needed
    fun toSkillStep(checklistId: Int): SkillStep {
        return SkillStep(
            id = id,
            checklist_id = checklistId,
            step_no = stepNo,
            action = action,
            rationale = rationale,
            safety_point = safetyPoint,
            created_at = null,
            updated_at = null
        )
    }
}