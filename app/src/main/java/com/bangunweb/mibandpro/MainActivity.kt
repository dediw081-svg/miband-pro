package com.bangunweb.mibandpro

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.health.connect.client.PermissionController
import com.bangunweb.mibandpro.databinding.ActivityMainBinding
import com.google.android.material.bottomnavigation.BottomNavigationView

class MainActivity : AppCompatActivity() {
    private lateinit var b: ActivityMainBinding
    private var healthCb: ((Set<String>) -> Unit)? = null

    private val healthLauncher = registerForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) { granted ->
        val cb = healthCb
        healthCb = null
        cb?.invoke(granted)
    }

    private val permLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Notif.ensureChannels(this)
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)

        b.bottomNav.setOnItemSelectedListener(BottomNavigationView.OnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> show("home") { HomeFragment() }
                R.id.nav_map -> show("map") { MapNavFragment() }
                R.id.nav_activity -> show("activity") { ActivityFragment() }
                R.id.nav_tools -> show("tools") { ToolsFragment() }
            }
            true
        })
        if (savedInstanceState == null) {
            b.bottomNav.selectedItemId = R.id.nav_home
        }
    }

    private fun show(tag: String, create: () -> Fragment) {
        val fm = supportFragmentManager
        val tx = fm.beginTransaction()
        fm.fragments.forEach { tx.hide(it) }
        val existing = fm.findFragmentByTag(tag)
        if (existing == null) {
            tx.add(R.id.container, create(), tag)
        } else {
            tx.show(existing)
        }
        tx.commit()
    }

    fun hasLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }

    fun requestBasicPermissions() {
        val need = mutableListOf<String>()
        if (!hasLocationPermission()) {
            need.add(Manifest.permission.ACCESS_FINE_LOCATION)
            need.add(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            need.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (need.isNotEmpty()) permLauncher.launch(need.toTypedArray())
    }

    fun requestHealthPermissions(cb: (Set<String>) -> Unit) {
        if (!HealthRepo.isAvailable(this)) {
            cb(emptySet())
            return
        }
        healthCb = cb
        try {
            healthLauncher.launch(HealthRepo.permissions)
        } catch (e: Exception) {
            healthCb = null
            cb(emptySet())
        }
    }
}
