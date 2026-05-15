package com.example.nursync.procedures

import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.nursync.R
import com.google.android.material.button.MaterialButton
import com.google.gson.GsonBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class ApiCreateResponse(
    val ok: Boolean,
    val message: String? = null,
    val id: Int? = null,
    val slug: String? = null,
    val error: String? = null
)

class CreateProcedureFragment : Fragment() {

    private companion object {
        private const val TAG = "CreateProcedure"
        private const val BASE_URL = "https://nursync.online/"
    }

    interface ApiService {
        @Multipart
        @POST("api/v1/procedures/create_procedure.php")
        suspend fun createProcedure(
            @Part("title") title: RequestBody,
            @Part("description") description: RequestBody,
            @Part("clinical_wards") clinicalWards: RequestBody,
            @Part("ward") wardDup1: RequestBody,
            @Part("spWard") wardDup2: RequestBody,
            @Part("ppe") ppe: RequestBody,
            @Part("status") status: RequestBody,
            @Part("tags") tags: RequestBody,
            @Part("video_url") videoUrl: RequestBody,
            @Part("steps") steps: RequestBody,
            @Part video: MultipartBody.Part?
        ): Response<ApiCreateResponse>
    }

    private val api: ApiService by lazy {
        val logging = HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BODY }
        val client = OkHttpClient.Builder()
            .addInterceptor(logging)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
        val gson = GsonBuilder().setLenient().create()
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
            .create(ApiService::class.java)
    }

    private lateinit var etTitle: EditText
    private lateinit var spWard: AutoCompleteTextView
    private lateinit var etDescription: EditText
    private lateinit var etPpe: EditText
    private lateinit var etTags: EditText
    private lateinit var etVideoUrl: EditText
    private lateinit var btnPickVideo: MaterialButton
    private lateinit var tvVideoName: TextView
    private lateinit var btnSubmit: MaterialButton
    private lateinit var progress: ProgressBar

    private var pickedVideoPart: MultipartBody.Part? = null
    private var selectedWard: String? = null

    // === EXACT ENUM LIST FROM DATABASE ===
    private val enumWards = listOf(
        "Community Health (CHN)",
        "OB Ward",
        "Delivery Room (DR)",
        "Nursery",
        "Pediatrics (PEDIA)",
        "Medical-Surgical (MS)",
        "ICU",
        "Oncology",
        "Isolation Unit",
        "Endocrine Unit",
        "Neurology Unit",
        "Psychiatric (PSYCH)",
        "Emergency Room (ER)",
        "Operating Room (OR)",
        "Trauma Unit",
        "Disaster Response / Community Field"
    )

    private val pickVideoLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? -> uri?.let { prepareVideoPart(it) } }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_create_procedure, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        etTitle       = view.findViewById(R.id.etTitle)
        spWard        = view.findViewById(R.id.spWard)
        etDescription = view.findViewById(R.id.etDescription)
        etPpe         = view.findViewById(R.id.etPpe)
        etTags        = view.findViewById(R.id.etTags)
        etVideoUrl    = view.findViewById(R.id.etVideoUrl)
        btnPickVideo  = view.findViewById(R.id.btnPickVideo)
        tvVideoName   = view.findViewById(R.id.tvVideoName)
        btnSubmit     = view.findViewById(R.id.btnSubmit)
        progress      = view.findViewById(R.id.progress)

        // Use exact ENUM list
        spWard.setAdapter(ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, enumWards))
        if (spWard.text.isNullOrBlank()) {
            spWard.setText(enumWards[0], false)
            selectedWard = enumWards[0]
        }
        spWard.setOnItemClickListener { _, _, pos, _ ->
            selectedWard = enumWards.getOrNull(pos)
            spWard.error = null
            Log.d(TAG, "WARD PICKED: '${selectedWard ?: ""}'")
        }
        spWard.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) {
                val text = spWard.text?.toString()?.trim().orEmpty()
                if (text.isNotEmpty()) selectedWard = text
            }
        }

        btnPickVideo.setOnClickListener { pickVideoLauncher.launch("video/*") }
        btnSubmit.setOnClickListener { submitForm() }
    }

    private fun prepareVideoPart(uri: Uri) {
        try {
            val cacheFile = File.createTempFile("vid_", ".mp4", requireContext().cacheDir)
            requireContext().contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(cacheFile).use { output -> input.copyTo(output) }
            }
            pickedVideoPart = MultipartBody.Part.createFormData(
                "video",
                cacheFile.name,
                cacheFile.asRequestBody("video/mp4".toMediaTypeOrNull())
            )
            tvVideoName.text = "Selected: ${cacheFile.name}"
        } catch (e: Exception) {
            pickedVideoPart = null
            tvVideoName.text = "No file chosen"
            Toast.makeText(requireContext(), "Failed to read video: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun str(s: String): RequestBody =
        s.toRequestBody("text/plain".toMediaType())

    private fun submitForm() {
        val title    = etTitle.text?.toString()?.trim().orEmpty()
        val wardText = (selectedWard ?: spWard.text?.toString())?.trim().orEmpty()
        val desc     = etDescription.text?.toString()?.trim().orEmpty()
        val ppeCsv   = etPpe.text?.toString()?.trim().orEmpty()
        val tagsCsv  = etTags.text?.toString()?.trim().orEmpty()
        val videoUrl = etVideoUrl.text?.toString()?.trim().orEmpty()
        val status   = "Published"

        if (title.isEmpty()) {
            Toast.makeText(requireContext(), "Title is required", Toast.LENGTH_SHORT).show()
            return
        }
        // Ensure ward is one of the ENUM values
        if (!enumWards.contains(wardText)) {
            spWard.error = "Choose a value from the list"
            spWard.requestFocus()
            Toast.makeText(requireContext(), "Invalid ward/area selection", Toast.LENGTH_SHORT).show()
            return
        }

        val stepsJson = "[]"

        progress.visibility = View.VISIBLE
        btnSubmit.isEnabled = false

        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            Log.d(TAG, "WARD SENDING: '$wardText'")

            val resp = api.createProcedure(
                title          = str(title),
                description    = str(desc),
                clinicalWards  = str(wardText),
                wardDup1       = str(wardText),
                wardDup2       = str(wardText),
                ppe            = str(ppeCsv),
                status         = str(status),
                tags           = str(tagsCsv),
                videoUrl       = str(videoUrl),
                steps          = str(stepsJson),
                video          = pickedVideoPart
            )

            withContext(Dispatchers.Main) {
                progress.visibility = View.GONE
                btnSubmit.isEnabled = true

                if (resp.isSuccessful && (resp.body()?.ok == true)) {
                    Toast.makeText(requireContext(), "Saved! ID=${resp.body()?.id}", Toast.LENGTH_LONG).show()
                    parentFragmentManager.popBackStack()
                } else {
                    val body = try { resp.errorBody()?.string() } catch (_: Exception) { null }
                    Toast.makeText(requireContext(), "Failed: HTTP ${resp.code()} ${body ?: ""}", Toast.LENGTH_LONG).show()
                    Log.e(TAG, "HTTP ${resp.code()} ${resp.message()} | ${body ?: "no body"}")
                }
            }
        }
    }
}
