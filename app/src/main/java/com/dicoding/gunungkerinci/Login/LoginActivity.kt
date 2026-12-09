package com.dicoding.gunungkerinci.Login

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.appcompat.app.AppCompatActivity
import android.os.Bundle
import android.util.Patterns
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.dicoding.gunungkerinci.BuildConfig
import com.dicoding.gunungkerinci.MainActivity
import com.dicoding.gunungkerinci.databinding.ActivityLoginBinding
import com.dicoding.gunungkerinci.model.LoginRequest
import com.dicoding.gunungkerinci.network.ApiConfig
import com.dicoding.gunungkerinci.network.DebugNetworkConfig
import com.dicoding.gunungkerinci.pref.UserPreference
import kotlinx.coroutines.launch

class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding
    private val localNetworkPermission = "android.permission.ACCESS_LOCAL_NETWORK"

    private val requestLocalNetworkPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                submitEmailLogin()
            } else {
                Toast.makeText(
                    this,
                    "Izinkan akses jaringan lokal untuk terhubung ke backend TNKS.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.buttonMasuk.setOnClickListener {
            submitEmailLogin()
        }

        binding.buttonGoogle.setOnClickListener {
            loginWithGoogle()
        }

        binding.buttonRegisNow.setOnClickListener {
            startActivity(Intent(this, RegistrationActivity::class.java))
        }

        binding.buttonForgetPass.setOnClickListener {
            startActivity(Intent(this, ForgetEmailActivity::class.java))
        }
    }

    private fun submitEmailLogin() {
        val email = binding.emailEditText.text.toString().trim()
        val password = binding.passwordEditText.text.toString().trim()
        if (!validateInput(email, password)) return

        val usesEmulatorBackend =
            DebugNetworkConfig.BASE_URL == DebugNetworkConfig.EMULATOR_BASE_URL
        if (BuildConfig.DEBUG && Build.VERSION.SDK_INT >= 37 && usesEmulatorBackend &&
            ContextCompat.checkSelfPermission(this, localNetworkPermission) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestLocalNetworkPermission.launch(localNetworkPermission)
            return
        }

        login(email, password)
    }

    private fun loginWithGoogle() {
        lifecycleScope.launch {
            try {
                val response = ApiConfig
                    .getApiService(this@LoginActivity)
                    .googleRedirect()

                if (response.isSuccessful && response.body()?.success == true) {

                    val redirectUrl =
                        response.body()?.data?.redirectUrl

                    if (!redirectUrl.isNullOrEmpty()) {
                        openGoogleOAuth(redirectUrl)
                    } else {
                        Toast.makeText(
                            this@LoginActivity,
                            "URL Google tidak tersedia",
                            Toast.LENGTH_SHORT
                        ).show()
                    }

                } else {
                    Toast.makeText(
                        this@LoginActivity,
                        "Gagal menghubungkan Google",
                        Toast.LENGTH_SHORT
                    ).show()
                }

            } catch (e: Exception) {
                Toast.makeText(
                    this@LoginActivity,
                    "Koneksi gagal: ${e.message}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun validateInput(email: String, password: String): Boolean {
        if (email.isEmpty()) {
            binding.emailEditText.error = "Email wajib diisi"
            return false
        }

        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.emailEditText.error = "Format email tidak valid"
            return false
        }

        if (password.isEmpty()) {
            binding.passwordEditText.error = "Password wajib diisi"
            return false
        }

        if (password.length < 8) {
            binding.passwordEditText.error = "Password minimal 8 karakter"
            return false
        }

        return true
    }

    private fun login(email: String, password: String) {
        lifecycleScope.launch {
            try {
                val response = ApiConfig.getApiService(this@LoginActivity)
                    .login(LoginRequest(email, password))

                if (response.isSuccessful && response.body()?.success == true) {

                    val token = response.body()?.data?.token ?: ""

                    saveLoginSession(token, email)

                    Toast.makeText(
                        this@LoginActivity,
                        "Login berhasil",
                        Toast.LENGTH_SHORT
                    ).show()

                    val intent = Intent(this@LoginActivity, MainActivity::class.java)
                    intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    startActivity(intent)

                } else {
                    Toast.makeText(
                        this@LoginActivity,
                        "Email atau password salah",
                        Toast.LENGTH_SHORT
                    ).show()
                }

            } catch (e: Exception) {
                Toast.makeText(
                    this@LoginActivity,
                    "Koneksi gagal: ${e.message}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    // ✅ SIMPAN TOKEN + EMAIL
    private fun saveLoginSession(token: String, email: String) {
        val pref = getSharedPreferences("auth", MODE_PRIVATE)
        pref.edit()
            .putString("token", token)
            .putString("email", email)
            .putBoolean("IS_LOGGED_IN", true)
            .apply()

        // Sync token to UserPreference (used by ApiConfig interceptor)
        UserPreference(this).saveToken(token)
    }

    private fun openGoogleOAuth(url: String) {
        val customTabsIntent = CustomTabsIntent.Builder().build()
        customTabsIntent.launchUrl(this, Uri.parse(url))
    }

}


