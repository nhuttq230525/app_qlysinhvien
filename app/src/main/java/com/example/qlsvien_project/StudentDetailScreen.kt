package com.example.qlsvien_project

import android.app.AlertDialog
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import com.example.qlsvien_project.databinding.LayoutStudentDetailBinding
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

private var pendingDetailStudent: Student? = null

fun setSelectedStudentForDetail(student: Student?) {
    pendingDetailStudent = student
}

private fun detailInitials(fullName: String): String {
    val parts = fullName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (parts.isEmpty()) return "MA"
    if (parts.size == 1) return parts[0].take(2).uppercase()
    return (parts.first().take(1) + parts.last().take(1)).uppercase()
}

private fun formatDetailVnd(amount: Long): String {
    val safe = if (amount < 0L) 0L else amount
    val digits = safe.toString().reversed().chunked(3).joinToString(".").reversed()
    return "$digits đ"
}

private fun defaultDetailStudent(): Student = Student(
    id = "22110345",
    studentCode = "22110345",
    fullName = "Nguyễn Minh Anh",
    gender = "Nữ",
    majorClass = "Công nghệ thông tin / K22",
    phone = "0905 123 456",
    email = "anh.nm22110345@sv.edu.vn",
    building = "A",
    floor = 1,
    roomCode = "A-101",
    bedCode = "Giường 01",
    checkInDate = "01/09/2026",
    status = "Đang lưu trú"
)

fun bindStudentDetailScreen(activity: MainActivity) {
    val binding = LayoutStudentDetailBinding.inflate(
        LayoutInflater.from(activity),
        activity.binding.fragmentContainer,
        true
    )

    val initialStudent: Student = pendingDetailStudent ?: defaultDetailStudent()
    val customDob = "12/08/2004"
    val customAddress = "42 Lê Lợi, P. Hải Châu I, Q. Hải Châu, Đà Nẵng"
    var currentEmergency = "Nguyễn Văn Hùng · Bố · 0912 345 678"
    val customCheckOut = "30/11/2026"
    val customMonthlyFee = 1_200_000L

    fun activeStudent(): Student = pendingDetailStudent ?: initialStudent

    fun renderStudent(student: Student) {
        pendingDetailStudent = student

        val codeText = student.studentCode.ifBlank { "22110345" }
        val nameText = student.fullName.ifBlank { "Nguyễn Minh Anh" }
        val genderText = student.gender.ifBlank { "Nữ" }
        val majorText = student.majorClass.ifBlank { "Công nghệ thông tin / K22" }
        val buildingText = student.building.ifBlank { "A" }
        val floorText = if (student.floor > 0) "Tầng ${student.floor}" else "Tầng 1"
        val roomText = student.roomCode.ifBlank { "A-101" }
        val bedText = student.bedCode.ifBlank { "Giường 01" }

        binding.tvDetailBreadcrumb.text = "SINH VIÊN / $codeText"
        binding.tvDetailAvatar.text = detailInitials(nameText)
        binding.tvDetailName.text = nameText
        binding.tvDetailMeta.text = "MSSV $codeText · $majorText"
        binding.tvDetailRoomBed.text = "Tòa $buildingText · $roomText · $bedText"

        val stayStatusText = student.status.ifBlank { "Đang lưu trú" }
        binding.badgeStayStatus.text = stayStatusText
        binding.badgeGender.text = genderText

        val isEnded = stayStatusText.contains("kết thúc", ignoreCase = true)
        binding.badgeContractValid.text = if (isEnded) "Đã kết thúc lưu trú" else "Hợp đồng đang hiệu lực"

        binding.tvInfoStudentCode.text = codeText
        binding.tvInfoDob.text = customDob
        binding.tvInfoGender.text = genderText
        binding.tvInfoMajorClass.text = majorText
        binding.tvInfoPhone.text = student.phone.ifBlank { "0905 123 456" }
        binding.tvInfoEmail.text = student.email.ifBlank { "anh.nm22110345@sv.edu.vn" }
        binding.tvInfoAddress.text = customAddress
        binding.tvInfoEmergency.text = currentEmergency

        binding.tvStayBuildingFloor.text = "Tòa $buildingText / $floorText"
        binding.tvStayRoomBed.text = "$roomText / $bedText"
        binding.tvStayCheckIn.text = student.checkInDate.ifBlank { "01/09/2026" }
        binding.tvStayCheckOut.text = customCheckOut
        binding.tvStayMonthlyFee.text = formatDetailVnd(customMonthlyFee)

        binding.tvTimelineTitle1.text = "Nhận phòng $roomText, ${bedText.lowercase()}"
        binding.tvTimelineSub1.text = student.checkInDate.ifBlank { "01/09/2026" }
    }

    renderStudent(initialStudent)

    val studentListener = activity.repository.listenStudents(
        onResult = { list ->
            val current = activeStudent()
            val matched = list.firstOrNull { item ->
                (item.id.isNotBlank() && item.id == current.id) ||
                        (item.studentCode.isNotBlank() && item.studentCode == current.studentCode)
            }
            if (matched != null) {
                val merged = if (matched.phone.isBlank() && current.phone.isNotBlank()) {
                    matched.copy(phone = current.phone)
                } else {
                    matched
                }
                renderStudent(merged)
            }
        },
        onError = { /* giữ dữ liệu hiện tại nếu lỗi mạng */ }
    )

    binding.root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) = Unit
        override fun onViewDetachedFromWindow(v: View) {
            studentListener.remove()
        }
    })

    binding.btnBackStudentDetail.setOnClickListener {
        activity.navigateTo(DormitoryScreen.STUDENTS)
    }

    binding.btnStudentDetailMore.setOnClickListener {
        val actions = arrayOf("Chuyển phòng", "Kết thúc lưu trú", "Lịch sử lưu trú")
        AlertDialog.Builder(activity)
            .setTitle("Thao tác hồ sơ sinh viên")
            .setItems(actions) { _, which ->
                val current = activeStudent()
                when (which) {
                    0 -> {
                        setSelectedStudentForDetail(current)
                        activity.navigateTo(DormitoryScreen.TRANSFER_ROOM)
                    }
                    1 -> {
                        showEndStayDialog(activity, current) { reason ->
                            val targetId = current.id.ifBlank { current.studentCode }
                            activity.repository.endStudentStay(
                                studentId = targetId,
                                reason = reason,
                                onSuccess = {
                                    activity.showToast("Đã kết thúc lưu trú cho ${current.fullName}")
                                    activity.navigateTo(DormitoryScreen.STUDENTS)
                                },
                                onError = { err ->
                                    activity.showToast(err.message ?: "Không thể kết thúc lưu trú")
                                }
                            )
                        }
                    }
                    2 -> {
                        setSelectedStudentForDetail(current)
                        activity.navigateTo(DormitoryScreen.STAY_TIMELINE)
                    }
                }
            }
            .show()
    }

    binding.btnViewAllPayments.setOnClickListener {
        activity.navigateTo(DormitoryScreen.FINANCE)
    }

    binding.btnEditStudentDetail.setOnClickListener {
        val current = activeStudent()
        val container = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (16 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, 0)
        }
        val etPhone = EditText(activity).apply {
            hint = "Số điện thoại"
            setText(current.phone)
        }
        val etEmergency = EditText(activity).apply {
            hint = "Liên hệ khẩn cấp"
            setText(currentEmergency)
        }
        container.addView(etPhone)
        container.addView(etEmergency)

        AlertDialog.Builder(activity)
            .setTitle("Chỉnh sửa thông tin liên hệ")
            .setView(container)
            .setPositiveButton("Lưu") { _, _ ->
                val newPhone = etPhone.text.toString().trim().ifBlank { current.phone }
                val newEmergency = etEmergency.text.toString().trim().ifBlank { currentEmergency }

                val db = FirebaseFirestore.getInstance()
                val collection = db.collection("students")
                val updates = mapOf(
                    "phone" to newPhone,
                    "emergencyContact" to newEmergency
                )

                val onSaved = {
                    currentEmergency = newEmergency
                    val updated = current.copy(phone = newPhone)
                    pendingDetailStudent = updated
                    binding.tvInfoPhone.text = newPhone
                    binding.tvInfoEmergency.text = newEmergency
                    activity.showToast("Đã lưu cập nhật lên Firebase")
                }

                when {
                    current.id.isNotBlank() -> {
                        collection.document(current.id)
                            .update(updates)
                            .addOnSuccessListener { onSaved() }
                            .addOnFailureListener { e ->
                                activity.showToast(e.message ?: "Lỗi khi cập nhật lên Firebase")
                            }
                    }
                    current.studentCode.isNotBlank() -> {
                        collection.whereEqualTo("studentCode", current.studentCode)
                            .get()
                            .addOnSuccessListener { snapshot ->
                                val doc = snapshot.documents.firstOrNull()
                                if (doc != null) {
                                    doc.reference.update(updates)
                                        .addOnSuccessListener { onSaved() }
                                        .addOnFailureListener { e ->
                                            activity.showToast(e.message ?: "Lỗi khi cập nhật lên Firebase")
                                        }
                                } else {
                                    collection.document(current.studentCode)
                                        .set(updates, SetOptions.merge())
                                        .addOnSuccessListener { onSaved() }
                                        .addOnFailureListener { e ->
                                            activity.showToast(e.message ?: "Lỗi khi cập nhật lên Firebase")
                                        }
                                }
                            }
                            .addOnFailureListener { e ->
                                activity.showToast(e.message ?: "Lỗi khi cập nhật lên Firebase")
                            }
                    }
                    else -> activity.showToast("Không tìm thấy mã hồ sơ sinh viên để cập nhật")
                }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    binding.btnTransferFromDetail.setOnClickListener {
        setSelectedStudentForDetail(activeStudent())
        activity.navigateTo(DormitoryScreen.TRANSFER_ROOM)
    }
}