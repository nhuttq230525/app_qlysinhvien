package com.example.qlsvien_project

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isEmpty
import com.example.qlsvien_project.databinding.ActivityMainBinding

enum class DormitoryScreen {
    OVERVIEW,
    ROOMS,
    STUDENTS,
    ADD_STUDENT,
    STUDENT_DETAIL,
    TRANSFER_ROOM,
    STAY_TIMELINE,
    FINANCE,
    ACCOUNT
}

class MainActivity : AppCompatActivity() {

    lateinit var binding: ActivityMainBinding
        private set

    val repository: DormitoryRepository by lazy { DormitoryRepository() }

    private val backStack = ArrayDeque<DormitoryScreen>()
    private var currentScreen: DormitoryScreen = DormitoryScreen.OVERVIEW
    private var isUpdatingNav = false

    private val mainTabScreens = setOf(
        DormitoryScreen.OVERVIEW,
        DormitoryScreen.STUDENTS,
        DormitoryScreen.ROOMS,
        DormitoryScreen.ACCOUNT
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupBackPressedHandler()
        setupBottomNavigation()
        navigateTo(DormitoryScreen.OVERVIEW, addToHistory = false, clearHistory = true)
    }

    private fun setupBackPressedHandler() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (backStack.isNotEmpty()) {
                    goBack()
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })
    }

    private fun setupBottomNavigation() {
        binding.bottomNav.setOnItemSelectedListener { item ->
            if (isUpdatingNav) return@setOnItemSelectedListener true

            val targetScreen = when (item.itemId) {
                R.id.nav_overview -> DormitoryScreen.OVERVIEW
                R.id.nav_students -> DormitoryScreen.STUDENTS
                R.id.nav_rooms -> DormitoryScreen.ROOMS
                R.id.nav_account -> DormitoryScreen.ACCOUNT
                else -> null
            }

            if (targetScreen != null) {
                if (targetScreen != currentScreen || binding.fragmentContainer.isEmpty()) {
                    navigateTo(targetScreen, addToHistory = false, clearHistory = true)
                }
                true
            } else {
                false
            }
        }
    }

    fun navigateTo(
        screen: DormitoryScreen,
        addToHistory: Boolean = true,
        clearHistory: Boolean = false
    ) {
        if (clearHistory) {
            backStack.clear()
        } else if (addToHistory && currentScreen != screen) {
            backStack.addLast(currentScreen)
        }

        currentScreen = screen
        updateBottomNavVisibilityAndSelection(screen)
        renderScreen(screen)
    }

    fun goBack() {
        val previous = backStack.removeLastOrNull()
        if (previous != null) {
            currentScreen = previous
            updateBottomNavVisibilityAndSelection(previous)
            renderScreen(previous)
        } else {
            finish()
        }
    }

    private fun updateBottomNavVisibilityAndSelection(screen: DormitoryScreen) {
        if (screen in mainTabScreens) {
            binding.bottomNav.visibility = View.VISIBLE
            val targetMenuId = when (screen) {
                DormitoryScreen.OVERVIEW -> R.id.nav_overview
                DormitoryScreen.STUDENTS -> R.id.nav_students
                DormitoryScreen.ROOMS -> R.id.nav_rooms
                DormitoryScreen.ACCOUNT -> R.id.nav_account
                else -> R.id.nav_overview
            }
            if (binding.bottomNav.selectedItemId != targetMenuId) {
                isUpdatingNav = true
                try {
                    binding.bottomNav.selectedItemId = targetMenuId
                } finally {
                    isUpdatingNav = false
                }
            }
        } else {
            binding.bottomNav.visibility = View.GONE
        }
    }

    private fun renderScreen(screen: DormitoryScreen) {
        binding.fragmentContainer.removeAllViews()

        when (screen) {
            DormitoryScreen.OVERVIEW -> bindOverviewScreen(this)
            DormitoryScreen.ROOMS -> bindRoomManagementScreen(this)
            DormitoryScreen.STUDENTS -> bindStudentListScreen(this)
            DormitoryScreen.ADD_STUDENT -> bindAddStudentScreen(this)
            DormitoryScreen.STUDENT_DETAIL -> bindStudentDetailScreen(this)
            DormitoryScreen.TRANSFER_ROOM -> bindTransferRoomScreen(this)
            DormitoryScreen.STAY_TIMELINE -> bindStayTimelineScreen(this)
            DormitoryScreen.FINANCE -> bindFinanceScreen(this)
            DormitoryScreen.ACCOUNT -> bindAccountScreen(this)
        }
    }

    fun showToast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }
}