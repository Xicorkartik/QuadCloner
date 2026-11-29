package com.quadcloner.app

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.WindowManager
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import top.niunaijun.blackbox.BlackBoxCore
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var appSpinner: Spinner
    private lateinit var tvStatus: TextView
    private val installedPackages = mutableListOf<String>()
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    private val gmsPackages = listOf(
        "com.google.android.gsf",
        "com.google.android.gms",
        "com.android.vending"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        appSpinner = findViewById(R.id.appSpinner)
        tvStatus = findViewById(R.id.tvStatus)

        loadInstalledApps()

        findViewById<Button>(R.id.btnInstall4).setOnClickListener {
            val pkg = selectedPackage() ?: return@setOnClickListener
            prepareFourClones(pkg)
        }

        findViewById<Button>(R.id.btnLaunchQuad).setOnClickListener {
            val pkg = selectedPackage() ?: return@setOnClickListener
            launchQuadGrid(pkg)
        }

        findViewById<Button>(R.id.btnSlot0).setOnClickListener { launchSingle(0) }
        findViewById<Button>(R.id.btnSlot1).setOnClickListener { launchSingle(1) }
        findViewById<Button>(R.id.btnSlot2).setOnClickListener { launchSingle(2) }
        findViewById<Button>(R.id.btnSlot3).setOnClickListener { launchSingle(3) }
    }

    private fun loadInstalledApps() {
        val pm = packageManager
        val apps = pm.getInstalledApplications(0)
            .filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 && it.packageName != packageName }
            .sortedBy { pm.getApplicationLabel(it).toString() }

        val labels = apps.map { "${pm.getApplicationLabel(it)} (${it.packageName})" }
        installedPackages.clear()
        installedPackages.addAll(apps.map { it.packageName })

        appSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels)
    }

    private fun selectedPackage(): String? {
        val pos = appSpinner.selectedItemPosition
        return if (pos in installedPackages.indices) installedPackages[pos] else null
    }

    private fun prepareFourClones(targetPackage: String) {
        updateStatus("Installing 4 clones + Google Services (this takes ~20-40s)...")
        executor.execute {
            val core = BlackBoxCore.get()
            for (userId in 0..3) {
                for (gmsPkg in gmsPackages) {
                    if (!core.isInstalled(gmsPkg, userId)) {
                        try {
                            core.installPackageAsUser(gmsPkg, userId)
                        } catch (_: Exception) {
                        }
                    }
                }
                if (!core.isInstalled(targetPackage, userId)) {
                    core.installPackageAsUser(targetPackage, userId)
                }
                updateStatus("Prepared Slot ${userId + 1} / 4...")
            }
            updateStatus("Done! Sign into each slot individually first, then tap Launch All 4.")
        }
    }

    private fun launchSingle(userId: Int) {
        val pkg = selectedPackage() ?: return
        val intent = BlackBoxCore.get().getLaunchIntentForPackage(pkg, userId)
        if (intent == null) {
            updateStatus("Slot ${userId + 1} not installed yet. Tap Step 1 first.")
            return
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
        startActivity(intent)
    }

    private fun launchQuadGrid(packageName: String) {
        val (screenW, screenH) = getScreenDimensions()
        val halfW = screenW / 2
        val halfH = screenH / 2

        val quadrants = listOf(
            Rect(0, 0, halfW, halfH),
            Rect(halfW, 0, screenW, halfH),
            Rect(0, halfH, halfW, screenH),
            Rect(halfW, halfH, screenW, screenH)
        )

        updateStatus("Launching 4 instances in 2x2 Freeform Grid...")

        quadrants.forEachIndexed { userId, bounds ->
            mainHandler.postDelayed({
                val launchIntent = BlackBoxCore.get()
                    .getLaunchIntentForPackage(packageName, userId) ?: return@postDelayed

                launchIntent.addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_MULTIPLE_TASK or
                    Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT
                )

                val options = ActivityOptions.makeBasic().apply {
                    setLaunchBounds(bounds)
                }
                startActivity(launchIntent, options.toBundle())
            }, userId * 400L)
        }
    }

    private fun getScreenDimensions(): Pair<Int, Int> {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val b = wm.currentWindowMetrics.bounds
            Pair(b.width(), b.height())
        } else {
            val m = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(m)
            Pair(m.widthPixels, m.heightPixels)
        }
    }

    private fun updateStatus(msg: String) {
        mainHandler.post { tvStatus.text = "Status: $msg" }
    }
}
