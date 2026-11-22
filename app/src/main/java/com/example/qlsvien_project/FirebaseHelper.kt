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
    val endStayReason: String = ""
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

class DormitoryRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    private val studentsCollection = db.collection("students")
    private val transfersCollection = db.collection("room_transfers")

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
}