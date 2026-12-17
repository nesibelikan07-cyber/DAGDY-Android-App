package com.example.dagdy

import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.inputmethod.EditorInfo
import android.view.KeyEvent
import android.widget.TextView
import android.widget.Toast
import android.widget.LinearLayout
import android.widget.ImageView
import android.widget.EditText
import androidx.appcompat.app.AppCompatActivity
import androidx.drawerlayout.widget.DrawerLayout
import androidx.core.view.GravityCompat
import com.bumptech.glide.Glide
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.navigation.NavigationView
import com.google.android.material.button.MaterialButton
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

class HomeActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var db: FirebaseFirestore
    private lateinit var drawerLayout: DrawerLayout
    private lateinit var navigationView: NavigationView
    private lateinit var cardRequests: LinearLayout

    private var userListener: ListenerRegistration? = null

    companion object {
        private const val MENU_FAVORITES_ID = 987653
        private const val MENU_ADMIN_ID = 987654
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        auth = FirebaseAuth.getInstance()

        if (auth.currentUser == null) {
            openLogin()
            return
        }

        setContentView(R.layout.activity_home)

        db = FirebaseFirestore.getInstance()

        drawerLayout = findViewById(R.id.drawerLayout)
        navigationView = findViewById(R.id.navigationView)
        cardRequests = findViewById(R.id.cardRequests)

        cardRequests.setOnClickListener {
            navigateTo(RequestActivity::class.java)
        }

        findViewById<LinearLayout>(R.id.cardMyLessons)
            .setOnClickListener {
                navigateTo(MyLessonsActivity::class.java)
            }

        findViewById<LinearLayout>(R.id.cardAchievements)
            .setOnClickListener {
                startActivity(
                    Intent(this, AchievementsActivity::class.java)
                )
            }

        loadUserData()
        setupToolbar()
        setupBottomNavigation()
        setupDrawer()
        setupMainButtons()
        setupHomeSearch()

        checkAdminAccess()
    }

    // =====================================
    // ӘКІМШІ ҚҰҚЫҒЫН ТЕКСЕРУ
    // =====================================

    private fun checkAdminAccess() {

        val user = auth.currentUser ?: return

        db.collection("admins")
            .document(user.uid)
            .get()
            .addOnSuccessListener { document ->

                val isAdmin =
                    document.exists() &&
                            document.getBoolean("enabled") == true

                if (isAdmin) {
                    showAdminMenu()
                } else {
                    hideAdminMenu()
                }
            }
            .addOnFailureListener {
                hideAdminMenu()
            }
    }

    private fun showAdminMenu() {

        val menu = navigationView.menu

        if (menu.findItem(MENU_ADMIN_ID) != null) return

        menu.add(
            Menu.NONE,
            MENU_ADMIN_ID,
            8,
            "Әкімші панелі"
        ).apply {
            setIcon(R.drawable.ic_admin)
            isCheckable = false
        }
    }

    private fun hideAdminMenu() {
        navigationView.menu.removeItem(MENU_ADMIN_ID)
    }

    // =====================================
    // TOOLBAR
    // =====================================

    private fun setupToolbar() {

        val toolbar = findViewById<MaterialToolbar>(R.id.toolbar)

        toolbar.setNavigationOnClickListener {
            drawerLayout.openDrawer(GravityCompat.START)
        }
    }

    // =====================================
    // ІЗДЕУ
    // =====================================

    private fun setupHomeSearch() {

        val searchInput = findViewById<EditText>(R.id.etHomeSearch)

        searchInput.setOnEditorActionListener { _, actionId, event ->

            val isSearch =
                actionId == EditorInfo.IME_ACTION_SEARCH ||
                        (
                                event?.keyCode == KeyEvent.KEYCODE_ENTER &&
                                        event.action == KeyEvent.ACTION_DOWN
                                )

            if (isSearch) {

                val query = searchInput.text.toString().trim()

                if (query.isEmpty()) {
                    Toast.makeText(
                        this,
                        "Іздеу үшін дағды атауын енгізіңіз",
                        Toast.LENGTH_SHORT
                    ).show()
                } else {

                    val intent = Intent(this, MatchActivity::class.java)
                    intent.putExtra("searchSkill", query)
                    startActivity(intent)
                }

                true
            } else {
                false
            }
        }
    }

    // =====================================
    // BOTTOM NAVIGATION
    // =====================================

    private fun setupBottomNavigation() {

        val bottomNavigation =
            findViewById<BottomNavigationView>(R.id.bottomNavigation)

        bottomNavigation.selectedItemId = R.id.navHome

        bottomNavigation.setOnItemSelectedListener { item ->

            when (item.itemId) {

                R.id.navHome -> true

                R.id.navSkills -> {
                    navigateTo(SkillsActivity::class.java)
                    true
                }

                R.id.navChats -> {
                    navigateTo(ChatsActivity::class.java)
                    true
                }

                R.id.navProfile -> {
                    navigateTo(ProfileActivity::class.java)
                    true
                }

                else -> false
            }
        }
    }

    // =====================================
    // DRAWER
    // =====================================

    private fun setupDrawer() {

        val menu = navigationView.menu

        if (menu.findItem(MENU_FAVORITES_ID) == null) {

            menu.add(
                Menu.NONE,
                MENU_FAVORITES_ID,
                6,
                "Таңдаулылар"
            ).apply {
                setIcon(R.drawable.ic_favorite)
                isCheckable = true
            }
        }

        navigationView.setNavigationItemSelectedListener { item ->

            navigationView.itemIconTintList =
                android.content.res.ColorStateList.valueOf(
                    android.graphics.Color.parseColor("#7657E8")
                )

            when (item.itemId) {

                R.id.drawerHome -> {
                    drawerLayout.closeDrawers()
                }

                R.id.drawerSkills -> {
                    navigateTo(SkillsActivity::class.java)
                }

                R.id.drawerMatches -> {
                    navigateTo(MatchActivity::class.java)
                }

                R.id.drawerRequests -> {
                    navigateTo(RequestActivity::class.java)
                }

                R.id.drawerChats -> {
                    navigateTo(ChatsActivity::class.java)
                }

                MENU_FAVORITES_ID -> {
                    navigateTo(FavoritesActivity::class.java)
                }

                R.id.drawerProfile -> {
                    navigateTo(ProfileActivity::class.java)
                }

                MENU_ADMIN_ID -> {
                    drawerLayout.closeDrawers()
                    openAdminPanel()
                }

                R.id.drawerLogout -> {
                    logout()
                }
            }

            true
        }
    }

    private fun openAdminPanel() {

        val user = auth.currentUser ?: return

        db.collection("admins")
            .document(user.uid)
            .get()
            .addOnSuccessListener { document ->

                if (document.exists() &&
                    document.getBoolean("enabled") == true
                ) {
                    startActivity(
                        Intent(this, AdminActivity::class.java)
                    )
                } else {
                    hideAdminMenu()
                    Toast.makeText(
                        this,
                        "Әкімші рұқсаты жоқ",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
            .addOnFailureListener {
                Toast.makeText(
                    this,
                    "Рұқсатты тексеру қатесі",
                    Toast.LENGTH_SHORT
                ).show()
            }
    }

    // =====================================
    // БАСТЫ БЕТ БАТЫРМАЛАРЫ
    // =====================================

    private fun setupMainButtons() {

        findViewById<MaterialButton>(R.id.btnSmartMatch)
            .setOnClickListener {
                navigateTo(MatchActivity::class.java)
            }

        findViewById<MaterialButton>(R.id.btnAddSkills)
            .setOnClickListener {
                navigateTo(SkillsActivity::class.java)
            }

        findViewById<TextView>(R.id.tvProfile)
            .setOnClickListener {
                navigateTo(ProfileActivity::class.java)
            }

        findViewById<LinearLayout>(R.id.cardChats)
            .setOnClickListener {
                navigateTo(ChatsActivity::class.java)
            }
    }

    // =====================================
    // ПАЙДАЛАНУШЫ ДЕРЕКТЕРІ
    // =====================================

    private fun loadUserData() {

        val user = auth.currentUser ?: return

        userListener = db.collection("users")
            .document(user.uid)
            .addSnapshotListener { document, error ->

                if (error != null ||
                    document == null ||
                    !document.exists()
                ) {
                    return@addSnapshotListener
                }

                val name = document.getString("fullName")
                    ?: "Пайдаланушы"

                val points = document.getLong("skillPoints") ?: 0

                findViewById<TextView>(R.id.tvWelcome).text =
                    "Сәлем, ${name.substringBefore(" ")}!"

                findViewById<TextView>(R.id.tvSkillPoints).text =
                    points.toString()

                val header = navigationView.getHeaderView(0)

                header.findViewById<TextView>(R.id.tvDrawerName)
                    .text = name

                val avatar = document.getString("photoBase64")

                val avatarView = header.findViewById<ImageView>(
                    R.id.ivDrawerAvatar
                )

                if (!avatar.isNullOrEmpty()) {

                    try {

                        val bytes = android.util.Base64.decode(
                            avatar,
                            android.util.Base64.DEFAULT
                        )

                        Glide.with(this)
                            .load(bytes)
                            .circleCrop()
                            .placeholder(R.drawable.ic_person)
                            .into(avatarView)

                    } catch (_: Exception) {

                        avatarView.setImageResource(
                            R.drawable.ic_person
                        )
                    }

                } else {

                    avatarView.setImageResource(
                        R.drawable.ic_person
                    )
                }
            }
    }

    // =====================================
    // НАВИГАЦИЯ
    // =====================================

    private fun navigateTo(activity: Class<*>) {

        drawerLayout.closeDrawers()

        startActivity(
            Intent(this, activity)
        )

        finish()
    }

    // =====================================
    // LOGOUT
    // =====================================

    private fun logout() {

        auth.signOut()

        val intent = Intent(this, MainActivity::class.java)

        intent.flags =
            Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TASK

        startActivity(intent)
        finish()
    }

    private fun openLogin() {

        val intent = Intent(this, LoginActivity::class.java)

        intent.flags =
            Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TASK

        startActivity(intent)
        finish()
    }

    override fun onDestroy() {

        userListener?.remove()

        super.onDestroy()
    }
}