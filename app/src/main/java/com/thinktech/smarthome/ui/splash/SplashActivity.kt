package com.thinktech.smarthome.ui.splash

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.animation.LinearInterpolator
import android.view.animation.PathInterpolator
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import com.thinktech.smarthome.R
import com.thinktech.smarthome.data.TuyaAuthRepository
import com.thinktech.smarthome.ui.home.MainActivity
import com.thinktech.smarthome.ui.login.LoginActivity

@SuppressLint("CustomSplashScreen")
class SplashActivity : AppCompatActivity() {

    private lateinit var splashStage: LinearLayout
    private lateinit var splashLogoView: ThinkTechSplashLogoView
    private lateinit var splashWordmarkView: ThinkTechWordmarkView
    private var splashAnimator: ValueAnimator? = null

    private val authRepository = TuyaAuthRepository()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val appleExitCurve = PathInterpolator(0.4f, 0f, 0.2f, 1f)

    private var isNavigating = false
    private var isAnimationFinished = false
    private var isAutoLoginComplete = false
    private var forceLoginScreen = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Seamless #F1F3F5 porcelain immersion matching unified HarmonyOS / Apple canvas
        window.statusBarColor = Color.parseColor("#F1F3F5")
        window.navigationBarColor = Color.parseColor("#F1F3F5")
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
            View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        )

        setContentView(R.layout.activity_splash)

        splashStage = findViewById(R.id.splashStage)
        splashLogoView = findViewById(R.id.splashLogoView)
        splashWordmarkView = findViewById(R.id.splashWordmarkView)

        startSplashAnimation()
        initiateAutoLogin()

        // Safety fallback timer (4200ms) in case network auth stalls
        mainHandler.postDelayed({
            Log.d("SplashActivity", "Safety timer triggered navigation")
            isAnimationFinished = true
            isAutoLoginComplete = true
            checkAndNavigate()
        }, 4200)
    }

    private fun startSplashAnimation() {
        splashAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 2500L
            interpolator = LinearInterpolator()
            addUpdateListener { anim ->
                val p = anim.animatedValue as Float
                splashLogoView.progress = p
                splashWordmarkView.progress = p
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    isAnimationFinished = true
                    checkAndNavigate()
                }
            })
            start()
        }
    }

    private fun initiateAutoLogin() {
        if (authRepository.isTuyaSdkLoggedIn()) {
            Log.d("SplashActivity", "User already active in Tuya SDK session.")
            isAutoLoginComplete = true
            return
        }

        if (authRepository.isUserLoggedIn() && authRepository.hasSavedCredentials()) {
            Log.d("SplashActivity", "Starting silent auto-login in background...")
            authRepository.silentAutoLogin(
                onSuccess = { user ->
                    Log.d("SplashActivity", "Silent auto-login succeeded: ${user.nickName ?: user.username}")
                    isAutoLoginComplete = true
                    checkAndNavigate()
                },
                onError = { code, error ->
                    Log.w("SplashActivity", "Silent auto-login failed ($code): $error")
                    isAutoLoginComplete = true
                    if (code.contains("PASSWORD", ignoreCase = true) ||
                        code.contains("USER_NOT_EXISTS", ignoreCase = true) ||
                        code.contains("FORBIDDEN", ignoreCase = true)) {
                        forceLoginScreen = true
                    }
                    checkAndNavigate()
                }
            )
        } else {
            isAutoLoginComplete = true
        }
    }

    private fun checkAndNavigate() {
        if (isNavigating) return
        if (!isAnimationFinished) return
        if (authRepository.isUserLoggedIn() && !isAutoLoginComplete) return

        isNavigating = true

        val shouldGoToMain = !forceLoginScreen && authRepository.isUserLoggedIn()
        val destinationClass = if (shouldGoToMain) {
            MainActivity::class.java
        } else {
            LoginActivity::class.java
        }

        Log.d("SplashActivity", "Navigating to: ${destinationClass.simpleName} (isLoggedIn: ${authRepository.isUserLoggedIn()})")

        // Apple spatial push-through dissolve (1.0 -> 1.045 subtle depth push + silky fade)
        splashStage.animate()
            .scaleX(1.045f)
            .scaleY(1.045f)
            .alpha(0f)
            .setDuration(280L)
            .setInterpolator(appleExitCurve)
            .withEndAction {
                if (isFinishing || isDestroyed) return@withEndAction
                startActivity(Intent(this, destinationClass))
                @Suppress("DEPRECATION")
                overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
                finish()
            }
            .start()
    }

    override fun onDestroy() {
        super.onDestroy()
        splashAnimator?.cancel()
        mainHandler.removeCallbacksAndMessages(null)
    }
}
