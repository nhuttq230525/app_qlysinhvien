package com.example.qlsvien_project

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import com.example.qlsvien_project.databinding.LayoutAddStudentBinding
import java.util.Calendar
import java.util.Locale

fun bindAddStudentScreen(activity: MainActivity) {
    val binding = LayoutAddStudentBinding.inflate(
        LayoutInflater.from(activity),
        activity.binding.fragmentContainer,
        true
    )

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

    // Picker tòa nhà / tầng / giường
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
            building = selectedBuilding,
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
}