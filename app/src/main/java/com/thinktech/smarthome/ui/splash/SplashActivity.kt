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
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.thinktech.smarthome.R
import com.thinktech.smarthome.data.TuyaAuthRepository
import com.thinktech.smarthome.ui.home.MainActivity
import com.thinktech.smarthome.ui.login.LoginActivity

@SuppressLint("CustomSplashScreen")
class SplashActivity : AppCompatActivity() {

    private lateinit var splashStage: LinearLayout
    private lateinit var splashLogoView: ThinkTechSplashLogoView
    private lateinit var tvWordThink: TextView
    private lateinit var tvWordTech: TextView
    private lateinit var tvSplashTagline: TextView
    private var splashAnimator: ValueAnimator? = null

    private val authRepository = TuyaAuthRepository()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val appleDecel = PathInterpolator(0.22f, 1f, 0.36f, 1f)
    private val appleExitCurve = PathInterpolator(0.4f, 0f, 0.2f, 1f)

    private var isNavigating = false
    private var isAnimationFinished = false
    private var isAutoLoginComplete = false
    private var forceLoginScreen = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Seamless #F1F3F5 porcelain immersion matching unified HarmonyOS canvas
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
        tvWordThink = findViewById(R.id.tvWordThink)
        tvWordTech = findViewById(R.id.tvWordTech)
        tvSplashTagline = findViewById(R.id.tvSplashTagline)

        // Prepare initial Apple optical mask state before frame 0
        val density = resources.displayMetrics.density
        tvWordThink.alpha = 0f
        tvWordTech.alpha = 0f
        tvWordThink.translationY = 46f * density
        tvWordTech.translationY = 46f * density
        tvSplashTagline.alpha = 0f
        tvSplashTagline.translationY = 12f * density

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
            duration = 2250L
            interpolator = LinearInterpolator()
            addUpdateListener { anim ->
                applyFrame(anim.animatedValue as Float)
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

    private fun applyFrame(p: Float) {
        val density = resources.displayMetrics.density

        // 1. Hardware-accelerated optical emblem (wireframe trace -> ceramic spring -> sheen -> sonar)
        splashLogoView.progress = p

        // 2. Apple keynote kinetic typography: smooth spring rise + optical kerning compression
        val w1 = evalSegment(p, 0.42f, 0.62f)
        val w2 = evalSegment(p, 0.45f, 0.65f)
        val slidePx = 44f * density

        tvWordThink.alpha = evalSegment(p, 0.42f, 0.54f)
        tvWordThink.translationY = slidePx * (1f - w1)
        tvWordThink.letterSpacing = 0.055f + (-0.045f - 0.055f) * w1

        tvWordTech.alpha = evalSegment(p, 0.45f, 0.57f)
        tvWordTech.translationY = slidePx * (1f - w2)
        tvWordTech.letterSpacing = 0.055f + (-0.045f - 0.055f) * w2

        // 3. Whisper-quiet tagline arrival with airy tracking settlement
        val tagProg = evalSegment(p, 0.58f, 0.78f)
        tvSplashTagline.alpha = tagProg
        tvSplashTagline.translationY = (12f * density) * (1f - tagProg)
        tvSplashTagline.letterSpacing = 0.19f + (0.06f - 0.19f) * tagProg
    }

    private fun evalSegment(p: Float, start: Float, end: Float): Float {
        if (p <= start) return 0f
        if (p >= end) return 1f
        return appleDecel.getInterpolation((p - start) / (end - start))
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

        // Apple spatial push-through dissolve (1.0 -> 1.055 subtle zoom + silky fade)
        splashStage.animate()
            .scaleX(1.055f)
            .scaleY(1.055f)
            .alpha(0f)
            .setDuration(260L)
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
