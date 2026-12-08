package com.example.qlsvien_project

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query

data class Student(
    val id: String = "",
    val studentCode: String = "",
    val fullName: String = "",
    val roomCode: String = "",
    val phone: String = "",
    val status: String = "Đang ở",
    val createdAt: Long = System.currentTimeMillis(),
    val endStayDate: Long? = null,
    val endStayReason: String = "",
    val birthDate: String = "",
    val gender: String = "Nữ",
    val majorClass: String = "",
    val email: String = "",
    val address: String = "",
    val emergencyName: String = "",
    val emergencyRelation: String = "Bố",
    val emergencyPhone: String = "",
    val building: String = "A",
    val floor: Int = 1,
    val bedCode: String = "Giường 01",
    val checkInDate: String = "",
    val expiryDate: String = "30/11/2026",
    val deposit: String = "",
    val note: String = ""
)

data class RoomTransferRequest(
    val id: String = "",
    val studentId: String = "",
    val studentCode: String = "",
    val fullName: String = "",
    val fromRoom: String = "",
    val toRoom: String = "",
    val reason: String = "",
    val status: String = "Chờ duyệt",
    val createdAt: Long = System.currentTimeMillis()
)
data class DormRoom(
    val id: String = "",
    val code: String = "",
    val building: String = "A",
    val floor: Int = 1,
    val capacity: Int = 4,
    val isMaintenance: Boolean = false,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
class DormitoryRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    private val studentsCollection = db.collection("students")
    private val transfersCollection = db.collection("room_transfers")
    private val roomsCollection = db.collection("rooms")
    fun addStudent(
        student: Student,
        onSuccess: () -> Unit,
        onError: (Exception) -> Unit
    ) {
        val docRef = studentsCollection.document()
        val newStudent = student.copy(id = docRef.id)

        docRef.set(newStudent)
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { exception -> onError(exception) }
    }

    fun listenStudents(
        onResult: (List<Student>) -> Unit,
        onError: (Exception) -> Unit = {}
    ): ListenerRegistration {
        return studentsCollection
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    onError(error)
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull { doc ->
                    doc.toObject(Student::class.java)?.copy(id = doc.id)
                }.orEmpty()
                onResult(list)
            }
    }

    fun endStudentStay(
        studentId: String,
        reason: String = "",
        onSuccess: () -> Unit,
        onError: (Exception) -> Unit
    ) {
        if (studentId.isBlank()) {
            onError(IllegalArgumentException("Thiếu ID sinh viên"))
            return
        }

        studentsCollection.document(studentId)
            .update(
                mapOf(
                    "status" to "Đã trả phòng",
                    "roomCode" to "",
                    "endStayDate" to System.currentTimeMillis(),
                    "endStayReason" to reason
                )
            )
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { onError(it) }
    }

    fun createTransferRequest(
        request: RoomTransferRequest,
        onSuccess: () -> Unit,
        onError: (Exception) -> Unit
    ) {
        val docRef = transfersCollection.document()
        val item = request.copy(id = docRef.id, status = "Chờ duyệt")
        docRef.set(item)
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { onError(it) }
    }

    fun listenTransferRequests(
        onResult: (List<RoomTransferRequest>) -> Unit,
        onError: (Exception) -> Unit = {}
    ): ListenerRegistration {
        return transfersCollection
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    onError(error)
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull { doc ->
                    doc.toObject(RoomTransferRequest::class.java)?.copy(id = doc.id)
                }.orEmpty()
                onResult(list)
            }
    }

    fun approveTransfer(
        request: RoomTransferRequest,
        onSuccess: () -> Unit,
        onError: (Exception) -> Unit
    ) {
        if (request.id.isBlank() || request.studentId.isBlank()) {
            onError(IllegalArgumentException("Thiếu thông tin yêu cầu chuyển phòng"))
            return
        }

        db.runBatch { batch ->
            val transferRef = transfersCollection.document(request.id)
            val studentRef = studentsCollection.document(request.studentId)

            batch.update(transferRef, "status", "Đã duyệt")
            batch.update(studentRef, "roomCode", request.toRoom)
        }
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { onError(it) }
    }

    fun rejectTransfer(
        requestId: String,
        onSuccess: () -> Unit,
        onError: (Exception) -> Unit
    ) {
        if (requestId.isBlank()) {
            onError(IllegalArgumentException("Thiếu ID yêu cầu chuyển phòng"))
            return
        }

        transfersCollection.document(requestId)
            .update("status", "Từ chối")
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { onError(it) }
    }
    fun listenRooms(
        onResult: (List<DormRoom>) -> Unit,
        onError: (Exception) -> Unit = {}
    ): ListenerRegistration {
        return roomsCollection
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    onError(error)
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull { doc ->
                    doc.toObject(DormRoom::class.java)?.copy(id = doc.id)
                }.orEmpty()
                onResult(list)
            }
    }
    fun addRoom(
        room: DormRoom,
        onSuccess: () -> Unit,
        onError: (Exception) -> Unit
    ) {
        val docRef = roomsCollection.document()
        val newRoom = room.copy(id = docRef.id)

        docRef.set(newRoom)
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { onError(it) }
    }
    fun DormitoryRepository.updateStudentContact(
        student: Student,
        phone: String,
        emergencyContact: String,
        onSuccess: () -> Unit,
        onError: (Throwable) -> Unit
    ) {
        val db = com.google.firebase.firestore.FirebaseFirestore.getInstance()
        val updates = mapOf(
            "phone" to phone,
            "emergencyContact" to emergencyContact
        )
        val collection = db.collection("students")

        when {
            student.id.isNotBlank() -> {
                collection.document(student.id)
                    .update(updates)
                    .addOnSuccessListener { onSuccess() }
                    .addOnFailureListener { onError(it) }
            }
            student.studentCode.isNotBlank() -> {
                collection.whereEqualTo("studentCode", student.studentCode)
                    .get()
                    .addOnSuccessListener { snapshot ->
                        val doc = snapshot.documents.firstOrNull()
                        if (doc != null) {
                            doc.reference.update(updates)
                                .addOnSuccessListener { onSuccess() }
                                .addOnFailureListener { onError(it) }
                        } else {
                            collection.document(student.studentCode)
                                .set(updates, com.google.firebase.firestore.SetOptions.merge())
                                .addOnSuccessListener { onSuccess() }
                                .addOnFailureListener { onError(it) }
                        }
                    }
                    .addOnFailureListener { onError(it) }
            }
            else -> onError(IllegalArgumentException("Không tìm thấy mã hồ sơ sinh viên để cập nhật"))
        }
    }
}