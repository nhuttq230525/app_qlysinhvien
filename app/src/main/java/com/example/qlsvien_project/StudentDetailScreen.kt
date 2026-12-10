package com.example.qlsvien_project

import android.app.AlertDialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.view.View
import android.widget.ArrayAdapter
import androidx.core.content.ContextCompat
import com.example.qlsvien_project.databinding.DialogAdminEditStudentBinding
import com.example.qlsvien_project.databinding.LayoutStudentDetailBinding
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

private var pendingDetailStudent: Student? = null
private var pendingEmergencyContact: String = ""

fun setSelectedStudentForDetail(student: Student?) {
    pendingDetailStudent = student
}

fun getSelectedStudentForDetail(): Student? = pendingDetailStudent

private fun detailInitials(fullName: String): String {
    val parts = fullName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (parts.isEmpty()) return "SV"
    if (parts.size == 1) return parts[0].take(2).uppercase()
    return (parts.first().take(1) + parts.last().take(1)).uppercase()
}

private fun DormRoom.extractCode(): String {
    for (prop in listOf("roomCode", "code", "name", "title")) {
        runCatching {
            val field = this::class.java.getDeclaredField(prop)
            field.isAccessible = true
            val v = field.get(this)?.toString().orEmpty()
            if (v.isNotBlank()) return v
        }
    }
    return id
}

private fun DormRoom.extractOccupied(): Int {
    for (prop in listOf("occupied", "currentOccupants", "occupiedBeds", "currentCount")) {
        runCatching {
            val field = this::class.java.getDeclaredField(prop)
            field.isAccessible = true
            val v = field.get(this)
            if (v is Int) return v
            if (v is Long) return v.toInt()
        }
    }
    return 0
}

private fun DormRoom.extractStatus(): String {
    for (prop in listOf("status", "state", "roomStatus")) {
        runCatching {
            val field = this::class.java.getDeclaredField(prop)
            field.isAccessible = true
            val v = field.get(this)?.toString().orEmpty()
            if (v.isNotBlank()) return v
        }
    }
    return ""
}

private fun checkRoomAvailabilityError(
    room: DormRoom?,
    roomCodeInput: String,
    previousRoomCode: String
): String? {
    if (roomCodeInput.isBlank()) return null
    if (previousRoomCode.isNotBlank() && roomCodeInput.equals(previousRoomCode, ignoreCase = true)) {
        return null
    }
    if (room == null) return null

    val statusLower = room.extractStatus().trim().lowercase()
    if (statusLower.contains("bảo trì")) {
        return "Phòng ${room.extractCode()} đang bảo trì, không thể nhận sinh viên"
    }
    val occupied = room.extractOccupied()
    if (statusLower.contains("đầy") || (room.capacity > 0 && occupied >= room.capacity)) {
        return "Phòng ${room.extractCode()} đã đầy (${occupied}/${room.capacity}), vui lòng chọn phòng khác"
    }
    return null
}

private fun openAdminEditStudentDialog(
    activity: MainActivity,
    student: Student?,
    rooms: List<DormRoom>,
    onSaved: (Student) -> Unit
) {
    val dialogBinding = DialogAdminEditStudentBinding.inflate(LayoutInflater.from(activity))
    val statuses = listOf("Đang lưu trú", "Đã trả phòng", "Kết thúc lưu trú")

    val currentName = student?.fullName.orEmpty()
    val currentCode = student?.studentCode.orEmpty()
    val currentMajor = student?.majorClass.orEmpty()
    val currentPhone = student?.phone.orEmpty()
    val currentEmergency = pendingEmergencyContact
    val currentBuilding = student?.building.orEmpty()
    val currentFloor = student?.floor?.takeIf { it > 0 }?.toString().orEmpty()
    val currentRoom = student?.roomCode.orEmpty()
    val currentBed = student?.bedCode.orEmpty()
    val currentCheckIn = student?.checkInDate.orEmpty()
    val currentStatus = student?.status.orEmpty()

    dialogBinding.tvEditStudentSubtitle.text = listOfNotNull(
        currentName.takeIf { it.isNotBlank() },
        currentCode.takeIf { it.isNotBlank() }?.let { "MSSV $it" }
    ).joinToString(" · ")

    dialogBinding.etEditFullName.setText(currentName)
    dialogBinding.etEditStudentCode.setText(currentCode)
    dialogBinding.etEditMajor.setText(currentMajor)
    dialogBinding.etEditPhone.setText(currentPhone)
    dialogBinding.etEditEmergency.setText(currentEmergency)
    dialogBinding.etEditBuilding.setText(currentBuilding)
    dialogBinding.etEditFloor.setText(currentFloor)
    dialogBinding.etEditRoomCode.setText(currentRoom)
    dialogBinding.etEditBedCode.setText(currentBed)
    dialogBinding.etEditCheckIn.setText(currentCheckIn)

    dialogBinding.spEditStatus.adapter = ArrayAdapter(
        activity,
        android.R.layout.simple_spinner_dropdown_item,
        statuses
    )
    val statusIndex = statuses.indexOfFirst { it.equals(currentStatus, ignoreCase = true) }
    if (statusIndex >= 0) {
        dialogBinding.spEditStatus.setSelection(statusIndex)
    }

    val dialog = AlertDialog.Builder(activity)
        .setView(dialogBinding.root)
        .create()
    dialog.window?.setBackgroundDrawable(
        ContextCompat.getDrawable(activity, android.R.color.transparent)
            ?: ColorDrawable(Color.TRANSPARENT)
    )

    dialogBinding.btnCancelEditStudent.setOnClickListener { dialog.dismiss() }

    dialogBinding.btnSaveEditStudent.setOnClickListener {
        val newName = dialogBinding.etEditFullName.text.toString().trim()
        val newCode = dialogBinding.etEditStudentCode.text.toString().trim()
        val newMajor = dialogBinding.etEditMajor.text.toString().trim()
        val newPhone = dialogBinding.etEditPhone.text.toString().trim()
        val newEmergency = dialogBinding.etEditEmergency.text.toString().trim()
        val newBuilding = dialogBinding.etEditBuilding.text.toString().trim()
        val newFloor = dialogBinding.etEditFloor.text.toString().trim().toIntOrNull() ?: 0
        val newRoom = dialogBinding.etEditRoomCode.text.toString().trim()
        val newBed = dialogBinding.etEditBedCode.text.toString().trim()
        val newCheckIn = dialogBinding.etEditCheckIn.text.toString().trim()
        val newStatus = statuses[dialogBinding.spEditStatus.selectedItemPosition]

        if (newName.isBlank()) {
            dialogBinding.etEditFullName.error = "Vui lòng nhập họ và tên"
            dialogBinding.etEditFullName.requestFocus()
            return@setOnClickListener
        }

        val targetRoom = rooms.firstOrNull { it.extractCode().equals(newRoom, ignoreCase = true) }
        val roomError = checkRoomAvailabilityError(
            room = targetRoom,
            roomCodeInput = newRoom,
            previousRoomCode = currentRoom
        )
        if (roomError != null) {
            dialogBinding.etEditRoomCode.error = roomError
            dialogBinding.etEditRoomCode.requestFocus()
            activity.showToast(roomError)
            return@setOnClickListener
        }

        val updates = mapOf(
            "fullName" to newName,
            "studentCode" to newCode,
            "majorClass" to newMajor,
            "phone" to newPhone,
            "emergencyContact" to newEmergency,
            "building" to newBuilding,
            "floor" to newFloor,
            "roomCode" to newRoom,
            "bedCode" to newBed,
            "checkInDate" to newCheckIn,
            "status" to newStatus
        )

        val updatedStudent = (student ?: Student()).copy(
            fullName = newName,
            studentCode = newCode,
            majorClass = newMajor,
            phone = newPhone,
            building = newBuilding,
            floor = newFloor,
            roomCode = newRoom,
            bedCode = newBed,
            checkInDate = newCheckIn,
            status = newStatus
        )

        val applySuccess = {
            pendingEmergencyContact = newEmergency
            onSaved(updatedStudent)
            activity.showToast("Đã cập nhật hồ sơ sinh viên lên Firebase")
            dialog.dismiss()
        }

        val db = FirebaseFirestore.getInstance()
        val collection = db.collection("students")
        val docId = student?.id.orEmpty()

        when {
            docId.isNotBlank() -> {
                collection.document(docId)
                    .set(updates, SetOptions.merge())
                    .addOnSuccessListener { applySuccess() }
                    .addOnFailureListener { e ->
                        activity.showToast(e.message ?: "Lỗi khi cập nhật lên Firebase")
                    }
            }
            newCode.isNotBlank() -> {
                collection.whereEqualTo("studentCode", newCode)
                    .get()
                    .addOnSuccessListener { snapshot ->
                        val doc = snapshot.documents.firstOrNull()
                        if (doc != null) {
                            doc.reference.set(updates, SetOptions.merge())
                                .addOnSuccessListener { applySuccess() }
                                .addOnFailureListener { e ->
                                    activity.showToast(e.message ?: "Lỗi khi cập nhật lên Firebase")
                                }
                        } else {
                            collection.document(newCode)
                                .set(updates, SetOptions.merge())
                                .addOnSuccessListener { applySuccess() }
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

    dialog.show()
}

fun bindStudentDetailScreen(activity: MainActivity) {
    val binding = LayoutStudentDetailBinding.inflate(
        LayoutInflater.from(activity),
        activity.binding.fragmentContainer,
        true
    )

    var currentStudent: Student? = pendingDetailStudent
    var cachedRooms: List<DormRoom> = emptyList()

    fun activeStudent(): Student? = pendingDetailStudent ?: currentStudent

    fun renderStudent(student: Student?) {
        currentStudent = student
        pendingDetailStudent = student

        val codeText = student?.studentCode.orEmpty()
        val nameText = student?.fullName.orEmpty()
        val genderText = student?.gender.orEmpty()
        val majorText = student?.majorClass.orEmpty()
        val buildingText = student?.building.orEmpty()
        val floorText = student?.floor?.takeIf { it > 0 }?.let { "Tầng $it" }.orEmpty()
        val roomText = student?.roomCode.orEmpty()
        val bedText = student?.bedCode.orEmpty()
        val phoneText = student?.phone.orEmpty()
        val emailText = student?.email.orEmpty()
        val emergencyText = pendingEmergencyContact
        val checkInText = student?.checkInDate.orEmpty()
        val stayStatusText = student?.status.takeIf { !it.isNullOrBlank() } ?: "Đang lưu trú"

        binding.tvDetailBreadcrumb.text = if (codeText.isNotBlank()) "SINH VIÊN / $codeText" else "SINH VIÊN"
        binding.tvDetailAvatar.text = detailInitials(nameText)
        binding.tvDetailName.text = nameText.ifBlank { "—" }
        binding.tvDetailMeta.text = listOfNotNull(
            codeText.takeIf { it.isNotBlank() }?.let { "MSSV $it" },
            majorText.takeIf { it.isNotBlank() }
        ).joinToString(" · ").ifBlank { "—" }

        binding.tvDetailRoomBed.text = listOfNotNull(
            buildingText.takeIf { it.isNotBlank() }?.let { "Tòa $it" },
            roomText.takeIf { it.isNotBlank() },
            bedText.takeIf { it.isNotBlank() }
        ).joinToString(" · ").ifBlank { "—" }

        binding.badgeStayStatus.text = stayStatusText
        binding.badgeGender.text = genderText.ifBlank { "—" }

        val isEnded = stayStatusText.contains("kết thúc", ignoreCase = true) ||
                stayStatusText.contains("trả phòng", ignoreCase = true)
        binding.badgeContractValid.text = if (isEnded) "Đã kết thúc lưu trú" else "Hợp đồng đang hiệu lực"

        binding.tvInfoStudentCode.text = codeText.ifBlank { "—" }
        binding.tvInfoGender.text = genderText.ifBlank { "—" }
        binding.tvInfoMajorClass.text = majorText.ifBlank { "—" }
        binding.tvInfoPhone.text = phoneText.ifBlank { "—" }
        binding.tvInfoEmail.text = emailText.ifBlank { "—" }
        binding.tvInfoEmergency.text = emergencyText.ifBlank { "—" }

        binding.tvStayBuildingFloor.text = listOfNotNull(
            buildingText.takeIf { it.isNotBlank() }?.let { "Tòa $it" },
            floorText.takeIf { it.isNotBlank() }
        ).joinToString(" / ").ifBlank { "—" }

        binding.tvStayRoomBed.text = listOfNotNull(
            roomText.takeIf { it.isNotBlank() },
            bedText.takeIf { it.isNotBlank() }
        ).joinToString(" / ").ifBlank { "—" }

        binding.tvStayCheckIn.text = checkInText.ifBlank { "—" }

        binding.tvTimelineTitle1.text = listOfNotNull(
            roomText.takeIf { it.isNotBlank() }?.let { "Nhận phòng $it" },
            bedText.takeIf { it.isNotBlank() }?.lowercase()
        ).joinToString(", ").ifBlank { "Chưa có mốc nhận phòng" }
        binding.tvTimelineSub1.text = checkInText.ifBlank { "—" }
    }

    renderStudent(currentStudent)

    val studentListener = activity.repository.listenStudents(
        onResult = { list ->
            val current = activeStudent() ?: return@listenStudents
            val matched = list.firstOrNull { item ->
                (item.id.isNotBlank() && current.id.isNotBlank() && item.id == current.id) ||
                        (item.studentCode.isNotBlank() && current.studentCode.isNotBlank() &&
                                item.studentCode.equals(current.studentCode, ignoreCase = true)) ||
                        (item.id.isBlank() && item.studentCode.isBlank() &&
                                current.fullName.isNotBlank() &&
                                item.fullName.equals(current.fullName, ignoreCase = true))
            }

            if (matched != null) {
                renderStudent(matched)
            }
        },
        onError = { /* giữ dữ liệu hiện tại nếu lỗi mạng */ }
    )

    val roomListener = activity.repository.listenRooms(
        onResult = { cachedRooms = it },
        onError = {}
    )

    binding.root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) = Unit
        override fun onViewDetachedFromWindow(v: View) {
            studentListener.remove()
            roomListener.remove()
        }
    })

    val openStayHistoryScreen: () -> Unit = {
        setSelectedStudentForDetail(activeStudent())
        activity.navigateTo(DormitoryScreen.STAY_TIMELINE)
    }

    binding.tvTimelineTitle1.setOnClickListener { openStayHistoryScreen() }
    binding.tvTimelineSub1.setOnClickListener { openStayHistoryScreen() }
    (binding.tvTimelineTitle1.parent as? View)?.setOnClickListener { openStayHistoryScreen() }
    (binding.tvTimelineTitle1.parent?.parent as? View)?.setOnClickListener { openStayHistoryScreen() }

    binding.btnBackStudentDetail.setOnClickListener {
        activity.navigateTo(DormitoryScreen.STUDENTS)
    }

    binding.btnStudentDetailMore.setOnClickListener {
        val current = activeStudent() ?: return@setOnClickListener
        val actions = arrayOf("Tạo hóa đơn", "Chuyển phòng", "Kết thúc lưu trú", "Lịch sử lưu trú")
        AlertDialog.Builder(activity)
            .setTitle("Thao tác hồ sơ sinh viên")
            .setItems(actions) { _, which ->
                when (which) {
                    0 -> {
                        val studentId = current.id.ifBlank { current.studentCode.ifBlank { current.fullName } }
                        showCreateInvoiceDialog(
                            activity = activity,
                            studentId = studentId,
                            studentName = current.fullName,
                            roomCode = current.roomCode
                        )
                    }
                    1 -> {
                        setSelectedStudentForDetail(current)
                        activity.navigateTo(DormitoryScreen.TRANSFER_ROOM)
                    }
                    2 -> {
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
                    3 -> openStayHistoryScreen()
                }
            }
            .show()
    }

    binding.btnViewAllPayments.setOnClickListener {
        activity.navigateTo(DormitoryScreen.FINANCE)
    }

    binding.btnEditStudentDetail.setOnClickListener {
        openAdminEditStudentDialog(
            activity = activity,
            student = activeStudent(),
            rooms = cachedRooms,
            onSaved = { updated ->
                renderStudent(updated)
            }
        )
    }

    binding.btnTransferFromDetail.setOnClickListener {
        setSelectedStudentForDetail(activeStudent())
        activity.navigateTo(DormitoryScreen.TRANSFER_ROOM)
    }
}