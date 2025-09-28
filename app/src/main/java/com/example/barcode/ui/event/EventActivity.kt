package com.example.barcode.ui.event

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.example.barcode.R
import com.example.barcode.ViewModelFactory
import com.example.barcode.databinding.ActivityEventBinding
import com.example.barcode.ui.scanner.BarcodeScannerActivity
import com.example.barcode.data.entity.ParticipantWithScanInfo
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

class EventActivity : AppCompatActivity() {

    private lateinit var binding: ActivityEventBinding
    private lateinit var viewModel: EventViewModel

    private val scannerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            val scannedData = result.data?.getStringExtra("SCAN_RESULT")
            scannedData?.let {
                handleBarcodeScanned(it)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityEventBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // ViewModel 초기화
        val factory = ViewModelFactory(this)
        viewModel = ViewModelProvider(this, factory)[EventViewModel::class.java]

        setupUI()
        observeViewModel()

        // 활성 이벤트 로드
        viewModel.loadActiveEvent()
    }

    private fun setupUI() {
        // USB 바코드 리더기 입력 처리 설정
        setupBarcodeInput()

        // 뒤로 가기 버튼
        binding.btnBack.setOnClickListener {
            finish()
        }

        // 설정 버튼 (테스트 데이터 생성)
        binding.btnSettings.setOnClickListener {
            // 테스트 데이터 생성
            viewModel.createTestData()
            Toast.makeText(this, "테스트 데이터를 생성합니다...", Toast.LENGTH_SHORT).show()
        }

        // 화면 클릭 시 카메라 스캐너 (USB 리더기 사용 시에는 비활성화 가능)
        binding.root.setOnClickListener {
            startBarcodeScanner()
        }
    }

    private fun setupBarcodeInput() {
        // 숨겨진 EditText에 포커스 설정
        binding.etHiddenBarcodeInput.requestFocus()

        // USB 바코드 리더기 입력 처리 (키보드 입력 방식)
        binding.etHiddenBarcodeInput.setOnEditorActionListener { _, actionId, event ->
            when {
                actionId == EditorInfo.IME_ACTION_DONE -> {
                    processBarcodeInput()
                    true
                }
                event?.keyCode == KeyEvent.KEYCODE_ENTER -> {
                    processBarcodeInput()
                    true
                }
                else -> false
            }
        }

        // 포커스 유지를 위한 처리
        binding.etHiddenBarcodeInput.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) {
                // 포커스가 사라지면 다시 포커스 설정
                binding.etHiddenBarcodeInput.requestFocus()
            }
        }
    }

    private fun processBarcodeInput() {
        val scannedBarcode = binding.etHiddenBarcodeInput.text.toString().trim()

        if (scannedBarcode.isNotEmpty()) {
            println("📱 [USB_SCANNER] 바코드 스캔됨: $scannedBarcode")

            // 스캔 성공 효과 표시
            showScanSuccessEffect()

            // 바코드 처리
            handleBarcodeScanned(scannedBarcode)

            // 입력 필드 초기화 및 포커스 유지
            binding.etHiddenBarcodeInput.text.clear()
            binding.etHiddenBarcodeInput.requestFocus()

            // 현재 시간 표시로 스캔 확인
            val currentTime = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
            Toast.makeText(this, "바코드 스캔: $scannedBarcode ($currentTime)", Toast.LENGTH_SHORT).show()

            // 상태를 "처리 중"으로 임시 표시
            binding.tvStatus.text = "바코드 처리 중..."
            binding.tvStatus.setTextColor(getColor(R.color.status_waiting))
        }
    }

    private fun observeViewModel() {
        viewModel.activeEvent.observe(this) { event ->
            event?.let {
                binding.tvEventTitle.text = it.eventName
                binding.tvEventDate.text = it.eventDate

                // 이벤트 커스터마이징 적용
                try {
                    binding.root.setBackgroundColor(android.graphics.Color.parseColor(it.backgroundColor))
                    binding.tvEventTitle.setTextColor(android.graphics.Color.parseColor(it.textColor))
                    binding.tvEventDate.setTextColor(android.graphics.Color.parseColor(it.textColor))
                } catch (e: Exception) {
                    // 색상 파싱 실패시 기본 색상 사용
                }
            }
        }

        viewModel.currentParticipant.observe(this) { participantInfo ->
            updateParticipantInfo(participantInfo)
        }

        viewModel.errorMessage.observe(this) { message ->
            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        }

        viewModel.scanSuccess.observe(this) { success ->
            if (success) {
                // 스캔 성공 효과 (예: 진동, 소리 등)
                showScanSuccessEffect()
            }
        }
    }

    private fun updateParticipantInfo(participantInfo: ParticipantWithScanInfo?) {
        if (participantInfo == null) {
            // 정보 초기화
            binding.apply {
                tvFullName.text = ""
                tvLicenseNo.text = ""
                tvFirstScanTime.text = ""
                tvLastScanTime.text = ""
                tvDurationTime.text = "00:00:00"
                tvCmeCredits.text = ""
                tvStatus.text = "바코드를 스캔해주세요"
                tvStatus.setTextColor(getColor(R.color.status_waiting))
            }
        } else {
            binding.apply {
                tvFullName.text = participantInfo.participant.fullName
                tvLicenseNo.text = participantInfo.participant.licenseNo

                tvFirstScanTime.text = participantInfo.firstScanTime?.let {
                    SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(it))
                } ?: ""

                tvLastScanTime.text = participantInfo.lastScanTime?.let {
                    SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(it))
                } ?: ""

                tvDurationTime.text = participantInfo.formattedDuration

                // CME Credits 표시 (기본값 또는 참가자별 설정값)
                tvCmeCredits.text = participantInfo.participant.cmeCredits?.toString() ?: "5.0"

                tvStatus.text = participantInfo.statusText

                // 상태에 따른 색상 변경
                val statusColor = when (participantInfo.statusText) {
                    "입장중" -> getColor(R.color.status_inside)
                    "퇴장완료" -> getColor(R.color.status_exited)
                    else -> getColor(R.color.status_waiting)
                }
                tvStatus.setTextColor(statusColor)
            }
        }
    }

    private fun startBarcodeScanner() {
        val intent = Intent(this, BarcodeScannerActivity::class.java)
        scannerLauncher.launch(intent)
    }

    private fun handleBarcodeScanned(barcodeData: String) {
        lifecycleScope.launch {
            viewModel.processBarcodeScanned(barcodeData)
        }
    }

    private fun showScanSuccessEffect() {
        // 스캔 성공시 시각적 피드백
        binding.scanIndicator.apply {
            alpha = 1f
            animate()
                .alpha(0f)
                .setDuration(1000)
                .start()
        }
    }

    override fun onResume() {
        super.onResume()
        // 화면이 다시 표시될 때 참가자 정보 초기화
        viewModel.clearCurrentParticipant()

        // USB 바코드 리더기 포커스 설정
        binding.etHiddenBarcodeInput.requestFocus()
    }
}