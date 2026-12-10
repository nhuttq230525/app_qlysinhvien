package com.example.qlsvien_project

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import com.example.qlsvien_project.databinding.LayoutAddStudentBinding
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Calendar
import java.util.Locale

private val ALLOWED_BUILDINGS = setOf("A", "B", "C")

private fun String.normalizeRoomKey(): String {
    return this.trim().uppercase().replace("-", "").replace(" ", "")
}

private fun extractBuildingPrefix(roomCode: String, fallbackBuilding: String): String {
    val clean = roomCode.trim().uppercase()
    if (clean.isNotEmpty() && clean[0].isLetter()) {
        return clean[0].toString()
    }
    return fallbackBuilding.trim().uppercase()
}

private fun Any?.toIntSafe(): Int {
    return when (this) {
        is Int -> this
        is Long -> this.toInt()
        is Double -> this.toInt()
        is Float -> this.toInt()
        is Number -> this.toInt()
        is String -> this.trim().toIntOrNull() ?: 0
        else -> 0
    }
}

private fun DormRoom.allRoomKeys(): List<String> {
    val keys = mutableListOf<String>()
    runCatching {
        if (id.isNotBlank()) keys.add(id.normalizeRoomKey())
    }
    for (field in this::class.java.declaredFields) {
        runCatching {
            field.isAccessible = true
            val v = field.get(this)
            if (v is String && v.isNotBlank()) {
                keys.add(v.normalizeRoomKey())
            }
        }
    }
    return keys.filter { it.isNotEmpty() }.distinct()
}

private fun DormRoom.matchesNormalizedCode(normalizedTarget: String): Boolean {
    if (normalizedTarget.isBlank()) return false
    return allRoomKeys().contains(normalizedTarget)
}

private fun DormRoom.displayRoomCode(fallback: String): String {
    for (prop in listOf("roomCode", "code", "name", "title", "roomId")) {
        runCatching {
            val field = this::class.java.getDeclaredField(prop)
            field.isAccessible = true
            val v = field.get(this)?.toString()?.trim().orEmpty()
            if (v.isNotEmpty()) return v
        }
    }
    return id.ifBlank { fallback }
}

private fun DormRoom.extractOccupied(activeStudentsInRoom: Int): Int {
    var maxVal = activeStudentsInRoom
    for (field in this::class.java.declaredFields) {
        runCatching {
            val nameLower = field.name.lowercase()
            if (
                nameLower.contains("occup") ||
                nameLower.contains("count") ||
                nameLower.contains("current") ||
                nameLower.contains("bed")
            ) {
                field.isAccessible = true
                val v = field.get(this).toIntSafe()
                if (v > maxVal) maxVal = v
            }
        }
    }
    return maxVal
}

private fun DormRoom.extractCapacity(): Int {
    val direct = runCatching { this.capacity }.getOrDefault(0)
    if (direct > 0) return direct
    for (field in this::class.java.declaredFields) {
        runCatching {
            val nameLower = field.name.lowercase()
            if (nameLower.contains("cap") || nameLower.contains("max") || nameLower.contains("total")) {
                field.isAccessible = true
                val v = field.get(this).toIntSafe()
                if (v > 0) return v
            }
        }
    }
    return 0
}

private fun DormRoom.extractStatusText(): String {
    val parts = mutableListOf<String>()
    val maintFlag = runCatching { this.isMaintenance }.getOrDefault(false)
    if (maintFlag) parts.add("bảo trì")

    for (field in this::class.java.declaredFields) {
        runCatching {
            val nameLower = field.name.lowercase()
            if (
                nameLower.contains("status") ||
                nameLower.contains("state") ||
                nameLower.contains("note") ||
                nameLower.contains("reason") ||
                nameLower.contains("maint")
            ) {
                field.isAccessible = true
                val v = field.get(this)?.toString()?.trim().orEmpty()
                if (v.isNotEmpty()) parts.add(v)
            }
        }
    }
    return parts.joinToString(" ")
}

private fun validateRoomBeforeAddStudent(
    room: DormRoom?,
    roomCode: String,
    activeStudentsInRoom: Int
): String? {
    if (roomCode.isBlank()) return null

    if (room == null) {
        return "Phòng $roomCode chưa có trên hệ thống, vui lòng tạo phòng trước"
    }

    val codeDisplay = room.displayRoomCode(roomCode)
    val statusLower = room.extractStatusText().lowercase()

    if (statusLower.contains("bảo trì") || statusLower.contains("sửa")) {
        return "Phòng $codeDisplay đang bảo trì, không thể thêm sinh viên"
    }

    val occupied = room.extractOccupied(activeStudentsInRoom)
    val capacity = room.extractCapacity()
    if (statusLower.contains("đầy") || statusLower.contains("full") || (capacity > 0 && occupied >= capacity)) {
        return "Phòng $codeDisplay đã đầy ($occupied/$capacity), vui lòng chọn phòng khác"
    }

    return null
}

private fun DocumentSnapshot.matchesNormalizedCode(normalizedTarget: String): Boolean {
    if (normalizedTarget.isBlank()) return false
    if (id.normalizeRoomKey() == normalizedTarget) return true
    return data?.values.orEmpty().any { v ->
        v is String && v.normalizeRoomKey() == normalizedTarget
    }
}

private fun DocumentSnapshot.extractIntByKeys(keys: List<String>): Int {
    for (key in keys) {
        val raw = get(key)
        if (raw != null) {
            val parsed = raw.toIntSafe()
            if (parsed > 0 || raw is Number) return parsed
        }
    }
    for ((k, v) in data.orEmpty()) {
        val kl = k.lowercase()
        if (keys.any { kl.contains(it.lowercase()) }) {
            val parsed = v.toIntSafe()
            if (parsed > 0 || v is Number) return parsed
        }
    }
    return 0
}

private fun DocumentSnapshot.extractStatusString(): String {
    val parts = mutableListOf<String>()
    if (getBoolean("isMaintenance") == true) {
        parts.add("bảo trì")
    }
    for ((k, v) in data.orEmpty()) {
        val kl = k.lowercase()
        if (
            kl.contains("status") ||
            kl.contains("state") ||
            kl.contains("note") ||
            kl.contains("maint")
        ) {
            val s = v?.toString()?.trim().orEmpty()
            if (s.isNotEmpty()) parts.add(s)
        }
    }
    return parts.joinToString(" ")
}

fun bindAddStudentScreen(activity: MainActivity) {
    val binding = LayoutAddStudentBinding.inflate(
        LayoutInflater.from(activity),
        activity.binding.fragmentContainer,
        true
    )

    var cachedRooms: List<DormRoom> = emptyList()
    var cachedStudents: List<Student> = emptyList()
    var selectedGender = "Nữ"
    var selectedRelation = "Bố"
    var selectedBuilding = "A"
    var selectedFloor = 1
    var selectedBed = "Giường 01"

    fun styleSectionTab(activeTab: TextView, vararg otherTabs: TextView) {
        activeTab.setBackgroundResource(R.drawable.bg_stat_icon_blue)
        activeTab.setTextColor(Color.parseColor("#1D63ED"))
        activeTab.paint.isFakeBoldText = true
        activeTab.invalidate()

        otherTabs.forEach { tab ->
            tab.setBackgroundResource(R.drawable.bg_search_box)
            tab.setTextColor(Color.parseColor("#475569"))
            tab.paint.isFakeBoldText = false
            tab.invalidate()
        }
    }

    fun scrollToTarget(target: View) {
        binding.scrollAddStudent.post {
            binding.scrollAddStudent.smoothScrollTo(0, target.top - 16)
        }
    }

    fun showDatePicker(targetView: TextView) {
        val cal = Calendar.getInstance()
        DatePickerDialog(
            activity,
            { _, year, month, dayOfMonth ->
                val formatted = String.format(
                    Locale.getDefault(),
                    "%02d/%02d/%04d",
                    dayOfMonth,
                    month + 1,
                    year
                )
                targetView.text = formatted
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    fun showRoomValidationError(message: String) {
        binding.btnSaveStudent.isEnabled = true
        binding.etRoomCode.error = message
        binding.etRoomCode.requestFocus()
        activity.showToast(message)
        scrollToTarget(binding.cardRoomAssignment)
    }

    fun submitStudentToRepository(
        studentCode: String,
        fullName: String,
        phone: String,
        roomCode: String,
        buildingCode: String
    ) {
        binding.btnSaveStudent.isEnabled = false

        val student = Student(
            studentCode = studentCode,
            fullName = fullName,
            roomCode = roomCode,
            phone = phone,
            status = "Đang lưu trú",
            birthDate = binding.tvBirthDate.text.toString().trim(),
            gender = selectedGender,
            majorClass = binding.etMajorClass.text.toString().trim(),
            email = binding.etEmail.text.toString().trim(),
            address = binding.etAddress.text.toString().trim(),
            emergencyName = binding.etEmergencyName.text.toString().trim(),
            emergencyRelation = selectedRelation,
            emergencyPhone = binding.etEmergencyPhone.text.toString().trim(),
            building = buildingCode,
            floor = selectedFloor,
            bedCode = selectedBed,
            checkInDate = binding.tvCheckInDate.text.toString().trim(),
            expiryDate = binding.tvExpiryDate.text.toString().trim(),
            deposit = binding.etDeposit.text.toString().trim(),
            note = binding.etNote.text.toString().trim()
        )

        activity.repository.addStudent(
            student = student,
            onSuccess = {
                binding.btnSaveStudent.isEnabled = true
                activity.showToast("Đã thêm sinh viên $fullName")
                activity.navigateTo(DormitoryScreen.STUDENTS)
            },
            onError = { e ->
                binding.btnSaveStudent.isEnabled = true
                activity.showToast("Lỗi lưu sinh viên: ${e.message}")
            }
        )
    }

    // Tab chuyển nhanh tới từng nhóm thẻ
    binding.tabSectionProfile.setOnClickListener {
        styleSectionTab(binding.tabSectionProfile, binding.tabSectionRoom, binding.tabSectionContract)
        scrollToTarget(binding.cardPersonalInfo)
    }
    binding.tabSectionRoom.setOnClickListener {
        styleSectionTab(binding.tabSectionRoom, binding.tabSectionProfile, binding.tabSectionContract)
        scrollToTarget(binding.cardRoomAssignment)
    }
    binding.tabSectionContract.setOnClickListener {
        styleSectionTab(binding.tabSectionContract, binding.tabSectionProfile, binding.tabSectionRoom)
        scrollToTarget(binding.cardStayContract)
    }

    // Picker ngày tháng
    binding.tvBirthDate.setOnClickListener { showDatePicker(binding.tvBirthDate) }
    binding.tvCheckInDate.setOnClickListener { showDatePicker(binding.tvCheckInDate) }
    binding.tvExpiryDate.setOnClickListener { showDatePicker(binding.tvExpiryDate) }

    // Picker giới tính
    binding.tvGender.setOnClickListener {
        val genders = arrayOf("Nữ", "Nam", "Khác")
        AlertDialog.Builder(activity)
            .setTitle("Chọn giới tính")
            .setItems(genders) { _, which ->
                selectedGender = genders[which]
                binding.tvGender.text = "$selectedGender  ⌄"
            }
            .show()
    }

    // Picker mối quan hệ khẩn cấp
    binding.tvEmergencyRelation.setOnClickListener {
        val relations = arrayOf("Bố", "Mẹ", "Người giám hộ", "Anh/Chị", "Khác")
        AlertDialog.Builder(activity)
            .setTitle("Chọn mối quan hệ")
            .setItems(relations) { _, which ->
                selectedRelation = relations[which]
                binding.tvEmergencyRelation.text = "$selectedRelation  ⌄"
            }
            .show()
    }

    // Picker tòa nhà / tầng / giường (chỉ A, B, C)
    binding.tvBuildingPicker.setOnClickListener {
        val buildings = arrayOf("A", "B", "C")
        val labels = arrayOf("Tòa A", "Tòa B", "Tòa C")
        AlertDialog.Builder(activity)
            .setTitle("Chọn tòa nhà")
            .setItems(labels) { _, which ->
                selectedBuilding = buildings[which]
                binding.tvBuildingPicker.text = "${labels[which]}  ⌄"
                val currentRoom = binding.etRoomCode.text.toString().trim()
                if (currentRoom.isBlank() || currentRoom.length == 4) {
                    binding.etRoomCode.setText("$selectedBuilding-${selectedFloor}01")
                }
            }
            .show()
    }

    binding.tvFloorPicker.setOnClickListener {
        val floors = arrayOf(1, 2, 3, 4, 5)
        val labels = floors.map { "Tầng $it" }.toTypedArray()
        AlertDialog.Builder(activity)
            .setTitle("Chọn tầng")
            .setItems(labels) { _, which ->
                selectedFloor = floors[which]
                binding.tvFloorPicker.text = "${labels[which]}  ⌄"
            }
            .show()
    }

    binding.tvBedPicker.setOnClickListener {
        val beds = arrayOf("Giường 01", "Giường 02", "Giường 03", "Giường 04", "Giường 05", "Giường 06")
        AlertDialog.Builder(activity)
            .setTitle("Chọn giường")
            .setItems(beds) { _, which ->
                selectedBed = beds[which]
                binding.tvBedPicker.text = "$selectedBed  ⌄"
                binding.tvBedAvailabilityHint.text = "✓ $selectedBed đang trống · Sẵn sàng xếp phòng"
            }
            .show()
    }

    val roomListener = activity.repository.listenRooms(
        onResult = { rooms ->
            cachedRooms = rooms
        },
        onError = {}
    )

    val studentListener = activity.repository.listenStudents(
        onResult = { students ->
            cachedStudents = students
        },
        onError = {}
    )

    binding.root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) = Unit
        override fun onViewDetachedFromWindow(v: View) {
            roomListener.remove()
            studentListener.remove()
        }
    })

    val goBack = {
        activity.navigateTo(DormitoryScreen.STUDENTS)
    }
    binding.btnBackAddStudent.setOnClickListener { goBack() }
    binding.btnCancelAddStudent.setOnClickListener { goBack() }

    binding.btnSaveStudent.setOnClickListener {
        val studentCode = binding.etStudentCode.text.toString().trim()
        val fullName = binding.etFullName.text.toString().trim()
        val phone = binding.etPhone.text.toString().trim()
        val roomCode = binding.etRoomCode.text.toString().trim().uppercase()

        if (studentCode.isEmpty() || fullName.isEmpty() || phone.isEmpty()) {
            activity.showToast("Vui lòng nhập đầy đủ MSSV, Họ tên và SĐT")
            scrollToTarget(binding.cardPersonalInfo)
            return@setOnClickListener
        }

        val buildingCode = extractBuildingPrefix(roomCode, selectedBuilding)
        if (buildingCode !in ALLOWED_BUILDINGS) {
            showRoomValidationError("Chỉ hỗ trợ tòa A, B, C (không hỗ trợ tòa $buildingCode)")
            return@setOnClickListener
        }

        if (roomCode.isBlank()) {
            submitStudentToRepository(studentCode, fullName, phone, roomCode, buildingCode)
            return@setOnClickListener
        }

        binding.btnSaveStudent.isEnabled = false
        val normalizedTarget = roomCode.normalizeRoomKey()

        val activeStudentsInRoom = cachedStudents.count { st ->
            st.roomCode.normalizeRoomKey() == normalizedTarget &&
                    !st.status.contains("kết thúc", ignoreCase = true) &&
                    !st.status.contains("trả phòng", ignoreCase = true) &&
                    !st.status.contains("rời", ignoreCase = true)
        }

        val cachedMatch = cachedRooms.firstOrNull { it.matchesNormalizedCode(normalizedTarget) }
        if (cachedMatch != null) {
            val roomError = validateRoomBeforeAddStudent(cachedMatch, roomCode, activeStudentsInRoom)
            if (roomError != null) {
                showRoomValidationError(roomError)
                return@setOnClickListener
            }
            submitStudentToRepository(studentCode, fullName, phone, roomCode, buildingCode)
            return@setOnClickListener
        }

        FirebaseFirestore.getInstance()
            .collection("rooms")
            .get()
            .addOnSuccessListener { snapshot ->
                val matchedDoc = snapshot.documents.firstOrNull {
                    it.matchesNormalizedCode(normalizedTarget)
                }

                if (matchedDoc == null) {
                    showRoomValidationError("Phòng $roomCode chưa có trên hệ thống, vui lòng tạo phòng trước")
                    return@addOnSuccessListener
                }

                val statusLower = matchedDoc.extractStatusString().lowercase()
                val occupiedVal = maxOf(
                    matchedDoc.extractIntByKeys(listOf("occupied", "count", "current", "bed")),
                    activeStudentsInRoom
                )
                val capacityVal = matchedDoc.extractIntByKeys(listOf("capacity", "max", "total"))

                if (statusLower.contains("bảo trì") || statusLower.contains("sửa")) {
                    showRoomValidationError("Phòng $roomCode đang bảo trì, không thể thêm sinh viên")
                    return@addOnSuccessListener
                }

                if (
                    statusLower.contains("đầy") ||
                    statusLower.contains("full") ||
                    (capacityVal > 0 && occupiedVal >= capacityVal)
                ) {
                    showRoomValidationError(
                        "Phòng $roomCode đã đầy ($occupiedVal/$capacityVal), vui lòng chọn phòng khác"
                    )
                    return@addOnSuccessListener
                }

                submitStudentToRepository(studentCode, fullName, phone, roomCode, buildingCode)
            }
            .addOnFailureListener { e ->
                binding.btnSaveStudent.isEnabled = true
                activity.showToast("Không kiểm tra được trạng thái phòng: ${e.message}")
            }
    }
}